import io
import os
import unittest
from unittest import mock

import config
import service
from tests import helpers


class ClipsTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.stills = helpers.FakeStills()
        self.editor = service.Editor(self.root, stills_runner=self.stills)
        self.editor.sync()
        self.stills.calls = 0
        self.folder = self.root / config.VIDEO_DIR / "scifi-red-dust"

    def tearDown(self):
        helpers.remove_root(self.root)

    def upload(self, data, name, clip_id=None):
        return self.editor.upload(io.BytesIO(data), len(data), name, clip_id)

    def pending(self):
        return (self.root / config.PENDING).read_text(encoding="utf-8")

    def assert_api_error(self, status, code, call):
        with self.assertRaises(service.ApiError) as caught:
            call()
        self.assertEqual((status, code), (caught.exception.status, caught.exception.code), caught.exception.message)

    def test_listing_groups_and_statuses(self):
        clips = self.editor.clips()
        self.assertEqual(84, sum(len(g["clips"]) for g in clips["groups"]))
        self.assertEqual({"story"}, {g["kind"] for g in clips["groups"]})  # companions have no clips (2026-10-19)
        self.assertEqual(6, len(clips["groups"]))
        clip = next(c for g in clips["groups"] for c in g["clips"] if c["clipId"] == "scifi-red-dust/s1")
        self.assertEqual(("still", "PH_s1.jpg", False), (clip["status"], clip["thumbnail"]["name"], clip["thumbnail"]["final"]))
        self.assertIn("first-person", clip["brief"])

    def test_apply_video_and_thumbnail(self):
        video = self.upload(helpers.mp4(seconds=6), "take.mp4", "scifi-red-dust/s1")
        self.assertEqual("video", video["kind"])
        self.assertFalse(video["notes"]["warnings"])
        self.assertTrue(any("within the 6-10 s range" in i for i in video["notes"]["info"]))
        thumb = self.upload(helpers.jpeg(), "thumbnail.jpg")
        result = self.editor.apply_clip("scifi-red-dust/s1", video["uploadId"], thumb["uploadId"])
        self.assertEqual("final", result["clip"]["status"])
        names = {p.name for p in self.folder.iterdir()}
        self.assertIn("s1.mp4", names)
        self.assertIn("s1.jpg", names)
        self.assertNotIn("PH_s1.jpg", names)
        self.assertNotIn("scifi-red-dust/s1\n", self.pending())
        ok, lines = self.editor.check()
        self.assertTrue(ok, lines)

    def test_a_new_video_needs_a_thumbnail(self):
        video = self.upload(helpers.mp4(), "take.mp4")
        self.assert_api_error(400, "thumbnail_required", lambda: self.editor.apply_clip("scifi-red-dust/s1", video["uploadId"], None))
        wrong = self.upload(helpers.jpeg(1280, 720), "big.jpg")
        self.assert_api_error(400, "bad_thumbnail", lambda: self.editor.apply_clip("scifi-red-dust/s1", None, wrong["uploadId"]))

    def test_replacing_mov_with_mp4_trashes_the_old_files(self):
        (self.folder / "s1.mov").write_bytes(helpers.mp4(brand=b"qt  "))
        (self.folder / "s1.jpg").write_bytes(helpers.jpeg())
        (self.folder / "PH_s1.jpg").unlink()
        video = self.upload(helpers.mp4(fragmented=True), "new.mp4")
        thumb = self.upload(helpers.jpeg(), "t.jpg")
        result = self.editor.apply_clip("scifi-red-dust/s1", video["uploadId"], thumb["uploadId"])
        self.assertEqual({"s1.mov", "s1.jpg"}, {p.rsplit("/", 1)[1] for p in result["trashed"]})
        self.assertTrue(all(f"/{config.TRASH_DIR}/" in p and "/app/src/" not in p for p in result["trashed"]))
        self.assertEqual({"s1.mp4", "s1.jpg"}, {p.name for p in self.folder.iterdir() if p.name.startswith("s1.")})
        self.assertTrue(any("Fragmented" in w for w in result["clip"]["warnings"]))

    def test_remove_brings_back_the_placeholder(self):
        video = self.upload(helpers.mp4(), "take.mp4")
        thumb = self.upload(helpers.jpeg(), "t.jpg")
        self.editor.apply_clip("scifi-red-dust/s2", video["uploadId"], thumb["uploadId"])
        self.assert_api_error(400, "thumbnail_required", lambda: self.editor.remove_clip("scifi-red-dust/s2", False, True))
        result = self.editor.remove_clip("scifi-red-dust/s2", True, True)
        self.assertEqual(2, len(result["trashed"]))
        self.assertEqual(1, self.stills.calls)
        self.assertEqual("still", result["clip"]["status"])
        self.assertIn("scifi-red-dust/s2\n", self.pending())

    def test_orphans_go_to_the_trash(self):
        (self.folder / "old-take.mp4").write_bytes(b"x")
        orphan = f"{config.VIDEO_DIR}/scifi-red-dust/old-take.mp4"
        self.assertIn(orphan, self.editor.clips()["orphans"])
        self.editor.trash_orphan(orphan)
        self.assertNotIn(orphan, self.editor.clips()["orphans"])
        self.assert_api_error(404, "unknown_orphan", lambda: self.editor.trash_orphan("docs/content/genres.json"))

    def test_probe_path_warning(self):
        grove = self.root / config.VIDEO_DIR / "fantasy-sunlit-grove"
        clip = next(c for g in self.editor.clips()["groups"] for c in g["clips"] if c["clipId"] == "fantasy-sunlit-grove/s1-a")
        self.assertTrue(any("debug probe" in w for w in clip["warnings"]))  # s1-a.mov isn't in the fixture root
        (grove / "s1-a.mov").write_bytes(helpers.mp4(brand=b"qt  "))
        clip = next(c for g in self.editor.clips()["groups"] for c in g["clips"] if c["clipId"] == "fantasy-sunlit-grove/s1-a")
        self.assertFalse(any("debug probe" in w for w in clip["warnings"]))

    def test_a_voice_track_is_set_replaced_and_removed(self):
        voice = self.root / config.VOICE_DIR / "scifi-red-dust"
        upload = self.upload(helpers.mp3(seconds=3), "sg_s1_intro.mp3", "scifi-red-dust/s1")
        self.assertEqual("audio", upload["kind"])
        self.assertIn("3.0 s, plays once", upload["notes"]["info"][0])
        result = self.editor.apply_voice("scifi-red-dust/s1", upload["uploadId"])
        self.assertEqual("s1.mp3", result["clip"]["voice"]["name"])
        self.assertEqual("scifi-red-dust/s1.mp3", result["clip"]["voice"]["path"])
        self.assertEqual(helpers.mp3(seconds=3), (voice / "s1.mp3").read_bytes())
        self.assertEqual(1, self.editor.clips()["voiceCount"])
        # A new take replaces it; the old one goes to the trash.
        again = self.upload(helpers.mp3(seconds=2), "take2.mp3", "scifi-red-dust/s1")
        result = self.editor.apply_voice("scifi-red-dust/s1", again["uploadId"])
        self.assertTrue(result["trashed"][0].endswith("/s1.mp3"))
        self.assertEqual(helpers.mp3(seconds=2), (voice / "s1.mp3").read_bytes())
        ok, lines = self.editor.check()
        self.assertTrue(ok, lines)
        self.assertIn("voices: 1 of 84 beats have a voice track", lines)
        result = self.editor.remove_voice("scifi-red-dust/s1")
        self.assertIsNone(result["clip"]["voice"])
        self.assertFalse(voice.exists())  # an empty story folder goes too
        self.assert_api_error(404, "nothing", lambda: self.editor.remove_voice("scifi-red-dust/s1"))

    def test_a_voice_must_be_an_mp3(self):
        thumb = self.upload(helpers.jpeg(), "thumbnail.jpg")
        self.assert_api_error(400, "bad_upload", lambda: self.editor.apply_voice("scifi-red-dust/s1", thumb["uploadId"]))
        self.assert_api_error(404, "unknown_clip", lambda: self.editor.apply_voice("scifi-red-dust/s9", thumb["uploadId"]))

    def test_unknown_clip_and_upload(self):
        self.assert_api_error(404, "unknown_clip", lambda: self.editor.apply_clip("scifi-red-dust/s9", "x", None))
        self.assert_api_error(404, "unknown_upload", lambda: self.editor.apply_clip("scifi-red-dust/s1", None, "nope"))
        self.assert_api_error(400, "bad_upload", lambda: self.upload(b"plain text, not media", "x.mp4"))

    @unittest.skipUnless(os.name == "nt", "Windows file locking")
    def test_a_locked_file_is_reported_and_nothing_changes(self):
        (self.folder / "s1.mp4").write_bytes(helpers.mp4())
        (self.folder / "s1.jpg").write_bytes(helpers.jpeg())
        video = self.upload(helpers.mp4(seconds=4), "new.mp4")
        with mock.patch.object(config, "LOCK_RETRIES", 1), open(self.folder / "s1.mp4", "rb"):
            self.assert_api_error(423, "locked_file", lambda: self.editor.apply_clip("scifi-red-dust/s1", video["uploadId"], None))
        self.assertTrue((self.folder / "s1.mp4").is_file())
        self.assertTrue((self.folder / "s1.jpg").is_file())


if __name__ == "__main__":
    unittest.main()
