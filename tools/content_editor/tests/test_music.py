import copy
import io
import unittest

import config
import media
import service
from tests import helpers


class MusicTest(unittest.TestCase):
    """Story scores (2026-10-28): `music/<name>.mp3`, added and deleted in the Stories tab's Music card, picked by a
    story's `music` on Save, and checked by --check."""

    def setUp(self):
        self.root = helpers.make_root()
        self.stills = helpers.FakeStills()
        self.editor = service.Editor(self.root, stills_runner=self.stills)
        self.editor.sync()
        self.stills.calls = 0
        self.folder = self.root / config.MUSIC_DIR

    def tearDown(self):
        helpers.remove_root(self.root)

    def upload(self, data, name):
        return self.editor.upload(io.BytesIO(data), len(data), name)

    def add(self, track, seconds=3, name=None):
        upload = self.upload(helpers.mp3(seconds=seconds), name or f"{track}.mp3")
        return self.editor.add_music(track, upload["uploadId"])

    def payload(self):
        content = self.editor.content()
        return {
            "fingerprint": content["fingerprint"],
            "companionsFile": copy.deepcopy(content["companionsFile"]),
            "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
            "lobbyFile": copy.deepcopy(content["lobbyFile"]),
            "stories": [{"origin": s["origin"], "data": copy.deepcopy(s["data"])} for s in content["stories"]],
            "deleted": {"stories": [], "companions": []},
        }

    def pick(self, sid, track):
        payload = self.payload()
        story = next(e["data"] for e in payload["stories"] if e["origin"] == sid)
        if track is None:
            story.pop("music", None)
        else:
            story["music"] = track
        return self.editor.save(payload)

    def assert_api_error(self, status, code, call):
        with self.assertRaises(service.ApiError) as caught:
            call()
        self.assertEqual((status, code), (caught.exception.status, caught.exception.code), caught.exception.message)

    def test_a_score_is_added_under_its_name_and_listed(self):
        self.assertEqual([], self.editor.music()["tracks"])
        result = self.add("stone_against_sky", seconds=3, name="Stone_Against_Sky.mp3")
        self.assertEqual("stone_against_sky", result["track"])
        self.assertEqual(helpers.mp3(seconds=3), (self.folder / "stone_against_sky.mp3").read_bytes())
        track = result["tracks"][0]
        self.assertEqual(("stone_against_sky", "stone_against_sky.mp3", []), (track["id"], track["name"], track["usedBy"]))
        self.assertEqual("0:03, loops", track["info"][0])
        self.assertEqual("128 kbps 44.1 kHz stereo", track["info"][1])
        self.assertEqual([], track["warnings"])

    def test_a_score_of_the_same_name_is_replaced_and_the_old_one_trashed(self):
        self.add("stone_against_sky", seconds=3)
        result = self.add("stone_against_sky", seconds=2, name="take2.mp3")
        self.assertTrue(result["trashed"][0].endswith("/stone_against_sky.mp3"))
        self.assertEqual(helpers.mp3(seconds=2), (self.folder / "stone_against_sky.mp3").read_bytes())
        self.assertEqual(["stone_against_sky.mp3"], sorted(p.name for p in self.folder.iterdir()))

    def test_a_score_needs_a_name_the_app_accepts_and_an_mp3(self):
        upload = self.upload(helpers.mp3(), "x.mp3")
        for bad in ("Stone", "stone against", "1st", "", None):
            with self.subTest(bad):
                self.assert_api_error(400, "bad_name", lambda: self.editor.add_music(bad, upload["uploadId"]))
        thumb = self.upload(helpers.jpeg(), "thumbnail.jpg")
        self.assert_api_error(400, "bad_upload", lambda: self.editor.add_music("stone", thumb["uploadId"]))
        self.assert_api_error(404, "unknown_upload", lambda: self.editor.add_music("stone", "nope"))

    def test_a_story_picks_a_score_on_save_and_only_one_on_disk(self):
        self.add("beneath_the_ancient_boughs")
        self.pick("fantasy-sunlit-grove", "beneath_the_ancient_boughs")
        saved = (self.root / config.DOCS_CONTENT / "stories" / "fantasy-sunlit-grove.json").read_text(encoding="utf-8")
        self.assertIn('  "music": "beneath_the_ancient_boughs",\n  "scenes": [', saved)
        self.assertEqual(saved, (self.root / config.ASSETS_CONTENT / "stories" / "fantasy-sunlit-grove.json").read_text(encoding="utf-8"))
        self.assertEqual(["fantasy-sunlit-grove"], self.editor.music()["tracks"][0]["usedBy"])
        ok, lines = self.editor.check()
        self.assertTrue(ok, lines)
        self.assertIn("music: 1 scores; 1 of 6 stories have one", lines)
        # A score that isn't on disk can't be saved.
        with self.assertRaises(service.ApiError) as caught:
            self.pick("scifi-red-dust", "no_such_score")
        self.assertEqual(422, caught.exception.status)
        self.assertTrue(any("there's no no_such_score.mp3" in e["message"] for e in caught.exception.extra["errors"]))

    def test_delete_takes_only_a_score_no_saved_story_uses(self):
        self.add("stone_against_sky")
        self.pick("scifi-red-dust", "stone_against_sky")
        self.assert_api_error(409, "in_use", lambda: self.editor.delete_music("stone_against_sky"))
        self.pick("scifi-red-dust", None)
        result = self.editor.delete_music("stone_against_sky")
        self.assertEqual([], result["tracks"])
        self.assertTrue(result["trashed"][0].endswith("/stone_against_sky.mp3"))
        self.assertTrue(self.folder.is_dir())  # the folder stays: the app's tests read it
        self.assert_api_error(404, "nothing", lambda: self.editor.delete_music("stone_against_sky"))

    def test_a_storys_opening_music_uses_its_score_too(self):
        # A story's opening music (2026-11-26): saved after the score, listed as a use, and kept from Delete and the
        # check's unused warning.
        self.add("stone_against_sky")
        self.add("the_gates_of_highcrest")
        payload = self.payload()
        story = next(e["data"] for e in payload["stories"] if e["origin"] == "fantasy-sunlit-grove")
        story.update(music="stone_against_sky", openingMusic="the_gates_of_highcrest")
        self.editor.save(payload)
        saved = (self.root / config.DOCS_CONTENT / "stories" / "fantasy-sunlit-grove.json").read_text(encoding="utf-8")
        self.assertIn('  "music": "stone_against_sky",\n  "openingMusic": "the_gates_of_highcrest",\n  "scenes": [', saved)
        used = {t["id"]: t["usedBy"] for t in self.editor.music()["tracks"]}
        self.assertEqual(["fantasy-sunlit-grove"], used["the_gates_of_highcrest"])
        self.assert_api_error(409, "in_use", lambda: self.editor.delete_music("the_gates_of_highcrest"))
        ok, lines = self.editor.check()
        self.assertTrue(ok, lines)
        self.assertFalse(any("the_gates_of_highcrest.mp3: no story uses it" in line for line in lines), lines)

    def test_check_counts_scores_warns_on_unused_ones_and_fails_on_strays(self):
        self.add("stone_against_sky")
        ok, lines = self.editor.check()
        self.assertTrue(ok, lines)
        self.assertIn("music: 1 scores; 0 of 6 stories have one", lines)
        self.assertIn(f"WARN  {config.MUSIC_DIR}/stone_against_sky.mp3: no story uses it", lines)
        (self.folder / "Beneath_the_Ancient_Boughs.mp3").write_bytes(helpers.mp3())
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any(line.startswith(f"ERROR {config.MUSIC_DIR}/Beneath_the_Ancient_Boughs.mp3: no story can name it") for line in lines), lines)
        listing = self.editor.music()
        self.assertEqual(["stone_against_sky"], [t["id"] for t in listing["tracks"]])
        self.assertEqual([f"{config.MUSIC_DIR}/Beneath_the_Ancient_Boughs.mp3"], listing["strays"])
        # A stray goes to the trash like any unused media file.
        self.editor.trash_orphan(f"{config.MUSIC_DIR}/Beneath_the_Ancient_Boughs.mp3")
        self.assertTrue(self.editor.check()[0])

    def test_an_unreadable_score_fails_the_check(self):
        self.folder.mkdir(parents=True)
        (self.folder / "broken.mp3").write_bytes(helpers.jpeg())
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any(line.startswith(f"ERROR {config.MUSIC_DIR}/broken.mp3: ") and "not an MP3" in line for line in lines), lines)

    def test_music_tracks_and_notes(self):
        self.folder.mkdir(parents=True)
        # (Distinct names: macOS and Windows disks don't keep two names that differ only in case.)
        for name in ("b_score.mp3", "a_score.mp3", "Big_Score.mp3", "2nd.mp3", "notes.txt"):
            (self.folder / name).write_bytes(helpers.mp3())
        tracks, strays = media.music_tracks(self.root, "^[a-z][a-z0-9_]*$")
        self.assertEqual(["a_score", "b_score"], tracks)
        self.assertEqual(["2nd.mp3", "Big_Score.mp3", "notes.txt"], strays)
        warnings, info = media.music_notes({"error": None, "layer": 3, "version": "MPEG-1", "durationS": 178.4, "bitrateKbps": 192, "vbr": False, "sampleRate": 44100, "channels": 2})
        self.assertEqual(([], ["2:58, loops", "192 kbps 44.1 kHz stereo"]), (warnings, info))
        self.assertEqual(["can't read the file"], media.music_notes(None)[0])
