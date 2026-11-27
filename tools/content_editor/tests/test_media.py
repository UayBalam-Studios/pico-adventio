import io
import unittest
from pathlib import Path

import config
import content_io
import media
import shotlist
from tests import helpers


class MediaTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        snap = content_io.Repo(self.root).load()
        self.rows = shotlist.rows_for(list(snap.stories.values()), snap.genres)
        self.grove = self.root / config.VIDEO_DIR / "fantasy-sunlit-grove"

    def tearDown(self):
        helpers.remove_root(self.root)

    def state(self, clip_id):
        return media.inventory(self.root, self.rows).by_id()[clip_id]

    def test_placeholder_stills_everywhere(self):
        inv = media.inventory(self.root, self.rows)
        self.assertEqual(84, len(inv.clips))
        self.assertEqual(84, len(inv.pending()))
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
        # A voice track (2026-10-27), with or without an ID3 tag.
        path.write_bytes(helpers.mp3())
        self.assertEqual("audio", media.sniff(path))
        path.write_bytes(helpers.mp3(id3=False))
        self.assertEqual("audio", media.sniff(path))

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

    def test_voice_tracks_are_found_by_exact_name_and_strays_are_unused(self):
        voice = self.root / config.VOICE_DIR / "fantasy-sunlit-grove"
        voice.mkdir(parents=True)
        (voice / "intro.mp3").write_bytes(helpers.mp3())
        (voice / "S1.mp3").write_bytes(helpers.mp3())
        (voice / "s9.mp3").write_bytes(helpers.mp3())
        (self.root / config.VOICE_DIR / "no-such-story").mkdir()
        inv = media.inventory(self.root, self.rows)
        clips = inv.by_id()
        self.assertEqual("intro.mp3", clips["fantasy-sunlit-grove/intro"].voice)
        self.assertIsNone(clips["fantasy-sunlit-grove/s1"].voice)
        self.assertEqual(["S1.mp3"], clips["fantasy-sunlit-grove/s1"].voice_wrong_case)
        self.assertIn(f"{config.VOICE_DIR}/fantasy-sunlit-grove/s9.mp3", inv.orphans)
        self.assertIn(f"{config.VOICE_DIR}/no-such-story", inv.orphans)
        # Voices don't change what's pending: that's the clips without video.
        self.assertIn("fantasy-sunlit-grove/intro", inv.pending())

    def test_staging_an_mp3_and_its_notes(self):
        row = next(r for r in self.rows if r.clip_id == "fantasy-sunlit-grove/s1")  # SCENARIO, plays once, 10 s
        staging = media.Staging(self.root)
        data = helpers.mp3(seconds=12)
        record = staging.receive(io.BytesIO(data), len(data), "sg_s1_intro.mp3")
        self.assertEqual(("audio", ".mp3"), (record["kind"], record["ext"]))
        warnings, info = media.voice_notes(record["probe"], row)
        self.assertEqual([], warnings)
        self.assertIn("12.0 s, plays once (its 10 s clip holds its last frame meanwhile)", info)
        self.assertIn("128 kbps 44.1 kHz stereo", info)

    def test_video_notes(self):
        row = next(r for r in self.rows if r.clip_id == "fantasy-sunlit-grove/s1-b")  # DANGER, 4-10 s
        path = self.root / "v.mp4"
        path.write_bytes(helpers.mp4(fragmented=True, codec=b"hvc1", width=1440, height=1080, seconds=12))
        warnings, info = media.video_notes(media.ProbeCache().probe(path), row)
        text = " ".join(warnings)
        self.assertIn("Fragmented MP4", text)
        self.assertIn("HEVC", text)
        self.assertIn("16:9", text)
        self.assertTrue(any("outside the 4-10 s range" in i for i in info))

    def test_lengths_up_to_10_s_pass(self):
        # Generated clips vary, most are 10 s (2026-10-22): each beat passes from its old length up to 10 s.
        rows = {r.clip_id: r for r in self.rows}
        intro, danger = rows["fantasy-sunlit-grove/intro"], rows["fantasy-sunlit-grove/s1-b"]
        self.assertEqual(((8, 10), (4, 10)), ((intro.min_s, intro.target_s), (danger.min_s, danger.target_s)))
        self.assertEqual([False, True, True, True, False], [intro.length_fits(d) for d in (7.4, 7.5, 9.0, 10.5, 10.6)])
        self.assertTrue(danger.length_fits(6.4))


if __name__ == "__main__":
    unittest.main()
