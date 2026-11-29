import unittest

import config
import content_io
from tests import helpers


class ContentIoTest(unittest.TestCase):
    def test_fixture_files_round_trip_byte_for_byte(self):
        content = helpers.FIXTURES / "content"
        for path in sorted(content.rglob("*.json")):
            data = path.read_bytes()
            obj = content_io.loads(data, path.name)
            spec = content_io.spec_for(path.relative_to(content).as_posix())
            out = content_io.dumps(content_io.normalize(obj, spec) if spec else obj)
            self.assertEqual(data, out, path.name)

    def test_difficulty_follows_the_genre(self):
        # The story's own difficulty (2026-10-20) keeps its place; core's flexible fixture is written that way.
        out = content_io.normalize({"title": "T", "difficulty": "HARD", "genre": "FANTASY", "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "genre", "difficulty", "title"], list(out))
        path = helpers.FIXTURES / "variants" / "fantasy-flexible.json"
        data = path.read_bytes()
        self.assertEqual(data, content_io.dumps(content_io.normalize(content_io.loads(data, path.name), content_io.STORY)))

    def test_hidden_follows_the_difficulty(self):
        out = content_io.normalize({"title": "T", "hidden": True, "difficulty": "HARD", "genre": "FANTASY", "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "genre", "difficulty", "hidden", "title"], list(out))
        genre = {"hidden": True, "order": 3, "accent": "#FF9858", "style": "s", "tagline": "t", "name": "Action", "id": "ACTION"}
        out = content_io.normalize({"genres": [genre], "version": 1}, content_io.GENRES_FILE)
        self.assertEqual(["version", "genres"], list(out))
        self.assertEqual(["id", "name", "tagline", "style", "accent", "order", "hidden"], list(out["genres"][0]))

    def test_a_prelude_follows_the_setting(self):
        # A story's prelude (2026-11-25): after the setting, before the props, as in the app's Story; text, then brief.
        out = content_io.normalize({"props": [], "prelude": {"video": "v", "text": "t"}, "setting": {}, "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "setting", "prelude", "props"], list(out))
        self.assertEqual(["text", "video"], list(out["prelude"]))

    def test_a_gate_follows_the_setting_before_the_prelude(self):
        # A story's gate (2026-11-25): after the setting, before the prelude, in play order; in StoryGate's order.
        gate = {"video": "v", "outcome": "o", "offerVideo": "w", "offer": "f", "kind": "GATE"}
        out = content_io.normalize({"prelude": {"text": "t", "video": "v"}, "gate": gate, "setting": {}, "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "setting", "gate", "prelude"], list(out))
        self.assertEqual(["kind", "offer", "offerVideo", "outcome", "video"], list(out["gate"]))

    def test_a_console_follows_the_breach(self):
        # A story's console game (The Last Word, 2026-11-29), in StoryConsole's order.
        console = {"lose": "s3-a", "winVideo": "wv", "win": "w", "cutVideo": "cv", "cut": "c", "offerVideo": "ov", "offer": "o", "after": "s3", "kind": "STOPWORD"}
        out = content_io.normalize({"props": [], "console": console, "breach": {"kind": "BREACH"}, "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "breach", "console", "props"], list(out))
        self.assertEqual(["kind", "after", "offer", "offerVideo", "cut", "cutVideo", "win", "winVideo", "lose"], list(out["console"]))

    def test_a_breach_follows_the_prelude(self):
        # A story's breach (Hold the Gate, 2026-11-27): after the prelude, before the props, as the app's files write it;
        # in StoryBreach's order.
        breach = {"video": "v", "outcome": "o", "offerVideo": "w", "offer": "f", "after": "s1", "kind": "BREACH"}
        story = {"props": [], "breach": breach, "prelude": {"text": "t", "video": "v"}, "gate": {"kind": "GATE"}, "setting": {}, "id": "x"}
        out = content_io.normalize(story, content_io.STORY)
        self.assertEqual(["id", "setting", "gate", "prelude", "breach", "props"], list(out))
        self.assertEqual(["kind", "after", "offer", "offerVideo", "outcome", "video"], list(out["breach"]))
        # The whole order the app's Story keeps (Story.kt's KDoc: breach written after prelude).
        self.assertEqual(
            ["version", "draft", "id", "genre", "difficulty", "hidden", "title", "logline", "setting", "gate", "prelude", "breach", "console", "props",
             "swingDuring", "music", "openingMusic", "creature", "scenes", "epilogue"],
            content_io.STORY.keys,
        )

    def test_a_creature_arrives_after_its_model(self):
        # The moment a story's creature arrives at (2026-11-25): after its model, before the options it falls and breathes on.
        out = content_io.normalize({"creature": {"breatheOn": [], "fallOn": [], "arrives": "prelude", "model": "rukul"}, "id": "x"}, content_io.STORY)
        self.assertEqual(["model", "arrives", "fallOn", "breatheOn"], list(out["creature"]))

    def test_swing_during_follows_the_props(self):
        # When a story's swinging props move (2026-10-22): after props, before the scenes.
        out = content_io.normalize({"scenes": [], "swingDuring": ["intro"], "props": [], "id": "x"}, content_io.STORY)
        self.assertEqual(["id", "props", "swingDuring", "scenes"], list(out))

    def test_music_follows_swing_during(self):
        # A story's score (2026-10-28): after swingDuring, before the scenes, as in the app's Story.
        out = content_io.normalize(
            {"scenes": [], "openingMusic": "the_gates", "music": "stone_against_sky", "swingDuring": ["intro"], "props": [], "id": "x"}, content_io.STORY
        )
        # Its opening music (2026-11-26) follows the score.
        self.assertEqual(["id", "props", "swingDuring", "music", "openingMusic", "scenes"], list(out))

    def test_a_scenes_minigame_follows_its_hint(self):
        # A scene played as a mini-game (2026-11-23): after the hint, before the options, in SceneMinigame's order.
        scene = {"options": [], "minigame": {"lose": "s3-c", "win": "s3-a", "kind": "BALLISTA"}, "hint": "h", "id": "s3"}
        out = content_io.normalize({"scenes": [scene], "id": "x"}, content_io.STORY)["scenes"][0]
        self.assertEqual(["id", "hint", "minigame", "options"], list(out))
        self.assertEqual(["kind", "win", "lose"], list(out["minigame"]))

    def test_a_props_room_spot_follows_its_yaw(self):
        # A story prop's spot in the room (branch room-stage-props, 2026-10-26): after yawDeg, in RoomSpot's order; a
        # null spot (back to the slot's default) is left out.
        props = [
            {"room": {"yawDeg": 10, "z": 0.5, "x": -1}, "yawDeg": 0, "slot": "LEFT_FLANK", "asset": "pine_tree"},
            {"asset": "rock", "slot": "RIGHT_FLANK", "yawDeg": 0, "room": None},
        ]
        out = content_io.normalize({"props": props, "id": "x"}, content_io.STORY)["props"]
        self.assertEqual(["asset", "slot", "yawDeg", "room"], list(out[0]))
        self.assertEqual(["x", "z", "yawDeg"], list(out[0]["room"]))
        self.assertEqual({"asset": "rock", "slot": "RIGHT_FLANK", "yawDeg": 0}, out[1])

    def test_normalize_orders_keys_and_drops_null_optionals(self):
        companion = {
            "ability": {"name": "N", "kind": "REVEAL", "rescueLine": None},
            "extra": 1,
            "id": "x",
        }
        out = content_io.normalize({"companions": [companion], "version": 1}, content_io.COMPANIONS_FILE)
        self.assertEqual(["version", "companions"], list(out))
        self.assertEqual(["id", "ability", "extra"], list(out["companions"][0]))
        self.assertEqual({"kind": "REVEAL", "name": "N"}, out["companions"][0]["ability"])

    def test_normalize_drops_the_descoped_clip_briefs_and_the_fail_line(self):
        # The companion clips are descoped (2026-10-19), and GAMBLE's fail line went with its rescue (2026-11-28): they go
        # on save; other unknown keys stay.
        companion = {
            "id": "x",
            "visual": "a look",
            "equipment": {"name": "E", "visual": "a prop", "note": 2},
            "ability": {"failLine": "F", "rescueLine": "R", "kind": "GUARD", "name": "N", "videoCue": "a rescue"},
            "extra": 1,
        }
        out = content_io.normalize({"version": 1, "companions": [companion]}, content_io.COMPANIONS_FILE)["companions"][0]
        self.assertEqual(["id", "equipment", "ability", "extra"], list(out))
        self.assertEqual({"name": "E", "note": 2}, out["equipment"])
        self.assertEqual(["kind", "name", "rescueLine"], list(out["ability"]))
        self.assertEqual({"kind": "GUARD", "name": "N", "rescueLine": "R"}, out["ability"])

    def test_spec_for_names(self):
        self.assertIs(content_io.LOBBY_FILE, content_io.spec_for("lobby.json"))
        self.assertIs(content_io.COMPANIONS_FILE, content_io.spec_for("docs/content/companions.json"))
        self.assertIs(content_io.STORY, content_io.spec_for("stories/scifi-red-dust.json"))
        self.assertIs(content_io.GENRES_FILE, content_io.spec_for("genres.json"))

    def test_lobby_loads_and_a_missing_one_is_an_error(self):
        root = helpers.make_root(with_stills=False)
        try:
            repo = content_io.Repo(root)
            snap = repo.load()
            self.assertEqual(["LEFT_FLANK", "RIGHT_FLANK"], [p["slot"] for p in snap.lobby_file["props"]])
            self.assertIn(f"{config.ASSETS_CONTENT}/lobby.json", snap.files)  # both copies are content files
            self.assertEqual([], snap.diverged)
            (root / config.DOCS_CONTENT / config.LOBBY_FILE).unlink()
            snap = repo.load()
            self.assertTrue(any("lobby.json is missing" in e for e in snap.errors))
            self.assertEqual(["lobby.json"], snap.diverged)  # the assets copy is still there
        finally:
            helpers.remove_root(root)

    def test_loads_rejects_bom_and_nan(self):
        with self.assertRaisesRegex(content_io.LoadError, "BOM"):
            content_io.loads(b"\xef\xbb\xbf{}", "x")
        with self.assertRaisesRegex(content_io.LoadError, "invalid JSON"):
            content_io.loads(b'{"a": NaN}', "x")

    def test_load_reports_divergence_and_bad_file_names(self):
        root = helpers.make_root(with_stills=False)
        try:
            repo = content_io.Repo(root)
            snap = repo.load()
            self.assertEqual([], snap.errors)
            self.assertEqual([], snap.diverged)
            self.assertEqual(6, len(snap.stories))
            asset = root / config.ASSETS_CONTENT / "stories" / "scifi-red-dust.json"
            asset.write_bytes(asset.read_bytes().replace(b"Red Dust Relay", b"Red Dust Relay!"))
            self.assertEqual(["stories/scifi-red-dust.json"], repo.load().diverged)
            docs = root / config.DOCS_CONTENT / "stories"
            (docs / "scifi-red-dust.json").rename(docs / "renamed.json")
            self.assertTrue(any("must equal the file name" in e for e in repo.load().errors))
        finally:
            helpers.remove_root(root)

    def test_fingerprint_changes_with_content(self):
        root = helpers.make_root(with_stills=False)
        try:
            repo = content_io.Repo(root)
            before = repo.load().fingerprint
            path = root / config.DOCS_CONTENT / "genres.json"
            path.write_bytes(path.read_bytes() + b" ")
            self.assertNotEqual(before, repo.load().fingerprint)
        finally:
            helpers.remove_root(root)


if __name__ == "__main__":
    unittest.main()
