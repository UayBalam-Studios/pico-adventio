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

    def test_save_flow_over_http(self):
        res, body = self.api("GET", "/api/content")
        content = json.loads(body)
        payload = {
            "fingerprint": content["fingerprint"],
            "companionsFile": content["companionsFile"],
            "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
            "stories": content["stories"],
            "deleted": {"stories": [], "companions": []},
        }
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


class StaticHygieneTest(unittest.TestCase):
    def test_no_html_injection_sinks(self):
        static = helpers.REPO / "tools" / "content_editor" / "static"
        for path in sorted(static.rglob("*.js")):
            text = path.read_text(encoding="utf-8")
            for sink in ("innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval("):
                self.assertNotIn(sink, text, f"{path.name} uses {sink}")

    def test_no_inline_scripts(self):
        html = (helpers.REPO / "tools" / "content_editor" / "static" / "index.html").read_text(encoding="utf-8")
        self.assertFalse(re.search(r"<script(?![^>]*\bsrc=)", html), "inline <script> would be blocked by the CSP")
        self.assertNotIn(" on", re.sub(r"\s+", " ", html).replace("content=", "").lower().split("<body")[1].split(">")[0])


if __name__ == "__main__":
    unittest.main()
