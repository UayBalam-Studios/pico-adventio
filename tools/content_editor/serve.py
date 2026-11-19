"""Adventio content editor: a local web page for editing stories, companions and clip media.

    python3.11 -I -B tools/content_editor/serve.py            # serve on http://127.0.0.1:8766 and open the browser
    python3.11 -I -B tools/content_editor/serve.py --check    # verify content, derived files and clips; exit 1 on problems
    python3.11 -I -B tools/content_editor/serve.py --sync     # rewrite docs/video/shotlist.csv and pending-clips.txt
    python3.11 -I -B tools/content_editor/serve.py --lan      # also serve other computers on the local network

Options: --port N, --strict-port (fail instead of trying the next port), --no-browser, --root DIR (another checkout
or a scratch copy), --mirror (with --sync: copy docs/content over the app's copy), --lan.
The server binds 127.0.0.1 only, or every interface with --lan, and checks the Host header, a per-run token and the
Origin of every request. With --lan there is no key: anyone on the network can open the editor and edit.
"""
import argparse
import base64
import hashlib
import ipaddress
import json
import re
import secrets
import socket
import sys
import threading
import traceback
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, unquote, urlsplit

sys.path.insert(0, str(Path(__file__).resolve().parent))

import config  # noqa: E402
import content_io  # noqa: E402
import fsops  # noqa: E402
import service  # noqa: E402

STATIC_DIR = Path(__file__).resolve().parent / "static"
TOKEN_PLACEHOLDER = "__EDITOR_TOKEN__"
MIME = {
    ".html": "text/html; charset=utf-8",
    ".js": "text/javascript; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".svg": "image/svg+xml",
    ".png": "image/png",
    ".ico": "image/x-icon",
    ".json": "application/json; charset=utf-8",
    ".mp4": "video/mp4",
    ".mov": "video/quicktime",
    ".jpg": "image/jpeg",
    ".mp3": "audio/mpeg",
    ".glb": "model/gltf-binary",
    ".wasm": "application/wasm",
}


def import_map_hash():
    """The CSP source for index.html's inline import map (three.js for the Props tab's 3D view). Browsers only take
    inline import maps, so script-src allows that exact text by its hash instead of 'unsafe-inline'."""
    html = (STATIC_DIR / "index.html").read_text(encoding="utf-8")
    match = re.search(r'<script type="importmap">(.*?)</script>', html, re.S)
    if not match:
        return ""
    return "'sha256-" + base64.b64encode(hashlib.sha256(match.group(1).encode("utf-8")).digest()).decode("ascii") + "'"


# The 3D view's decoders (Draco, Basis, meshopt) compile WebAssembly and run in workers made from blob: URLs, and
# three.js reads a model's embedded textures through blob: URLs.
SECURITY_HEADERS = {
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Content-Security-Policy": (
        "default-src 'self'; img-src 'self' blob: data:; media-src 'self' blob:; "
        f"script-src 'self' 'wasm-unsafe-eval' {import_map_hash()}; worker-src 'self' blob:; style-src 'self'; "
        "connect-src 'self' blob: data:; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"
    ),
}


class EditorServer(ThreadingHTTPServer):
    # On Windows SO_REUSEADDR lets a second server bind a busy port; exclusive use makes "try the next port" work.
    allow_reuse_address = False
    daemon_threads = True

    def server_bind(self):
        if hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
            self.socket.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        super().server_bind()


def local_hosts(port):
    """The Host headers of this machine by loopback."""
    return {f"127.0.0.1:{port}", f"localhost:{port}"}


def allowed_hosts(port, addresses=(), hostname=None):
    """The Host headers the editor answers: loopback, its LAN [addresses] and the machine's name, in lowercase."""
    hosts = local_hosts(port) | {f"{address}:{port}" for address in addresses}
    if hostname:
        name = hostname.lower()
        hosts |= {f"{name}:{port}", f"{name}.local:{port}"}
    return {host.lower() for host in hosts}


