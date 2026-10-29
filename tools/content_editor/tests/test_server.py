import http.client
import json
import re
import threading
import unittest
from http.server import BaseHTTPRequestHandler

import config
import serve
import service
from tests import helpers


class ServerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.root = helpers.make_root()
        (cls.root / config.VIDEO_DIR / "scifi-red-dust" / "s1.mp4").write_bytes(helpers.mp4() + bytes(3 * 1024 * 1024))
        cls.editor = service.Editor(cls.root, stills_runner=helpers.FakeStills())
        cls.editor.sync()
        cls.token = "test-token-123"
        cls.server = serve.EditorServer((config.HOST, 0), BaseHTTPRequestHandler)
        cls.port = cls.server.server_address[1]
        cls.server.RequestHandlerClass = serve.make_handler(cls.editor, cls.token, cls.port)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        helpers.remove_root(cls.root)

    def request(self, method, path, body=None, headers=None, host=None):
        conn = http.client.HTTPConnection(config.HOST, self.port, timeout=10)
        all_headers = {"Host": host or f"127.0.0.1:{self.port}", **(headers or {})}
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            all_headers["Content-Type"] = "application/json"
        conn.request(method, path, body=data, headers=all_headers)
        res = conn.getresponse()
        payload = res.read()
        conn.close()
        return res, payload

    def api(self, method, path, body=None, **headers):
        return self.request(method, path, body, {"X-Editor-Token": self.token, **headers})

    def test_index_carries_the_token_and_security_headers(self):
        res, body = self.request("GET", "/")
        self.assertEqual(200, res.status)
        self.assertIn(b'content="test-token-123"', body)
        self.assertEqual("DENY", res.getheader("X-Frame-Options"))
        self.assertIn("script-src 'self'", res.getheader("Content-Security-Policy"))
        self.assertEqual("no-store", res.getheader("Cache-Control"))

    def test_static_files_have_explicit_types(self):
        res, _ = self.request("GET", "/static/js/app.js")
        self.assertEqual("text/javascript; charset=utf-8", res.getheader("Content-Type"))
        res, _ = self.request("GET", "/static/../serve.py")
        self.assertEqual(404, res.status)

    def test_gate(self):
        self.assertEqual(403, self.request("GET", "/api/content")[0].status)
        self.assertEqual(403, self.request("GET", "/api/content", headers={"X-Editor-Token": "wrong"})[0].status)
        self.assertEqual(403, self.request("GET", "/", host="evil.example")[0].status)  # DNS rebinding
        self.assertEqual(403, self.api("POST", "/api/validate", {}, Origin="http://evil.example")[0].status)
        self.assertEqual(200, self.api("POST", "/api/validate", {"companionsFile": {"companions": []}, "stories": []}, Origin=f"http://localhost:{self.port}")[0].status)
        self.assertEqual(403, self.request("GET", "/media/scifi-red-dust/PH_s1.jpg")[0].status)

    def test_media_ranges(self):
        path = f"/media/scifi-red-dust/s1.mp4?t={self.token}"
        res, body = self.request("GET", path, headers={"Range": "bytes=0-99"})
        self.assertEqual((206, 100), (res.status, len(body)))
        size = int(res.getheader("Content-Range").split("/")[1])
        res, body = self.request("GET", path, headers={"Range": "bytes=0-"})
        self.assertEqual(206, res.status)
        self.assertEqual(config.MEDIA_RANGE_CAP, len(body))  # capped, so no file handle is held for long
        self.assertEqual(f"bytes 0-{config.MEDIA_RANGE_CAP - 1}/{size}", res.getheader("Content-Range"))
        self.assertEqual(416, self.request("GET", path, headers={"Range": f"bytes={size}-"})[0].status)
        res, body = self.request("GET", f"/media/scifi-red-dust/PH_s1.jpg?t={self.token}")
        self.assertEqual((200, "image/jpeg"), (res.status, res.getheader("Content-Type")))
        self.assertEqual(404, self.request("GET", f"/media/../content/genres.json?t={self.token}")[0].status)

    def test_voice_tracks_are_served_as_audio(self):
        voice = self.root / config.VOICE_DIR / "scifi-red-dust"
        voice.mkdir(parents=True, exist_ok=True)
        (voice / "s1.mp3").write_bytes(helpers.mp3())
        res, body = self.request("GET", f"/voice/scifi-red-dust/s1.mp3?t={self.token}", headers={"Range": "bytes=0-99"})
        self.assertEqual((206, "audio/mpeg", 100), (res.status, res.getheader("Content-Type"), len(body)))
        self.assertEqual(403, self.request("GET", "/voice/scifi-red-dust/s1.mp3?t=wrong")[0].status)
        # Only MP3s, and only under the voice folder.
        self.assertEqual(404, self.request("GET", f"/voice/../video/scifi-red-dust/PH_s1.jpg?t={self.token}")[0].status)
        self.assertEqual(404, self.request("GET", f"/media/scifi-red-dust/../../voice/scifi-red-dust/s1.mp3?t={self.token}")[0].status)

    def test_scores_are_listed_and_served_as_audio(self):
        # Story scores (2026-10-28): the Music card lists them and plays them from /music/.
        music = self.root / config.MUSIC_DIR
        music.mkdir(parents=True, exist_ok=True)
        (music / "stone_against_sky.mp3").write_bytes(helpers.mp3())
        res, body = self.api("GET", "/api/music")
        self.assertEqual(["stone_against_sky"], [t["id"] for t in json.loads(body)["tracks"]])
        res, body = self.request("GET", f"/music/stone_against_sky.mp3?t={self.token}", headers={"Range": "bytes=0-99"})
        self.assertEqual((206, "audio/mpeg", 100), (res.status, res.getheader("Content-Type"), len(body)))
        self.assertEqual(403, self.request("GET", "/music/stone_against_sky.mp3?t=wrong")[0].status)
        # Only MP3s, and only under the music folder.
        self.assertEqual(404, self.request("GET", f"/music/../video/scifi-red-dust/PH_s1.jpg?t={self.token}")[0].status)

    def test_save_flow_over_http(self):
        res, body = self.api("GET", "/api/content")
        content = json.loads(body)
        payload = {
            "fingerprint": content["fingerprint"],
            "companionsFile": content["companionsFile"],
            "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
            "lobbyFile": content["lobbyFile"],
            "stories": content["stories"],
            "deleted": {"stories": [], "companions": []},
        }
        self.assertEqual(2, len(content["lobbyFile"]["props"]))
        payload["stories"][0]["data"]["title"] = "x" * 41
        res, body = self.api("POST", "/api/save", payload)
        self.assertEqual(422, res.status)
        self.assertTrue(json.loads(body)["errors"])
        payload["stories"][0]["data"]["title"] = "A New Title"
        res, body = self.api("POST", "/api/save?dryRun=1", payload)
        self.assertEqual(200, res.status)
        self.assertEqual(2, len(json.loads(body)["plan"]["writes"]))
        res, body = self.api("POST", "/api/save", payload)
        self.assertEqual(200, res.status)
        res, body = self.api("POST", "/api/save", payload)  # the fingerprint is now stale
        self.assertEqual((409, "stale"), (res.status, json.loads(body)["code"]))

    def test_upload_rejects_non_media(self):
        conn = http.client.HTTPConnection(config.HOST, self.port, timeout=10)
        conn.request("POST", "/api/uploads", body=b"hello world", headers={"Host": f"127.0.0.1:{self.port}", "X-Editor-Token": self.token, "X-Upload-Name": "x.mp4"})
        res = conn.getresponse()
        self.assertEqual(400, res.status)
        self.assertIn("not an MP4", json.loads(res.read())["error"])
        conn.close()


