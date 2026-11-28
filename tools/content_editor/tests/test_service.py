import copy
import json
import unittest
from unittest import mock

import config
import fsops
import service
from tests import helpers


class ServiceTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.stills = helpers.FakeStills()
        self.editor = service.Editor(self.root, stills_runner=self.stills)
        self.editor.sync()  # derived files exist, like in the real repo
        self.stills.calls = 0

    def tearDown(self):
        helpers.remove_root(self.root)

    def payload(self):
        content = self.editor.content()
        return {
            "fingerprint": content["fingerprint"],
            "companionsFile": copy.deepcopy(content["companionsFile"]),
            "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
            "lobbyFile": copy.deepcopy(content["lobbyFile"]),
            "genresFile": copy.deepcopy(content["genresFile"]),
            "stories": copy.deepcopy(content["stories"]),
            "deleted": {"stories": [], "companions": []},
        }

    def story(self, payload, sid):
        return next(e["data"] for e in payload["stories"] if e["origin"] == sid)

    def docs(self, rel):
        return self.root / config.DOCS_CONTENT / rel

    def assets(self, rel):
        return self.root / config.ASSETS_CONTENT / rel

    def assert_api_error(self, status, code, call):
        with self.assertRaises(service.ApiError) as caught:
            call()
        self.assertEqual((status, code), (caught.exception.status, caught.exception.code), caught.exception.message)
        return caught.exception

    def test_unchanged_save_writes_nothing(self):
        result = self.editor.save(self.payload())
        self.assertEqual([], result["written"])
        self.assertEqual(0, self.stills.calls)

    def test_edit_writes_docs_and_assets_identically(self):
        payload = self.payload()
        self.story(payload, "scifi-red-dust")["title"] = "Red Dust Relay II"
        dry = self.editor.save(payload, dry_run=True)["plan"]
        # A title isn't part of any shot brief, so the shot list stays as it is.
        self.assertEqual(
            ["docs/content/stories/scifi-red-dust.json", "app/src/main/assets/content/stories/scifi-red-dust.json"],
            dry["writes"],
        )
        self.editor.save(payload)
        rel = "stories/scifi-red-dust.json"
        self.assertEqual(self.docs(rel).read_bytes(), self.assets(rel).read_bytes())
        self.assertEqual("Red Dust Relay II", helpers.load_json(self.docs(rel))["title"])
        self.assertTrue(self.docs(rel).read_bytes().endswith(b"\n"))
        self.assertTrue(self.editor.check()[0])

    def test_brief_edit_rewrites_the_shot_list(self):
        payload = self.payload()
        self.story(payload, "scifi-red-dust")["scenes"][1]["video"] = "a quiet control room glowing amber"
        self.assertIn("docs/video/shotlist.csv", self.editor.save(payload)["written"])
        self.assertIn("A quiet control room glowing amber.", (self.root / config.SHOTLIST).read_text(encoding="utf-8"))

    def test_lobby_edit_writes_both_copies(self):
        payload = self.payload()
        payload["lobbyFile"]["props"].append({"asset": "rock_cluster", "slot": "LEFT_OUTER", "yawDeg": 15})
        payload["lobbyFile"]["props"][0]["yawDeg"] = 30
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual(["docs/content/lobby.json", "app/src/main/assets/content/lobby.json"], plan["writes"])
        self.editor.save(payload)
        self.assertEqual(self.docs("lobby.json").read_bytes(), self.assets("lobby.json").read_bytes())
        saved = helpers.load_json(self.docs("lobby.json"))
        self.assertEqual(["LEFT_FLANK", "RIGHT_FLANK", "LEFT_OUTER"], [p["slot"] for p in saved["props"]])
        self.assertEqual(30, saved["props"][0]["yawDeg"])
        self.assertEqual(["version", "props"], list(saved))
        self.assertTrue(self.editor.check()[0])

    def test_lobby_problems_block_save_and_an_absent_lobby_is_kept(self):
        payload = self.payload()
        payload["lobbyFile"]["props"][1]["slot"] = "LEFT_FLANK"
        error = self.assert_api_error(422, "invalid", lambda: self.editor.save(payload))
        self.assertTrue(any(e["path"] == "lobby.props" for e in error.extra["errors"]))
        payload = self.payload()
        payload["lobbyFile"] = ["not", "an", "object"]
        self.assert_api_error(400, "malformed", lambda: self.editor.save(payload))
        before = self.docs("lobby.json").read_bytes()
        payload = self.payload()
        del payload["lobbyFile"]
        self.story(payload, "scifi-red-dust")["title"] = "Red Dust Relay II"
        self.assertNotIn("docs/content/lobby.json", self.editor.save(payload)["written"])
        self.assertEqual(before, self.docs("lobby.json").read_bytes())

    def test_hiding_a_genre_and_a_story_writes_both_copies(self):
        payload = self.payload()
        next(g for g in payload["genresFile"]["genres"] if g["id"] == "ACTION")["hidden"] = True
        self.story(payload, "scifi-red-dust")["hidden"] = True
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual(
            [
                "docs/content/genres.json",
                "docs/content/stories/scifi-red-dust.json",
                "app/src/main/assets/content/genres.json",
                "app/src/main/assets/content/stories/scifi-red-dust.json",
            ],
            plan["writes"],
        )
        self.editor.save(payload)
        for rel in ("genres.json", "stories/scifi-red-dust.json"):
            self.assertEqual(self.docs(rel).read_bytes(), self.assets(rel).read_bytes())
        genres = helpers.load_json(self.docs("genres.json"))["genres"]
        self.assertEqual({"ACTION": True}, {g["id"]: g["hidden"] for g in genres if "hidden" in g})
        self.assertEqual(["id", "name", "tagline", "style", "accent", "order", "hidden"], list(next(g for g in genres if g["id"] == "ACTION")))
        keys = list(helpers.load_json(self.docs("stories/scifi-red-dust.json")))
        self.assertEqual(keys.index("genre") + 1, keys.index("hidden"))  # this fixture story has no difficulty
        self.assertEqual(keys.index("hidden") + 1, keys.index("title"))
        self.assertTrue(self.editor.check()[0])
        # Showing them again takes the flags out of the files.
        payload = self.payload()
        for genre in payload["genresFile"]["genres"]:
            genre.pop("hidden", None)
        self.story(payload, "scifi-red-dust").pop("hidden")
        self.editor.save(payload)
        self.assertNotIn(b'"hidden"', self.docs("genres.json").read_bytes())
        self.assertNotIn(b'"hidden"', self.docs("stories/scifi-red-dust.json").read_bytes())

    def test_only_a_genres_hidden_flag_can_change_and_an_absent_genres_file_is_kept(self):
        payload = self.payload()
        payload["genresFile"]["genres"][0]["name"] = "Fantasy II"
        self.assert_api_error(400, "genres_changed", lambda: self.editor.save(payload))
        payload = self.payload()
        payload["genresFile"]["genres"].pop()
        self.assert_api_error(400, "genres_changed", lambda: self.editor.save(payload))
        payload = self.payload()
        payload["genresFile"] = {"genres": "none"}
        self.assert_api_error(400, "malformed", lambda: self.editor.save(payload))
        payload = self.payload()
        payload["genresFile"]["genres"][0]["hidden"] = "yes"
        error = self.assert_api_error(422, "invalid", lambda: self.editor.save(payload))
        self.assertTrue(any(e["path"] == "genres[0].hidden" for e in error.extra["errors"]))
        before = self.docs("genres.json").read_bytes()
        payload = self.payload()
        del payload["genresFile"]
        self.story(payload, "scifi-red-dust")["title"] = "Red Dust Relay II"
        self.assertNotIn("docs/content/genres.json", self.editor.save(payload)["written"])
        self.assertEqual(before, self.docs("genres.json").read_bytes())

    def test_a_breach_saves_after_the_prelude_in_both_copies(self):
        # A story's breach (Hold the Gate, 2026-11-27), as the Stories tab's card posts it: keys in any order, written in
        # StoryBreach's, after the prelude; its two clips join the shot list and the Clips tab after s2's options.
        payload = self.payload()
        story = self.story(payload, "fantasy-sunlit-grove")
        story["prelude"] = {"video": "a dragon circles the castle at sunset", "text": "The siege has begun."}
        story["breach"] = {
            "video": "the castle gate splinters under a battering ram at dusk",
            "outcome": "The gate splinters and the goblins pour in.",
            "offerVideo": "a battering ram rolls toward the barred castle gate at dusk",
            "offer": "The ram is coming. Hold the gate!",
            "after": "s2",
            "kind": "BREACH",
        }
        self.editor.save(payload)
        rel = "stories/fantasy-sunlit-grove.json"
        self.assertEqual(self.docs(rel).read_bytes(), self.assets(rel).read_bytes())
        saved = helpers.load_json(self.docs(rel))
        keys = list(saved)
        self.assertEqual(keys.index("prelude") + 1, keys.index("breach"))
        self.assertEqual(keys.index("breach") + 1, keys.index("props"))
        self.assertEqual(["kind", "after", "offer", "offerVideo", "outcome", "video"], list(saved["breach"]))
        self.assertIn('  "breach": {\n    "kind": "BREACH",\n    "after": "s2",\n', self.docs(rel).read_text(encoding="utf-8"))
        shot = (self.root / config.SHOTLIST).read_text(encoding="utf-8")
        self.assertIn("fantasy-sunlit-grove/breach-offer,app/src/main/assets/video/fantasy-sunlit-grove/breach-offer.mp4", shot)
        self.assertIn("fantasy-sunlit-grove/breach,", shot)
        pending = (self.root / config.PENDING).read_text(encoding="utf-8").splitlines()
        self.assertEqual(["fantasy-sunlit-grove/breach-offer", "fantasy-sunlit-grove/breach"], [p for p in pending if "/breach" in p])
        group = next(g for g in self.editor.clips()["groups"] if g["id"] == "fantasy-sunlit-grove")
        names = [c["name"] for c in group["clips"]]
        self.assertEqual(names.index("s2-c") + 1, names.index("breach-offer"))
        self.assertEqual(names.index("breach-offer") + 1, names.index("breach"))
        self.assertEqual(names.index("breach") + 1, names.index("s3"))
        # A breach after a scene the story doesn't have blocks the save.
        payload = self.payload()
        self.story(payload, "fantasy-sunlit-grove")["breach"]["after"] = "s4"
        error = self.assert_api_error(422, "invalid", lambda: self.editor.save(payload))
        self.assertTrue(any(e["path"].endswith(".breach.after") for e in error.extra["errors"]))

    def test_validation_errors_block(self):
        payload = self.payload()
        self.story(payload, "scifi-red-dust")["title"] = "x" * 41
        error = self.assert_api_error(422, "invalid", lambda: self.editor.save(payload))
        self.assertTrue(any(e["path"].endswith(".title") for e in error.extra["errors"]))

    def test_stale_and_diverged(self):
        payload = self.payload()
        genres = self.docs("genres.json")
        genres.write_bytes(genres.read_bytes() + b" ")
        self.assert_api_error(409, "stale", lambda: self.editor.save(payload))
        payload = self.payload()
        self.assert_api_error(409, "diverged", lambda: self.editor.save(payload))
        self.editor.sync(mirror=True)
        self.editor.save(self.payload())

    def test_new_story(self):
        payload = self.payload()
        new = copy.deepcopy(self.story(payload, "scifi-red-dust"))
        new.pop("draft", None)
        new["id"] = "scifi-new-moon"
        new["title"] = "New Moon"
        payload["stories"].append({"origin": None, "data": new})
        result = self.editor.save(payload)
        self.assertEqual(1, self.stills.calls)
        folder = self.root / config.VIDEO_DIR / "scifi-new-moon"
        self.assertEqual(14, len(list(folder.glob("PH_*.jpg"))))
        self.assertTrue(self.assets("stories/scifi-new-moon.json").is_file())
        pending = (self.root / config.PENDING).read_text(encoding="utf-8")
        self.assertIn("scifi-new-moon/s3-c\n", pending)
        self.assertIn("docs/video/shotlist.csv", result["written"])
        self.assertTrue(self.editor.check()[0])
        # Saving the same new id again is refused.
        payload = self.payload()
        payload["stories"].append({"origin": None, "data": copy.deepcopy(new)})
        self.assert_api_error(409, "exists", lambda: self.editor.save(payload))

    def test_ids_are_locked(self):
        payload = self.payload()
        self.story(payload, "scifi-red-dust")["id"] = "scifi-red-dusk"
        self.assert_api_error(400, "id_changed", lambda: self.editor.save(payload))

    def test_delete_story_moves_media_to_trash(self):
        final = self.root / config.VIDEO_DIR / "scifi-red-dust" / "s1.mp4"
        final.write_bytes(helpers.mp4())
        voice = self.root / config.VOICE_DIR / "scifi-red-dust"
        voice.mkdir(parents=True)
        (voice / "intro.mp3").write_bytes(helpers.mp3())
        payload = self.payload()
        payload["stories"] = [e for e in payload["stories"] if e["origin"] != "scifi-red-dust"]
        bad = copy.deepcopy(payload)
        self.assert_api_error(400, "malformed", lambda: self.editor.save(bad))
        payload["deleted"]["stories"] = ["scifi-red-dust"]
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual("app/src/main/assets/video/scifi-red-dust", plan["trash"][0]["path"])
        self.assertEqual(15, plan["trash"][0]["files"])
        result = self.editor.save(payload)
        self.assertFalse(self.docs("stories/scifi-red-dust.json").exists())
        self.assertFalse(self.assets("stories/scifi-red-dust.json").exists())
        self.assertFalse(final.parent.exists())
        self.assertFalse(voice.exists())  # its voice tracks go to the trash too (2026-10-27)
        self.assertIn("app/src/main/assets/voice/scifi-red-dust", [t["path"] for t in plan["trash"]])
        # Trash keeps paths short: .content-editor/trash/<batch>/<path under the video folder>.
        self.assertTrue(any(p.startswith(f"{config.WORK_DIR}/{config.TRASH_DIR}/") and p.endswith("/scifi-red-dust") for p in result["trashed"]))
        self.assertNotIn("scifi-red-dust", (self.root / config.SHOTLIST).read_text(encoding="utf-8"))
        self.assertTrue(self.editor.check()[0])

    def test_companion_changes_touch_no_media(self):
        # Companion clips are descoped (2026-10-19): a kind change only rewrites companions.json.
        payload = self.payload()
        rook = next(c for c in payload["companionsFile"]["companions"] if c["id"] == "rook")
        rook["ability"] = {"kind": "REVEAL", "name": rook["ability"]["name"]}
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual(([], [], False), (plan["trash"], plan["phDeletes"], plan["stills"]))
        self.assertEqual(["docs/content/companions.json", "app/src/main/assets/content/companions.json"], plan["writes"])
        self.editor.save(payload)
        self.assertFalse((self.root / config.VIDEO_DIR / "companions").exists())
        self.assertTrue(self.editor.check()[0])

    def test_descoped_companion_fields_are_dropped_on_save(self):
        payload = self.payload()
        rook = next(c for c in payload["companionsFile"]["companions"] if c["id"] == "rook")
        rook.update(visual="old look brief", note="kept")
        rook["equipment"]["visual"] = "old equipment brief"
        rook["ability"]["videoCue"] = "old rescue brief"
        rook["ability"]["failLine"] = "old fail line"  # GAMBLE's, gone with its rescue (2026-11-28)
        self.editor.save(payload)
        saved = next(c for c in helpers.load_json(self.root / config.DOCS_CONTENT / config.COMPANIONS_FILE)["companions"] if c["id"] == "rook")
        self.assertNotIn("visual", saved)
        self.assertEqual({"name"}, set(saved["equipment"]))
        self.assertEqual(["kind", "name", "rescueLine"], list(saved["ability"]))
        self.assertEqual("kept", saved["note"])  # other unknown keys stay

    def test_a_gamble_companion_is_switched_to_time(self):
        # GAMBLE went with its 50/50 rescue (2026-11-28). A companions.json from before still loads, and --check names her
        # kind and the fail line a save drops. The page's kind switch puts her rescue line aside and leaves the stray
        # failLine, which is no error, and Save writes her ability as its kind and name.
        old = helpers.load_json(self.docs(config.COMPANIONS_FILE))
        index = next(i for i, c in enumerate(old["companions"]) if c["id"] == "mara")
        old["companions"][index]["ability"] = {"kind": "GAMBLE", "name": "Lucky Vector", "rescueLine": "Her needle snaps still.", "failLine": "Her luck runs out."}
        data = (json.dumps(old, indent=2, ensure_ascii=False) + "\n").encode("utf-8")
        for path in (self.docs(config.COMPANIONS_FILE), self.assets(config.COMPANIONS_FILE)):
            path.write_bytes(data)
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertIn(f"ERROR companions[{index}].ability.kind: must be one of REVEAL, GUARD, TIME", lines)
        self.assertIn("ERROR docs/content/companions.json: not in the canonical form the editor writes (saving would reformat it)", lines)
        payload = self.payload()
        ability = payload["companionsFile"]["companions"][index]["ability"]
        ability["kind"] = "TIME"
        del ability["rescueLine"]
        self.assertEqual([], self.editor.validate_payload(payload).errors)
        self.editor.save(payload)
        saved = helpers.load_json(self.docs(config.COMPANIONS_FILE))["companions"][index]["ability"]
        self.assertEqual(["kind", "name"], list(saved))
        self.assertEqual({"kind": "TIME", "name": "Lucky Vector"}, saved)
        self.assertEqual(self.docs(config.COMPANIONS_FILE).read_bytes(), self.assets(config.COMPANIONS_FILE).read_bytes())
        self.assertTrue(self.editor.check()[0])

    def test_losing_flip_redraws_two_stills(self):
        folder = self.root / config.VIDEO_DIR / "scifi-red-dust"
        before = (folder / "PH_s1-a.jpg").stat().st_mtime_ns
        payload = self.payload()
        options = self.story(payload, "scifi-red-dust")["scenes"][0]["options"]
        options[0]["losing"], options[2]["losing"] = True, False
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual(
            ["app/src/main/assets/video/scifi-red-dust/PH_s1-a.jpg", "app/src/main/assets/video/scifi-red-dust/PH_s1-c.jpg"],
            plan["phDeletes"],
        )
        self.editor.save(payload)
        self.assertEqual(1, self.stills.calls)
        self.assertTrue((folder / "PH_s1-a.jpg").is_file())
        self.assertNotEqual(before, (folder / "PH_s1-a.jpg").stat().st_mtime_ns)

    def test_removing_a_choice_trashes_its_media_and_keeps_the_others(self):
        folder = self.root / config.VIDEO_DIR / "scifi-red-dust"
        (folder / "s2-b.mp4").write_bytes(helpers.mp4())
        (folder / "s2-b.jpg").write_bytes(helpers.jpeg())
        (folder / "PH_s2-b.jpg").unlink()
        voice = self.root / config.VOICE_DIR / "scifi-red-dust"
        voice.mkdir(parents=True)
        (voice / "s2-b.mp3").write_bytes(helpers.mp3())
        (voice / "s2-a.mp3").write_bytes(helpers.mp3())
        kept = {name: (folder / name).read_bytes() for name in ("PH_s2-a.jpg", "PH_s2-c.jpg")}
        payload = self.payload()
        scene = self.story(payload, "scifi-red-dust")["scenes"][1]
        removed = next(o for o in scene["options"] if o["id"] == "s2-b")
        scene["options"].remove(removed)
        if not any(o["losing"] for o in scene["options"]):
            scene["options"][0]["losing"] = True
        if all(o["losing"] for o in scene["options"]):
            scene["options"][0]["losing"] = False
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual(
            [
                "app/src/main/assets/video/scifi-red-dust/s2-b.jpg",
                "app/src/main/assets/video/scifi-red-dust/s2-b.mp4",
                "app/src/main/assets/voice/scifi-red-dust/s2-b.mp3",
            ],
            sorted(t["path"] for t in plan["trash"]),
        )
        result = self.editor.save(payload)
        self.assertFalse((folder / "s2-b.mp4").exists() or (folder / "s2-b.jpg").exists())
        self.assertTrue(all(any(p.endswith(f"/scifi-red-dust/{n}") for p in result["trashed"]) for n in ("s2-b.mp4", "s2-b.jpg")))
        for name, data in kept.items():
            self.assertEqual(data, (folder / name).read_bytes(), name)  # the ids don't shift, so neither does any media
        self.assertEqual(["s2-a.mp3"], sorted(p.name for p in voice.iterdir()))
        self.assertNotIn("scifi-red-dust/s2-b,", (self.root / config.SHOTLIST).read_text(encoding="utf-8"))
        self.assertTrue(self.editor.check()[0])

    def test_removing_a_placeholder_choice_deletes_its_still(self):
        folder = self.root / config.VIDEO_DIR / "scifi-red-dust"
        payload = self.payload()
        scene = self.story(payload, "scifi-red-dust")["scenes"][2]
        safe = next(o for o in scene["options"] if not o["losing"])
        scene["options"].remove(safe)
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertEqual([f"app/src/main/assets/video/scifi-red-dust/PH_{safe['id']}.jpg"], plan["phDeletes"])
        self.assertEqual([], plan["trash"])
        self.editor.save(payload)
        self.assertFalse((folder / f"PH_{safe['id']}.jpg").exists())
        self.assertTrue(self.editor.check()[0])

    def test_adding_a_choice_draws_its_still(self):
        folder = self.root / config.VIDEO_DIR / "scifi-red-dust"
        payload = self.payload()
        scene = self.story(payload, "scifi-red-dust")["scenes"][0]
        dropped = scene["options"].pop(1)
        if not any(o["losing"] for o in scene["options"]):
            scene["options"][0]["losing"] = True
        if all(o["losing"] for o in scene["options"]):
            scene["options"][0]["losing"] = False
        self.editor.save(payload)
        self.assertFalse((folder / f"PH_{dropped['id']}.jpg").exists())
        self.stills.calls = 0
        payload = self.payload()
        scene = self.story(payload, "scifi-red-dust")["scenes"][0]
        scene["options"].insert(1, dict(dropped, text="Try the other hatch", losing=False))
        plan = self.editor.save(payload, dry_run=True)["plan"]
        self.assertTrue(plan["stills"])
        self.editor.save(payload)
        self.assertEqual(1, self.stills.calls)
        self.assertTrue((folder / f"PH_{dropped['id']}.jpg").is_file())
        self.assertTrue(self.editor.check()[0])

    def test_two_losing_cards_and_a_difficulty_save_in_place(self):
        payload = self.payload()
        story = self.story(payload, "scifi-red-dust")
        story["difficulty"] = "HARD"
        for option in story["scenes"][1]["options"][:2]:
            option["losing"] = True
        story["scenes"][1]["options"][2]["losing"] = False
        self.editor.save(payload)
        saved = helpers.load_json(self.docs("stories/scifi-red-dust.json"))
        self.assertEqual(["version", "id", "genre", "difficulty"], [k for k in saved if k in ("version", "id", "genre", "difficulty")])
        self.assertEqual("HARD", saved["difficulty"])
        self.assertEqual([True, True, False], [o["losing"] for o in saved["scenes"][1]["options"]])
        self.assertEqual(self.docs("stories/scifi-red-dust.json").read_bytes(), self.assets("stories/scifi-red-dust.json").read_bytes())
        self.assertTrue(self.editor.check()[0])

    def test_new_companion_and_delete_companion(self):
        payload = self.payload()
        companion = copy.deepcopy(next(c for c in payload["companionsFile"]["companions"] if c["id"] == "mara"))
        companion.update(id="zed", name="Zed")
        companion["ability"]["name"] = "Long Shot"
        payload["companionsFile"]["companions"].append(companion)
        payload["companionOrigins"].append(None)
        result = self.editor.save(payload)
        self.assertIsNone(result["stills"])  # no clips, so no placeholder stills to draw
        self.assertFalse((self.root / config.VIDEO_DIR / "companions").exists())
        portrait = self.root / config.ART_DIR / "companions" / "zed.png"
        portrait.parent.mkdir(parents=True)
        portrait.write_bytes(helpers.png())
        payload = self.payload()
        keep = [i for i, c in enumerate(payload["companionsFile"]["companions"]) if c["id"] != "zed"]
        payload["companionsFile"]["companions"] = [payload["companionsFile"]["companions"][i] for i in keep]
        payload["companionOrigins"] = [payload["companionOrigins"][i] for i in keep]
        payload["deleted"]["companions"] = ["zed"]
        result = self.editor.save(payload)
        self.assertFalse(portrait.exists())
        self.assertTrue(any(p.endswith("art/companions/zed.png") for p in result["trashed"]))
        self.assertTrue(self.editor.check()[0])

    def test_failed_commit_rolls_back(self):
        payload = self.payload()
        self.story(payload, "scifi-red-dust")["title"] = "Changed"
        docs_before = self.docs("stories/scifi-red-dust.json").read_bytes()
        real_write = fsops.atomic_write
        calls = []

        def flaky(path, data):
            calls.append(path)
            if len(calls) == 2:
                raise OSError("disk full")
            real_write(path, data)

        with mock.patch("fsops.atomic_write", side_effect=flaky):
            error = self.assert_api_error(500, "commit_failed", lambda: self.editor.save(payload))
        self.assertTrue(error.extra["rolledBack"])
        self.assertEqual(docs_before, self.docs("stories/scifi-red-dust.json").read_bytes())
        self.assertEqual([], self.editor.load().diverged)

    def test_busy_lock(self):
        with self.editor.writing():
            self.assert_api_error(423, "busy", lambda: self.editor.save(self.payload()))


if __name__ == "__main__":
    unittest.main()
