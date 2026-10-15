import tempfile
import unittest
from pathlib import Path

import mp4probe
from tests import helpers


class Mp4ProbeTest(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp(prefix="probe-test-"))

    def tearDown(self):
        helpers.remove_root(self.dir)

    def probe(self, data, name="clip.mp4"):
        path = self.dir / name
        path.write_bytes(data)
        return mp4probe.probe(path)

    def test_plain_faststart_h264(self):
        result = self.probe(helpers.mp4())
        self.assertIsNone(result["error"])
        self.assertEqual("mp4", result["container"])
        self.assertTrue(result["faststart"])
        self.assertFalse(result["fragmented"])
        self.assertEqual(6.0, result["durationS"])
        video = result["video"]
        self.assertEqual(("H.264", "High", "4.0", 1920, 1080, 30.0), (video["codecName"], video["profile"], video["level"], video["width"], video["height"], video["fps"]))
        self.assertFalse(result["audio"])

    def test_index_at_the_end(self):
        self.assertFalse(self.probe(helpers.mp4(faststart=False))["faststart"])

    def test_fragmented(self):
        result = self.probe(helpers.mp4(fragmented=True))
        self.assertTrue(result["fragmented"])
        self.assertEqual(2, result["fragments"])
        self.assertEqual(6.0, result["durationS"])  # from mehd

    def test_hevc_and_quicktime(self):
        result = self.probe(helpers.mp4(codec=b"hvc1", brand=b"qt  ", audio=True), "clip.mov")
        self.assertEqual("mov", result["container"])
        self.assertEqual("HEVC", result["video"]["codecName"])
        self.assertTrue(result["audio"])

    def test_truncated_file_reports_an_error(self):
        data = helpers.mp4()
        result = self.probe(data[: len(data) // 2])
        self.assertIsNotNone(result["error"])

    def test_lfs_pointer(self):
        result = self.probe(mp4probe.LFS_POINTER + b"\noid sha256:abc\nsize 12\n")
        self.assertTrue(result["lfsPointer"])
        self.assertIn("LFS", result["error"])

    def test_not_a_video(self):
        self.assertIsNotNone(self.probe(helpers.box(b"ftyp", b"isom" + bytes(8)) + helpers.box(b"mdat", bytes(8)))["error"])
        self.assertIsNotNone(self.probe(b"hello")["error"])


if __name__ == "__main__":
    unittest.main()