def usable_address(address):
    """An address other computers can reach: IPv4, not loopback, not link-local."""
    try:
        ip = ipaddress.IPv4Address(address)
    except ValueError:
        return False
    return not (ip.is_loopback or ip.is_link_local or ip.is_unspecified)


def order_addresses(primary, others):
    """The default-route address first, then the others, each once; unusable ones are dropped."""
    ordered = []
    for address in [primary, *others]:
        if address and usable_address(address) and address not in ordered:
            ordered.append(address)
    return ordered


def lan_addresses():
    """This machine's LAN addresses, the default-route one first (on a Wi-Fi laptop, the Wi-Fi address)."""
    primary = None
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as probe:
            probe.connect(config.ROUTE_PROBE)
            primary = probe.getsockname()[0]
    except OSError:
        pass
    try:
        others = [info[4][0] for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET)]
    except OSError:
        others = []
    return order_addresses(primary, others)


def make_handler(editor, token, port, hosts=None):
    allowed = {host.lower() for host in (hosts or local_hosts(port))}
    allowed_origins = {f"http://{host}" for host in allowed}

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        server_version = "AdventioContentEditor"

        def log_message(self, fmt, *args):  # quiet: only errors are printed
            pass

        # ----- responses -----

        def _headers(self, status, content_type, length, extra=None):
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(length))
            for key, value in SECURITY_HEADERS.items():
                self.send_header(key, value)
            for key, value in (extra or {}).items():
                self.send_header(key, value)
            self.end_headers()

        def _json(self, status, payload):
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self._headers(status, MIME[".json"], len(data))
            if self.command != "HEAD":
                self.wfile.write(data)

        def _error(self, status, message, code="error", **extra):
            self._json(status, {"error": message, "code": code, **extra})

        # ----- gate -----

        def _refuse(self, message, code):
            """403, then close. A small unread request body is read first: on Windows, closing a socket with unread
            data resets the connection, and the client can lose the 403."""
            try:
                length = int(self.headers.get("Content-Length") or 0)
            except ValueError:
                length = 0
            if 0 < length <= config.MAX_JSON_BODY:
                self.rfile.read(length)
            self.close_connection = True
            self._error(403, message, code)
            return False

        def _gate(self, api):
            if self.headers.get("Host", "").lower() not in allowed:
                return self._refuse("wrong Host header (open the address serve.py printed)", "host")
            origin = self.headers.get("Origin")
            if self.command == "POST" and origin is not None and origin.lower() not in allowed_origins:
                return self._refuse("cross-origin request refused", "origin")
            if api:
                supplied = self.headers.get("X-Editor-Token", "")
                if not secrets.compare_digest(supplied, token):
                    return self._refuse("missing or wrong editor token; reload the page", "token")
            return True

        def _body_json(self):
            length = self.headers.get("Content-Length")
            if length is None:
                self.close_connection = True
                raise service.ApiError(411, "length", "Content-Length is required")
            length = int(length)
            if length > config.MAX_JSON_BODY:
                self.close_connection = True
                raise service.ApiError(413, "too_large", "request too large")
            raw = self.rfile.read(length)
            try:
                return content_io.loads(raw, "request body")
            except content_io.LoadError as e:
                raise service.ApiError(400, "malformed", str(e)) from e

        # ----- routes -----

        def do_GET(self):
            self._route()

        def do_HEAD(self):
            self._route()

        def do_POST(self):
            self._route()

        def _route(self):
            url = urlsplit(self.path)
            path = unquote(url.path)
            query = parse_qs(url.query)
            try:
                if path.startswith("/api/"):
                    if not self._gate(api=True):
                        return
                    self._api(path, query)
                elif path.startswith(("/media/", "/voice/", "/music/")):
                    if not self._gate(api=False):
                        return
                    if not secrets.compare_digest((query.get("t") or [""])[0], token):
                        self._error(403, "missing or wrong editor token", "token")
                        return
                    if path.startswith("/voice/"):
                        self._media(path[len("/voice/") :], config.VOICE_DIR, (config.VOICE_EXT,))
                    elif path.startswith("/music/"):
                        self._media(path[len("/music/") :], config.MUSIC_DIR, (config.MUSIC_EXT,))
                    else:
                        self._media(path[len("/media/") :])
                elif path.startswith(("/asset/", "/staged/")):
                    if not self._gate(api=False):
                        return
                    if not secrets.compare_digest((query.get("t") or [""])[0], token):
                        self._error(403, "missing or wrong editor token", "token")
                        return
                    self._whole_file(path)
                else:
                    if not self._gate(api=False):
                        return
                    if self.command == "POST":
                        self._error(405, "method not allowed")
                        return
                    self._static(path)
            except service.ApiError as e:
                self._json(e.status, e.to_json())
            except fsops.FileLocked as e:
                self._error(423, str(e), "locked_file")
            except (ConnectionError, BrokenPipeError):
                pass
            except Exception as e:  # noqa: BLE001 - keep serving; report the failure to the page
                traceback.print_exc()
                self._error(500, f"{e.__class__.__name__}: {e}", "internal")

        def _api(self, path, query):
            get = self.command in ("GET", "HEAD")
            if get and path == "/api/content":
                self._json(200, editor.content())
            elif get and path == "/api/clips":
                self._json(200, editor.clips())
            elif get and path == "/api/props":
                self._json(200, editor.props())
            elif get and path == "/api/art":
                self._json(200, editor.art())
            elif get and path == "/api/music":
                self._json(200, editor.music())
            elif self.command == "POST" and path == "/api/uploads":
                length = self.headers.get("Content-Length")
                if length is None:
                    self.close_connection = True
                    raise service.ApiError(411, "length", "Content-Length is required")
                name = unquote(self.headers.get("X-Upload-Name", ""))
                clip_id = unquote(self.headers.get("X-Clip-Id", "")) or None
                try:
                    record = editor.upload(self.rfile, int(length), name, clip_id)
                except service.ApiError:
                    self.close_connection = True  # the body may be partly unread
                    raise
                self._json(201, {k: v for k, v in record.items() if k != "path"})
            elif self.command == "POST":
                body = self._body_json()
                if path == "/api/validate":
                    self._json(200, editor.validate_payload(body).to_json())
                elif path == "/api/save":
                    self._json(200, editor.save(body, dry_run=(query.get("dryRun") or ["0"])[0] == "1"))
                elif path == "/api/sync":
                    self._json(200, editor.sync(mirror=bool(body.get("mirror"))))
                elif path == "/api/uploads/discard":
                    self._json(200, {"discarded": editor.discard_upload(body.get("uploadId"))})
                elif path == "/api/clips/apply":
                    self._json(200, editor.apply_clip(body.get("clipId"), body.get("video"), body.get("thumbnail")))
                elif path == "/api/clips/remove":
                    self._json(200, editor.remove_clip(body.get("clipId"), bool(body.get("video")), bool(body.get("thumbnail"))))
                elif path == "/api/voice/apply":
                    self._json(200, editor.apply_voice(body.get("clipId"), body.get("upload")))
                elif path == "/api/voice/remove":
                    self._json(200, editor.remove_voice(body.get("clipId")))
                elif path == "/api/music/add":
                    self._json(200, editor.add_music(body.get("track"), body.get("upload")))
                elif path == "/api/music/delete":
                    self._json(200, editor.delete_music(body.get("track")))
                elif path == "/api/props/apply":
                    self._json(200, editor.apply_prop(body.get("propId"), body.get("upload"), body.get("heightDp"), body.get("facing", 0)))
                elif path == "/api/props/create":
                    self._json(200, editor.create_prop(body.get("propId"), body.get("heightDp"), body.get("upload"), body.get("facing", 0)))
                elif path == "/api/props/height":
                    self._json(200, editor.set_prop_height(body.get("propId"), body.get("heightDp")))
                elif path == "/api/props/swing":
                    self._json(200, editor.set_prop_swing(body.get("propId"), body.get("swing")))
                elif path == "/api/props/effect":
                    self._json(200, editor.set_prop_effect(body.get("propId"), body.get("effect")))
                elif path == "/api/props/display":
                    self._json(200, editor.set_prop_display(body.get("propId"), body.get("display")))
                elif path == "/api/props/remove":
                    self._json(200, editor.remove_prop_file(body.get("propId")))
                elif path == "/api/props/delete":
                    self._json(200, editor.delete_prop(body.get("propId")))
                elif path == "/api/art/apply":
                    self._json(200, editor.apply_art(body.get("kind"), body.get("id"), body.get("upload")))
                elif path == "/api/art/remove":
                    self._json(200, editor.remove_art(body.get("kind"), body.get("id")))
                elif path == "/api/orphans/trash":
                    self._json(200, editor.trash_orphan(body.get("path")))
                elif path == "/api/stills":
                    self._json(200, editor.retry_stills())
                elif path == "/api/trash/empty":
                    if body.get("confirm") is not True:
                        raise service.ApiError(400, "confirm", "confirm must be true")
                    self._json(200, editor.empty_trash())
                else:
                    self._error(404, "unknown API path")
            else:
                self._error(404, "unknown API path")

        def _static(self, path):
            if path in ("", "/"):
                html = (STATIC_DIR / "index.html").read_text(encoding="utf-8").replace(TOKEN_PLACEHOLDER, token)
                data = html.encode("utf-8")
                self._headers(200, MIME[".html"], len(data))
                if self.command != "HEAD":
                    self.wfile.write(data)
                return
            if not path.startswith("/static/"):
                self._error(404, "not found")
                return
            target = (STATIC_DIR / path[len("/static/") :]).resolve()
            if not target.is_relative_to(STATIC_DIR) or not target.is_file() or target.suffix not in MIME:
                self._error(404, "not found")
                return
            data = target.read_bytes()
            self._headers(200, MIME[target.suffix], len(data))
            if self.command != "HEAD":
                self.wfile.write(data)

        def _media(self, relative, folder=config.VIDEO_DIR, suffixes=(".mp4", ".mov", ".jpg")):
            """A clip, a thumbnail, (from `/voice/`) a voice track or (from `/music/`) a score, in Range-sized reads."""
            base = (editor.root / folder).resolve()
            target = (base / relative).resolve()
            if not target.is_relative_to(base) or not target.is_file() or target.suffix.lower() not in suffixes:
                self._error(404, "not found")
                return
            size = target.stat().st_size
            start, end = 0, size - 1
            status = 200
            requested = self.headers.get("Range")
            if requested or size > config.MEDIA_RANGE_CAP:
                status = 206
                if requested:
                    try:
                        unit, _, spec = requested.partition("=")
                        first, _, last = spec.split(",")[0].strip().partition("-")
                        if unit.strip() != "bytes":
                            raise ValueError
                        if first == "":
                            start = max(0, size - int(last))
                        else:
                            start = int(first)
                            end = min(int(last), size - 1) if last else size - 1
                    except ValueError:
                        start, end = size, -1
                if start >= size or start > end:
                    self._headers(416, "text/plain", 0, {"Content-Range": f"bytes */{size}"})
                    return
                end = min(end, start + config.MEDIA_RANGE_CAP - 1)
            length = end - start + 1
            # Read, close, then send: a handle held while the socket waits would block replacing the file.
            with open(target, "rb") as f:
                f.seek(start)
                data = f.read(length)
            extra = {"Accept-Ranges": "bytes"}
            if status == 206:
                extra["Content-Range"] = f"bytes {start}-{start + len(data) - 1}/{size}"
            self._headers(status, MIME[target.suffix.lower()], len(data), extra)
            if self.command != "HEAD":
                self.wfile.write(data)

        def _whole_file(self, path):
            """A prop model or an art image (`/asset/props/…`, `/asset/art/…`), or a staged upload (`/staged/<id>`),
            sent whole: the 3D viewer fetches a model in one request. The file is read and closed before sending."""
            if path.startswith("/staged/"):
                item = editor.staging.items.get(path[len("/staged/") :])
                target = item["path"] if item and item["kind"] in ("model", "png") else None
                suffix = item["ext"] if target else ""
            else:
                area, _, relative = path[len("/asset/") :].partition("/")
                bases = {"props": config.PROPS_DIR, "art": config.ART_DIR}
                target = None
                if area in bases:
                    base = (editor.root / bases[area]).resolve()
                    candidate = (base / relative).resolve()
                    allowed = (".glb",) if area == "props" else (".png",)
                    if candidate.is_relative_to(base) and candidate.suffix.lower() in allowed:
                        target = candidate
                suffix = target.suffix.lower() if target else ""
            if target is None or not Path(target).is_file():
                self._error(404, "not found")
                return
            with open(target, "rb") as f:
                data = f.read()
            self._headers(200, MIME[suffix], len(data))
            if self.command != "HEAD":
                self.wfile.write(data)

    return Handler


