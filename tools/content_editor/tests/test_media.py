import io
import unittest
from pathlib import Path

import config
import content_io
import kotlin_facts
import media
import shotlist
from tests import helpers


class MediaTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.facts = kotlin_facts.load(self.root)
        snap = content_io.Repo(self.root).load()
        self.rows = shotlist.rows_for(snap.companions, list(snap.stories.values()), snap.genres, self.facts)
        self.grove = self.root / config.VIDEO_DIR / "fantasy-sunlit-grove"

    def tearDown(self):
        helpers.remove_root(self.root)

    def state(self, clip_id):
        return media.inventory(self.root, self.rows).by_id()[clip_id]

    def test_placeholder_stills_everywhere(self):
        inv = media.inventory(self.root, self.rows)
        self.assertEqual(89, len(inv.clips))
        self.assertEqual(89, len(inv.pending()))
        self.assertEqual({"still"}, {c.status for c in inv.clips})
        self.assertEqual([], inv.orphans)

    def test_precedence_and_shadowing(self):
        (self.grove / "s1.mov").write_bytes(helpers.mp4())
        (self.grove / "s1.mp4").write_bytes(helpers.mp4())
        (self.grove / "s1.jpg").write_bytes(helpers.jpeg())
        clip = self.state("fantasy-sunlit-grove/s1")
        self.assertEqual(("s1.mp4", "s1.jpg", ["s1.mov"], "final"), (clip.video, clip.thumbnail, clip.shadowed, clip.status))
        self.assertNotIn("fantasy-sunlit-grove/s1", media.inventory(self.root, self.rows).pending())

    def test_video_without_thumbnail(self):
        (self.grove / "PH_s2.jpg").unlink()
        (self.grove / "s2.mp4").write_bytes(helpers.mp4())
        self.assertEqual("no-thumbnail", self.state("fantasy-sunlit-grove/s2").status)

    def test_wrong_case_is_not_found(self):
        (self.grove / "S3.mp4").write_bytes(helpers.mp4())
        clip = self.state("fantasy-sunlit-grove/s3")
        self.assertIsNone(clip.video)
        self.assertEqual(["S3.mp4"], clip.wrong_case)

    def test_orphans(self):
        (self.grove / "old-take.mp4").write_bytes(b"x")
        (self.root / config.VIDEO_DIR / "fantasy-old-story").mkdir()
        orphans = media.inventory(self.root, self.rows).orphans
        self.assertIn(f"{config.VIDEO_DIR}/fantasy-sunlit-grove/old-take.mp4", orphans)
        self.assertIn(f"{config.VIDEO_DIR}/fantasy-old-story", orphans)

    def test_pending_bytes(self):
        data = media.pending_bytes(["a/b", "c/d"])
        self.assertTrue(data.endswith(b"\na/b\nc/d\n"))
        self.assertNotIn(b"\r", data)

    def test_jpeg_info_and_sniff(self):
        path = self.root / "t.jpg"
        path.write_bytes(helpers.jpeg(640, 360))
        self.assertEqual((640, 360, True), media.jpeg_info(path))
        self.assertEqual("image", media.sniff(path))
        path.write_bytes(helpers.mp4())
        self.assertEqual("video", media.sniff(path))
        path.write_bytes(b"GIF89a....")
        self.assertIsNone(media.sniff(path))

    def test_staging(self):
        staging = media.Staging(self.root)
        data = helpers.mp4(fragmented=True)
        record = staging.receive(io.BytesIO(data), len(data), "take 3.MOV")
        self.assertEqual(("video", ".mov"), (record["kind"], record["ext"]))
        self.assertTrue(record["probe"]["fragmented"])
        image = helpers.jpeg()
        record = staging.receive(io.BytesIO(image), len(image), "thumb.jpg")
        self.assertEqual({"width": 640, "height": 360, "complete": True}, record["image"])
        with self.assertRaises(ValueError):
            staging.receive(io.BytesIO(b"not media at all"), 16, "x.txt")
        with self.assertRaises(ValueError):
            staging.receive(io.BytesIO(data[:10]), len(data), "short.mp4")
        self.assertEqual(2, len(list(staging.dir.iterdir())))

    def test_video_notes(self):
        row = next(r for r in self.rows if r.clip_id == "fantasy-sunlit-grove/s1-b")  # DANGER, 4 s target
        path = self.root / "v.mp4"
        path.write_bytes(helpers.mp4(fragmented=True, codec=b"hvc1", width=1440, height=1080, seconds=10))
        warnings, info = media.video_notes(media.ProbeCache().probe(path), row)
        text = " ".join(warnings)
        self.assertIn("Fragmented MP4", text)
        self.assertIn("HEVC", text)
        self.assertIn("16:9", text)
        self.assertTrue(any("off the 4 s target" in i for i in info))


if __name__ == "__main__":
    unittest.main()
