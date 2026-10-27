import tempfile
import unittest
from pathlib import Path

import mp3probe
from tests import helpers


class Mp3ProbeTest(unittest.TestCase):
    """The voice tracks' reader (2026-10-27): the first frame's fields and the duration, without ffmpeg."""

    def setUp(self):
        self.dir = Path(tempfile.mkdtemp(prefix="mp3-probe-test-"))

    def tearDown(self):
        helpers.remove_root(self.dir)

    def probe(self, data, name="voice.mp3"):
        path = self.dir / name
        path.write_bytes(data)
        return mp3probe.probe(path)

    def test_a_constant_bitrate_file_after_an_id3_tag(self):
        result = self.probe(helpers.mp3(seconds=3))
        self.assertIsNone(result["error"])
        self.assertEqual(("MPEG-1", 3, 128, 44100, 2, False), (result["version"], result["layer"], result["bitrateKbps"], result["sampleRate"], result["channels"], result["vbr"]))
        # 3 s of 417-byte frames, timed from the size at 128 kbps.
        self.assertAlmostEqual(3.0, result["durationS"], delta=0.03)

    def test_without_a_tag_and_with_an_info_header(self):
        self.assertAlmostEqual(2.0, self.probe(helpers.mp3(seconds=2, id3=False))["durationS"], delta=0.03)
        # The Info header's frame count wins: 100 frames of 1152 samples at 44.1 kHz.
        result = self.probe(helpers.mp3(seconds=2, xing_frames=100))
        self.assertAlmostEqual(100 * 1152 / 44100, result["durationS"], places=3)
        self.assertFalse(result["vbr"])

    def test_not_an_mp3_and_an_lfs_pointer(self):
        self.assertIn("not an MP3", self.probe(helpers.jpeg())["error"])
        pointer = self.probe(mp3probe.LFS_POINTER + b"\noid sha256:00\nsize 1\n")
        self.assertTrue(pointer["lfsPointer"])
        self.assertIn("Git LFS pointer", pointer["error"])
        self.assertIn("can't read", mp3probe.probe(self.dir / "missing.mp3")["error"])