class LanServerTest(unittest.TestCase):
    """--lan: other computers reach the editor by its LAN address or name; anything else is still refused."""

    @classmethod
    def setUpClass(cls):
        cls.root = helpers.make_root()
        cls.editor = service.Editor(cls.root, stills_runner=helpers.FakeStills())
        cls.token = "lan-token-456"
        cls.server = serve.EditorServer((config.HOST, 0), BaseHTTPRequestHandler)
        cls.port = cls.server.server_address[1]
        hosts = serve.allowed_hosts(cls.port, ["192.0.2.10"], "DevBox")
        cls.server.RequestHandlerClass = serve.make_handler(cls.editor, cls.token, cls.port, hosts)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        helpers.remove_root(cls.root)

    def request(self, method, path, host, body=None, headers=None):
        conn = http.client.HTTPConnection(config.HOST, self.port, timeout=10)
        all_headers = {"Host": host, **(headers or {})}
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            all_headers["Content-Type"] = "application/json"
        conn.request(method, path, body=data, headers=all_headers)
        res = conn.getresponse()
        payload = res.read()
        conn.close()
        return res.status, payload

    def test_lan_address_and_name_are_answered(self):
        for host in (f"192.0.2.10:{self.port}", f"devbox:{self.port}", f"DEVBOX:{self.port}", f"devbox.local:{self.port}", f"127.0.0.1:{self.port}"):
            status, body = self.request("GET", "/", host)
            self.assertEqual(200, status, host)
            self.assertIn(b'content="lan-token-456"', body)

    def test_other_hosts_and_origins_are_refused(self):
        self.assertEqual(403, self.request("GET", "/", f"evil.example:{self.port}")[0])  # DNS rebinding
        self.assertEqual(403, self.request("GET", "/", f"192.0.2.11:{self.port}")[0])
        lan = f"192.0.2.10:{self.port}"
        valid = {"companionsFile": {"companions": []}, "stories": []}
        token = {"X-Editor-Token": self.token}
        self.assertEqual(200, self.request("POST", "/api/validate", lan, valid, {**token, "Origin": f"http://{lan}"})[0])
        self.assertEqual(403, self.request("POST", "/api/validate", lan, valid, {**token, "Origin": "http://evil.example"})[0])
        self.assertEqual(403, self.request("GET", "/api/content", lan)[0])  # no token
        self.assertEqual(200, self.request("GET", "/api/content", lan, headers=token)[0])