def bind(port, strict, host=config.HOST):
    attempts = 1 if strict else config.PORT_ATTEMPTS
    last = None
    for candidate in range(port, port + attempts):
        try:
            # The handler needs the final port, so it's attached after binding.
            server = EditorServer((host, candidate), BaseHTTPRequestHandler)
            return server, candidate
        except OSError as e:
            last = e
    raise SystemExit(f"no free port in {port}-{port + attempts - 1}: {last}")


def print_lan_addresses(port, addresses, hostname):
    if not addresses:
        print("On your network: no LAN address found. Is this computer connected to a network?")
        return
    print("On your network (anyone on it can edit while this runs):")
    print(f"  http://{addresses[0]}:{port}/   or   http://{hostname}:{port}/")
    for address in addresses[1:]:
        print(f"  other address of this computer: http://{address}:{port}/")
    print("If another computer can't connect: set this network's profile to Private in Windows Settings and allow")
    print("Python through Windows Firewall on private networks (README, \"Use it from another computer\").")


def main(argv):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description="Adventio content editor")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parents[2]), help="repo root (default: this checkout)")
    parser.add_argument("--port", type=int, default=config.DEFAULT_PORT)
    parser.add_argument("--strict-port", action="store_true", help="fail if the port is taken instead of trying the next")
    parser.add_argument("--no-browser", action="store_true")
    parser.add_argument("--check", action="store_true", help="verify content, derived files and clips, then exit")
    parser.add_argument("--sync", action="store_true", help="rewrite the shot list and the pending list, then exit")
    parser.add_argument("--mirror", action="store_true", help="with --sync: copy docs/content over the app's copy")
    parser.add_argument(
        "--lan",
        action="store_true",
        help="also serve other computers on the local network (no key: anyone on the network can edit while it runs)",
    )
    args = parser.parse_args(argv)

    editor = service.Editor(args.root)
    if args.check:
        try:
            ok, lines = editor.check()
        except service.ApiError as e:
            print(f"ERROR {e.message}")
            return 1
        print("\n".join(lines))
        print("check passed" if ok else "check FAILED")
        return 0 if ok else 1
    if args.sync:
        result = editor.sync(mirror=args.mirror)
        print("\n".join(f"wrote {path}" for path in result["written"]) or "everything was up to date")
        return 0

    token = secrets.token_urlsafe(24)
    server, port = bind(args.port, args.strict_port, config.LAN_HOST if args.lan else config.HOST)
    addresses = lan_addresses() if args.lan else []
    hostname = socket.gethostname() if args.lan else None
    server.RequestHandlerClass = make_handler(editor, token, port, allowed_hosts(port, addresses, hostname))
    url = f"http://127.0.0.1:{port}/"
    print(f"Adventio content editor: {url}  (root {editor.root})")
    if args.lan:
        print_lan_addresses(port, addresses, hostname)
    print("Press Ctrl+C to stop.")
    if not args.no_browser:
        threading.Timer(config.OPEN_BROWSER_DELAY_S, webbrowser.open, [url]).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
