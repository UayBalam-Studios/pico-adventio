"""tools/clips.py (PRD §6.5): the shot-list delegate and `check` over a temporary root."""
import contextlib
import importlib.util
import io
import unittest
from unittest import mock

import config
from tests import helpers

_SPEC = importlib.util.spec_from_file_location("clips_cli", helpers.REPO / "tools" / "clips.py")
clips = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(clips)

STORY = "scifi-red-dust"


class ClipsCliTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.folder = self.root / config.VIDEO_DIR / STORY

    def tearDown(self):
        helpers.remove_root(self.root)

    def run_cli(self, *argv):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = clips.main(list(argv) + ["--root", str(self.root)])
        return code, out.getvalue()

    def final(self, name="s1", video=None, thumb=None, ext=".mp4"):
        """A final clip in the story folder: s1 is a SCENARIO beat, 6-10 s in the shot list."""
        (self.folder / f"{name}{ext}").write_bytes(helpers.mp4() if video is None else video)
        if thumb is not False:
            (self.folder / f"{name}.jpg").write_bytes(helpers.jpeg() if thumb is None else thumb)

    def test_stills_only_pass_unless_finals_are_required(self):
        code, out = self.run_cli("check", "--all")
        self.assertEqual(0, code, out)
        self.assertIn("84 clips: 0 final, 0 placeholder-video, 84 still", out)
        self.assertIn("check passed (0 errors, 0 warnings)", out)
        code, out = self.run_cli("check", "--story", STORY, "--require-final")
        self.assertEqual(1, code)
        self.assertIn(f"ERROR {STORY}/s1: no final video yet", out)

    def test_a_good_final_clip_passes_with_its_row(self):
        self.final()
        code, out = self.run_cli("check", "--story", STORY)
        self.assertEqual(0, code, out)
        row = next(line for line in out.splitlines() if line.startswith(f"{STORY}/s1 "))
        for cell in ("final", "s1.mp4", "H.264 High", "1920x1080", "30", "6.0 / 6-10 s", "s1.jpg 640x360"):
            self.assertIn(cell, row)

    def test_fragmented_hevc_and_lfs_videos_fail(self):
        cases = {
            "fragmented": helpers.mp4(fragmented=True),
            "HEVC video": helpers.mp4(codec=b"hvc1"),
            "Git LFS pointer": b"version https://git-lfs.github.com/spec/v1\noid sha256:00\nsize 1\n",
        }
        for expected, data in cases.items():
            with self.subTest(expected):
                self.final(video=data)
                code, out = self.run_cli("check", "--story", STORY)
                self.assertEqual(1, code, out)
                self.assertIn(expected, out)

    def test_thumbnails_must_be_complete_640x360_jpegs(self):
        cases = {"1280x720; thumbnails are 640x360": helpers.jpeg(1280, 720), "cut short": helpers.jpeg()[:-2], "not a JPEG": b"GIF89a"}
        for expected, data in cases.items():
            with self.subTest(expected):
                self.final(thumb=data)
                code, out = self.run_cli("check", "--story", STORY)
                self.assertEqual(1, code, out)
                self.assertIn(expected, out)

    def test_a_video_without_a_thumbnail_fails(self):
        (self.folder / "PH_s1.jpg").unlink()
        self.final(thumb=False)
        code, out = self.run_cli("check", "--story", STORY)
        self.assertEqual(1, code)
        self.assertIn("a video without a thumbnail", out)

    def test_wrong_letter_case_fails_and_a_shadowed_video_warns(self):
        (self.folder / "S2.mp4").write_bytes(helpers.mp4())
        self.final(name="s3")
        (self.folder / "s3.mov").write_bytes(helpers.mp4(brand=b"qt  "))
        code, out = self.run_cli("check", "--story", STORY)
        self.assertEqual(1, code)
        self.assertIn("S2.mp4 has the wrong letter case", out)
        self.assertIn("WARN  scifi-red-dust/s3: s3.mov is ignored because s3.mp4 wins", out)

    def test_length_bitrate_and_budget_warn_unless_strict(self):
        self.final(video=helpers.mp4(seconds=12))
        with mock.patch.object(config, "VIDEO_BUDGET_BYTES", 1000), mock.patch.object(config, "MAX_CLIP_MBPS", 0.0001):
            code, out = self.run_cli("check", "--story", STORY)
            self.assertEqual(0, code, out)
            self.assertIn("12.0 s; the shot list allows 6-10 s", out)
            self.assertIn("Mbps, over PERF-08's", out)
            self.assertIn("over PERF-08's 0.0 MB", out)
            self.assertIn("(0 errors, 3 warnings)", out)
            code, out = self.run_cli("check", "--story", STORY, "--strict")
            self.assertEqual(1, code)
            self.assertIn("(3 errors, 0 warnings)", out)

    def test_scope_and_unknown_stories(self):
        code, out = self.run_cli("check", "--story", STORY)
        self.assertEqual(0, code, out)
        clip_rows = [line for line in out.splitlines() if " still " in line]
        self.assertEqual(14, len(clip_rows))
        self.assertTrue(all(line.startswith(f"{STORY}/") for line in clip_rows))
        self.assertIn(f"clips.py check: --story {STORY}", out)
        code, out = self.run_cli("check", "--story", "no-such-story")
        self.assertEqual(2, code)
        self.assertIn("unknown story id: no-such-story", out)

    def test_orphans_warn(self):
        (self.folder / "s9.mp4").write_bytes(helpers.mp4())
        code, out = self.run_cli("check", "--all")
        self.assertEqual(0, code, out)
        self.assertIn(f"WARN  {config.VIDEO_DIR}/{STORY}/s9.mp4: no clip uses it", out)

    def test_report_file_holds_the_printed_report(self):
        target = self.root / "out" / "clips_check.txt"
        code, out = self.run_cli("check", "--story", STORY, "--report", str(target))
        self.assertEqual(0, code)
        text = target.read_text(encoding="utf-8")
        self.assertTrue(text.startswith(f"# python3.11 -I -B tools/clips.py check --story {STORY} --report"))
        self.assertTrue(text.endswith(out))

    def test_shotlist_delegates_to_the_editor(self):
        code, out = self.run_cli("shotlist")
        self.assertEqual(0, code)
        self.assertIn("84 rows", out)


if __name__ == "__main__":
    unittest.main()