class LanAddressTest(unittest.TestCase):
    def test_allowed_hosts(self):
        hosts = serve.allowed_hosts(8766, ["192.168.86.24"], "Sergi-PC")
        self.assertEqual(
            {"127.0.0.1:8766", "localhost:8766", "192.168.86.24:8766", "sergi-pc:8766", "sergi-pc.local:8766"},
            hosts,
        )
        self.assertEqual(serve.local_hosts(8766), serve.allowed_hosts(8766))

    def test_addresses_put_the_default_route_first_and_drop_unreachable_ones(self):
        others = ["192.168.56.1", "127.0.0.1", "169.254.10.3", "192.168.86.24", "fe80::1", "172.21.240.1"]
        self.assertEqual(["192.168.86.24", "192.168.56.1", "172.21.240.1"], serve.order_addresses("192.168.86.24", others))
        self.assertEqual(["192.168.56.1"], serve.order_addresses(None, ["192.168.56.1", "0.0.0.0"]))

    def test_this_machine_has_only_usable_addresses(self):
        for address in serve.lan_addresses():
            self.assertTrue(serve.usable_address(address), address)


class StaticHygieneTest(unittest.TestCase):
    def test_no_html_injection_sinks(self):
        static = helpers.REPO / "tools" / "content_editor" / "static"
        for path in sorted(static.rglob("*.js")):
            text = path.read_text(encoding="utf-8")
            for sink in ("innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval("):
                self.assertNotIn(sink, text, f"{path.name} uses {sink}")

    def test_no_inline_scripts(self):
        html = (helpers.REPO / "tools" / "content_editor" / "static" / "index.html").read_text(encoding="utf-8")
        self.assertFalse(re.search(r"<script(?![^>]*\bsrc=)(?![^>]*type=\"importmap\")", html), "inline <script> would be blocked by the CSP")
        # The one inline script, the import map, is allowed by its exact hash.
        self.assertEqual(1, html.count('<script type="importmap">'))
        self.assertTrue(serve.import_map_hash().startswith("'sha256-"))
        self.assertIn(serve.import_map_hash(), serve.SECURITY_HEADERS["Content-Security-Policy"])
        self.assertNotIn("unsafe-inline", serve.SECURITY_HEADERS["Content-Security-Policy"])
        self.assertNotIn(" on", re.sub(r"\s+", " ", html).replace("content=", "").lower().split("<body")[1].split(">")[0])


if __name__ == "__main__":
    unittest.main()
