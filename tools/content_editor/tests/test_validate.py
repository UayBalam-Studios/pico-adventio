import copy
import unittest

import content_io
import kotlin_facts
import validate
from tests import helpers


class ValidateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.facts = kotlin_facts.load(helpers.REPO)
        content = helpers.FIXTURES / "content"
        cls.genres = helpers.load_json(content / "genres.json")["genres"]
        cls.companions_file = helpers.load_json(content / "companions.json")
        cls.stories = [helpers.load_json(p) for p in sorted((content / "stories").glob("*.json"))]
        cls.catalog_ids = [p["id"] for p in helpers.load_json(helpers.FIXTURES / "props" / "catalog.json")["props"]]
        cls.grove = next(i for i, s in enumerate(cls.stories) if s["id"] == "fantasy-sunlit-grove")

    def run_on(self, companions_file=None, stories=None, genres=None):
        return validate.validate(
            companions_file if companions_file is not None else self.companions_file,
            stories if stories is not None else self.stories,
            genres if genres is not None else self.genres,
            self.catalog_ids,
            self.facts,
        )

    def broken_story(self, edit):
        stories = copy.deepcopy(self.stories)
        edit(stories[self.grove])
        return self.run_on(stories=stories)

    def broken_companion(self, cid, edit):
        companions_file = copy.deepcopy(self.companions_file)
        edit(next(c for c in companions_file["companions"] if c["id"] == cid))
        return self.run_on(companions_file=companions_file)

    def assert_error(self, report, path_end, fragment):
        hits = [e for e in report.errors if e["path"].endswith(path_end) and fragment in e["message"]]
        self.assertTrue(hits, f"no error at …{path_end} containing {fragment!r}: {report.errors}")

    def test_fixtures_pass(self):
        report = self.run_on()
        self.assertEqual([], report.errors)
        self.assertEqual([], report.warnings)
        self.assertIn(f"stories[{self.grove}].scenes[0].video", report.briefs)

    def test_title_41_characters(self):
        self.assert_error(self.broken_story(lambda s: s.update(title="x" * 41)), ".title", "41 characters, at most 40")

    def test_an_introduction_has_no_length_limit(self):
        # The human's decision (2026-11-09): the introduction's 640-character limit is gone.
        report = self.broken_story(lambda s: s["setting"].update(intro="x" * 2000))
        self.assertFalse([e for e in report.errors if e["path"].endswith(".setting.intro")], report.errors)

    def test_code_points_not_utf16_units(self):
        report = self.broken_story(lambda s: s.update(title="🐉" * 40))
        self.assertFalse([e for e in report.errors if e["path"].endswith(".title")])

    # Flexible options and the story's difficulty (2026-10-20). The Sunlit Grove's s1: a safe, b losing, c safe.
    def test_two_losing_cards_of_three_pass(self):
        self.assertEqual([], self.broken_story(lambda s: s["scenes"][0]["options"][2].update(losing=True)).errors)

    def test_every_scene_needs_a_safe_and_a_losing_card(self):
        def every(losing):
            def edit(s):
                for option in s["scenes"][0]["options"]:
                    option["losing"] = losing
            return edit

        self.assert_error(self.broken_story(every(True)), "scenes[0].options", "a safe card and a losing card (3 of 3 lose)")
        self.assert_error(self.broken_story(every(False)), "scenes[0].options", "(0 of 3 lose)")

    def test_two_choices_pass_and_keep_their_ids(self):
        # Without s1-a, the other two stay s1-b and s1-c (each keeps its clip).
        self.assertEqual([], self.broken_story(lambda s: s["scenes"][0]["options"].pop(0)).errors)

    def test_choice_count(self):
        one = self.broken_story(lambda s: s["scenes"][0].update(options=s["scenes"][0]["options"][1:2]))
        self.assert_error(one, "scenes[0].options", "a scene has 2 to 3 choices, not 1")

        def four(s):
            s["scenes"][0]["options"].append(dict(s["scenes"][0]["options"][0], id="s1-d"))

        self.assert_error(self.broken_story(four), "scenes[0].options", "not 4")
        self.assert_error(self.broken_story(four), "scenes[0].options", "s1-a, s1-b, s1-c")

    def test_option_ids_must_be_exact(self):
        def edit(s):
            s["scenes"][0]["options"][0]["id"] = "s1-x"
        self.assert_error(self.broken_story(edit), "scenes[0].options", "s1-a, s1-b, s1-c")

    def test_option_ids_in_letter_order_and_unique(self):
        self.assert_error(self.broken_story(lambda s: s["scenes"][0]["options"].reverse()), "scenes[0].options", "in that order")
        self.assert_error(self.broken_story(lambda s: s["scenes"][0]["options"][1].update(id="s1-a")), "scenes[0].options", "in that order")

    def test_difficulty(self):
        self.assertEqual([], self.broken_story(lambda s: s.update(difficulty="HARD")).errors)
        self.assertEqual([], self.broken_story(lambda s: s.pop("difficulty", None)).errors)
        self.assert_error(self.broken_story(lambda s: s.update(difficulty="hard")), ".difficulty", "must be one of EASY, NORMAL, HARD")

    def test_hidden(self):
        """`hidden` (2026-11-27): true or false on a story or a genre; the lobby's warnings count only what it shows."""
        self.assertEqual([], self.broken_story(lambda s: s.update(hidden=True)).errors)
        self.assert_error(self.broken_story(lambda s: s.update(hidden="yes")), ".hidden", "must be true or false")
        genres = copy.deepcopy(self.genres)
        genres[0]["hidden"] = 1
        self.assert_error(self.run_on(genres=genres), "genres[0].hidden", "must be true or false")
        # A shown genre whose stories are all hidden shows as Coming soon; a hidden genre warns of nothing.
        stories = copy.deepcopy(self.stories)
        for story in stories:
            if story["genre"] == "ACTION":
                story["hidden"] = True
        report = self.run_on(stories=stories)
        self.assertEqual([], report.errors)
        self.assertTrue(any("ACTION's stories are all hidden" in w["message"] for w in report.warnings), report.warnings)
        genres = copy.deepcopy(self.genres)
        next(g for g in genres if g["id"] == "ACTION")["hidden"] = True
        self.assertEqual([], self.run_on(stories=stories, genres=genres).warnings)
        self.assertEqual([], self.run_on(genres=genres).warnings)
        # With every story hidden the lobby has nothing to play.
        for story in stories:
            story["hidden"] = True
        report = self.run_on(stories=stories, genres=genres)
        self.assertEqual([], report.errors)
        self.assertTrue(any("every story is hidden" in w["message"] for w in report.warnings), report.warnings)

    def test_the_apps_flexible_fixture_passes(self):
        # core's frozen variant (a two-choice scene, two losing cards, Hard) passes the editor too.
        flexible = helpers.load_json(helpers.FIXTURES / "variants" / "fantasy-flexible.json")
        self.assertEqual([], self.run_on(stories=self.stories + [flexible]).errors)

    def test_props(self):
        self.assert_error(self.broken_story(lambda s: s["props"][0].update(asset="castle")), "props[0].asset", "unknown prop asset")
        self.assert_error(self.broken_story(lambda s: s["props"][0].update(slot="TOP")), "props[0].slot", "unknown slot")
        self.assert_error(self.broken_story(lambda s: s["props"][1].update(slot="LEFT_FLANK")), ".props", "two props use the slot LEFT_FLANK")
        self.assert_error(self.broken_story(lambda s: s["props"][0].update(yawDeg=True)), "props[0].yawDeg", "number")
        # A seventh prop in a slot can only share one: the slots are places around the window.
        self.assert_error(self.broken_story(lambda s: s["props"].append(dict(s["props"][0]))), ".props", "two props use the slot")

    def test_room_only_props(self):
        # A story's prop without a slot stands only in the room (2026-10-28): it needs a spot, up to 16 props in all.
        def room_prop(k):
            return {"asset": "pine_tree", "room": {"x": -3 + k * 0.5, "z": -2}}

        def fill(s):
            s["props"] += [room_prop(k) for k in range(self.facts.max_story_props - len(s["props"]))]

        self.assertEqual(6, len(self.stories[0]["props"]))
        self.assertEqual([], self.broken_story(fill).errors)
        self.assert_error(self.broken_story(lambda s: (fill(s), s["props"].append(room_prop(0)))), ".props", "17 props, at most 16")
        self.assert_error(self.broken_story(lambda s: s["props"].append({"asset": "pine_tree"})), "props[6].room", "a prop without a slot stands only in the room, so it needs a room spot")
        self.assert_error(self.broken_story(lambda s: s["props"].append({"asset": "pine_tree", "slot": None, "room": {"x": 0, "z": 2}})), "props[6].room.z", "must stay ahead of you")
        self.assert_error(self.broken_story(lambda s: s["props"].append({"asset": "pine_tree", "slot": "TOP", "room": {"x": 0, "z": -2}})), "props[6].slot", "unknown slot")

    def test_room_spots(self):
        # A story prop's spot in the room (branch room-stage-props, 2026-10-26; the app's ContentValidator.roomSpot).
        def spot(room):
            return self.broken_story(lambda s: s["props"][0].update(room=room))

        self.assertEqual([], spot({"x": -4, "z": 1.45, "yawDeg": -90}).errors)
        self.assertEqual([], spot({"x": 4, "z": -4}).errors)  # the yaw defaults to 0
        self.assert_error(spot({"x": 4.01, "z": 0}), "props[0].room.x", "at most 4 m to either side")
        self.assert_error(spot({"x": 0, "z": -4.01}), "props[0].room.z", "at most 4 m behind the screen")
        self.assert_error(spot({"x": 0, "z": 1.46}), "props[0].room.z", "must stay ahead of you: at most 1.45 m")
        self.assert_error(spot({"z": 0}), "props[0].room.x", "must be a number")
        self.assert_error(spot({"x": 0, "z": "near"}), "props[0].room.z", "must be a number")
        self.assert_error(spot({"x": 0, "z": 0, "yawDeg": True}), "props[0].room.yawDeg", "must be a number")
        self.assert_error(spot([0, 0]), "props[0].room", "must be an object")

    def test_swing_during(self):
        # When a story's swinging props move (2026-10-22): the app's moments, each once.
        self.assertEqual([], self.broken_story(lambda s: s.update(swingDuring=["intro", "s1", "s2", "s3", "epilogue"])).errors)
        self.assertEqual([], self.broken_story(lambda s: s.update(swingDuring=[])).errors)
        self.assert_error(self.broken_story(lambda s: s.update(swingDuring=["s4"])), ".swingDuring", "unknown moment 's4'")
        self.assert_error(self.broken_story(lambda s: s.update(swingDuring=["intro", "intro"])), ".swingDuring", "intro is listed twice")
        self.assert_error(self.broken_story(lambda s: s.update(swingDuring="intro")), ".swingDuring", "must be a list")

    def test_prelude(self):
        # A story's prelude (2026-11-25): optional; its text has no limit and its brief the app's PRELUDE_VIDEO.
        prelude = {"text": "x" * 2000, "video": "a dragon circles the castle at sunset"}
        self.assertEqual([], self.broken_story(lambda s: s.update(prelude=dict(prelude), swingDuring=["intro", "prelude"])).errors)
        self.assert_error(self.broken_story(lambda s: s.update(prelude=dict(prelude, text=" "))), ".prelude.text", "can't be empty")
        self.assert_error(self.broken_story(lambda s: s.update(prelude=dict(prelude, video="v" * 171))), ".prelude.video", "171 characters, at most 170")
        self.assert_error(self.broken_story(lambda s: s.update(prelude="soon")), ".prelude", "must be an object")
        self.assert_error(self.broken_story(lambda s: s.update(swingDuring=["prelude"])), ".swingDuring", "prelude needs the story's prelude")

    def test_gate(self):
        # A story's gate (2026-11-25): optional; the GATE game, its offer and that clip's brief, its loss's outcome and
        # that clip's brief.
        gate = {
            "kind": "GATE",
            "offer": "Bar the gate before they arrive!",
            "offerVideo": "running to the open castle gate at dusk",
            "outcome": "The goblins pour in.",
            "video": "the castle gate bursts open at dusk",
        }
        self.assertEqual([], self.broken_story(lambda s: s.update(gate=dict(gate))).errors)
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, kind="BALLISTA"))), ".gate.kind", "a story's opening game is the GATE")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, offer=" "))), ".gate.offer", "can't be empty")
        self.assert_error(self.broken_story(lambda s: s.update(gate={k: v for k, v in gate.items() if k != "outcome"})), ".gate.outcome", "")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, offer="o" * 301))), ".gate.offer", "301 characters, at most 300")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, outcome="o" * 261))), ".gate.outcome", "261 characters, at most 260")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, video="v" * 171))), ".gate.video", "171 characters, at most 170")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, offerVideo=""))), ".gate.offerVideo", "can't be empty")
        self.assert_error(self.broken_story(lambda s: s.update(gate={k: v for k, v in gate.items() if k != "offerVideo"})), ".gate.offerVideo", "is missing")
        self.assert_error(self.broken_story(lambda s: s.update(gate=dict(gate, offerVideo="v" * 171))), ".gate.offerVideo", "171 characters, at most 170")
        self.assert_error(self.broken_story(lambda s: s.update(gate="soon")), ".gate", "must be an object")

    def test_breach(self):
        # A story's breach (Hold the Gate, 2026-11-27): optional; the BREACH game after one of the story's scenes, its
        # offer and that clip's brief, its loss's outcome and that clip's brief, with the gate's limits.
        breach = {
            "kind": "BREACH",
            "after": "s1",
            "offer": "The ram is coming. Hold the gate!",
            "offerVideo": "a battering ram rolls toward the barred castle gate at dusk",
            "outcome": "The gate splinters and the goblins pour in.",
            "video": "the castle gate splinters under a battering ram at dusk",
        }

        def run(**fields):
            return self.broken_story(lambda s: s.update(breach=dict(breach, **fields)))

        for after in ("s1", "s2", "s3"):
            self.assertEqual([], run(after=after).errors, after)
        gate = {"kind": "GATE", "offer": "Bar it!", "offerVideo": "running to the open gate", "outcome": "They pour in.", "video": "the gate bursts open"}
        self.assertEqual([], self.broken_story(lambda s: s.update(gate=gate, breach=dict(breach))).errors)
        self.assert_error(run(kind="GATE"), ".breach.kind", "a story's game between two scenes is the BREACH")
        self.assert_error(self.broken_story(lambda s: s.update(breach={k: v for k, v in breach.items() if k != "kind"})), ".breach.kind", "is the BREACH")
        self.assert_error(run(after="s4"), ".breach.after", "must be one of the story's scenes: s1, s2, s3")
        self.assert_error(run(after="intro"), ".breach.after", "must be one of")
        self.assert_error(self.broken_story(lambda s: s.update(breach={k: v for k, v in breach.items() if k != "after"})), ".breach.after", "must be one of")
        self.assert_error(run(offer=" "), ".breach.offer", "can't be empty")
        self.assert_error(run(offer="o" * 301), ".breach.offer", "301 characters, at most 300")
        self.assert_error(run(offerVideo=""), ".breach.offerVideo", "can't be empty")
        self.assert_error(self.broken_story(lambda s: s.update(breach={k: v for k, v in breach.items() if k != "offerVideo"})), ".breach.offerVideo", "is missing")
        self.assert_error(run(offerVideo="v" * 171), ".breach.offerVideo", "171 characters, at most 170")
        self.assert_error(run(outcome=""), ".breach.outcome", "can't be empty")
        self.assert_error(run(outcome="o" * 261), ".breach.outcome", "261 characters, at most 260")
        self.assert_error(self.broken_story(lambda s: s.update(breach={k: v for k, v in breach.items() if k != "video"})), ".breach.video", "is missing")
        self.assert_error(run(video="v" * 171), ".breach.video", "171 characters, at most 170")
        self.assert_error(self.broken_story(lambda s: s.update(breach="soon")), ".breach", "must be an object")
        # Its two clips' briefs are shot briefs: previewed, and checked against the deny-list.
        report = run()
        self.assertIn("A battering ram rolls toward the barred castle gate at dusk.", report.briefs[f"stories[{self.grove}].breach.offerVideo"])
        self.assertIn("The castle gate splinters under a battering ram at dusk.", report.briefs[f"stories[{self.grove}].breach.video"])
        self.assert_error(run(video="the goblins attack the gate"), ".breach.video", "shot briefs can't use attack")

    def test_console(self):
        # A story's console game (The Last Word, 2026-11-29): optional; the STOPWORD game after one of the story's scenes, its
        # offer, cut and win with their briefs, and a losing option of that scene for its loss.
        console = {
            "kind": "STOPWORD",
            "after": "s3",
            "offer": "The word is in there.",
            "offerVideo": "a glowing eye opens on a console screen",
            "cut": "It is stunned. Break the glass.",
            "cutVideo": "the camera turns to a red lever under glass",
            "win": "The lever slams down.",
            "winVideo": "a red lever slams down and the lights go dark",
            "lose": "s3-a",
        }

        def run(**fields):
            return self.broken_story(lambda s: s.update(console=dict(console, **fields)))

        def without(key):
            return self.broken_story(lambda s: s.update(console={k: v for k, v in console.items() if k != key}))

        self.assertEqual([], run().errors)
        self.assert_error(run(kind="BREACH"), ".console.kind", "a story's console game is the STOPWORD")
        self.assert_error(run(after="s9"), ".console.after", "must be one of the story's scenes: s1, s2, s3")
        self.assert_error(without("after"), ".console.after", "must be one of")
        self.assert_error(run(lose="s3-b"), ".console.lose", "s3-b is a safe option, expected a losing one")
        self.assert_error(run(lose="s1-b"), ".console.lose", "must be one of s3's options")
        for key in ("offer", "offerVideo", "cut", "cutVideo", "win", "winVideo"):
            self.assert_error(run(**{key: " "}), f".console.{key}", "can't be empty")
            self.assert_error(without(key), f".console.{key}", "is missing")
        self.assert_error(run(offer="o" * 361), ".console.offer", "361 characters, at most 360")
        self.assert_error(run(cut="c" * 401), ".console.cut", "401 characters, at most 400")
        self.assert_error(run(win="w" * 301), ".console.win", "301 characters, at most 300")
        self.assert_error(self.broken_story(lambda s: s.update(console="soon")), ".console", "must be an object")
        breach = {"kind": "BREACH", "after": "s3", "offer": "o", "offerVideo": "a gate", "outcome": "x", "video": "a gate opens"}
        self.assert_error(self.broken_story(lambda s: s.update(console=dict(console), breach=breach)), ".console.after", "already leads to the story's breach")
        # Its three clips' briefs are shot briefs: previewed, and checked against the deny-list.
        self.assertIn("The camera turns to a red lever under glass.", run().briefs[f"stories[{self.grove}].console.cutVideo"])
        self.assert_error(run(winVideo="the cables attack"), ".console.winVideo", "shot briefs can't use attack")

    def test_music(self):
        # A story's score (2026-10-28): the app's MUSIC_NAME, and with the scores on disk given, one of them.
        self.assertEqual([], self.broken_story(lambda s: s.update(music="stone_against_sky")).errors)
        self.assert_error(self.broken_story(lambda s: s.update(music="Stone_Against_Sky")), ".music", "a score's name")
        self.assert_error(self.broken_story(lambda s: s.update(music="stone_against_sky.mp3")), ".music", "a score's name")
        self.assert_error(self.broken_story(lambda s: s.update(music=3)), ".music", "a score's name")
        stories = copy.deepcopy(self.stories)
        stories[self.grove]["music"] = "stone_against_sky"
        run = lambda ids: validate.validate(self.companions_file, stories, self.genres, self.catalog_ids, self.facts, music_ids=ids)  # noqa: E731
        self.assertEqual([], run(["stone_against_sky", "other"]).errors)
        self.assert_error(run([]), f"stories[{self.grove}].music", "there's no stone_against_sky.mp3")
        # The opening music (2026-11-26): the same rules, on its own field.
        self.assert_error(self.broken_story(lambda s: s.update(openingMusic="The_Gates")), ".openingMusic", "a score's name")
        stories[self.grove]["openingMusic"] = "the_gates"
        self.assertEqual([], run(["stone_against_sky", "the_gates"]).errors)
        self.assert_error(run(["stone_against_sky"]), f"stories[{self.grove}].openingMusic", "there's no the_gates.mp3")

    def test_creature(self):
        # A story's creature (2026-10-29): it falls on safe options and breathes fire on losing ones, each listed once.
        options = [o for scene in self.stories[self.grove]["scenes"] for o in scene["options"]]
        safe = [o["id"] for o in options if not o.get("losing")]
        losing = [o["id"] for o in options if o.get("losing")]

        def creature(**fields):
            return self.broken_story(lambda s: s.update(creature=dict({"model": "rukul"}, **fields)))

        self.assertEqual([], creature(fallOn=safe[:1], breatheOn=losing).errors)
        self.assertEqual([], creature().errors)
        self.assert_error(creature(fallOn=losing[:1]), ".creature.fallOn", f"{losing[0]} is a losing option")
        self.assert_error(creature(breatheOn=safe[:1]), ".creature.breatheOn", f"{safe[0]} is a safe option")
        self.assert_error(creature(fallOn=["s9-z"]), ".creature.fallOn", "unknown option 's9-z'")
        self.assert_error(creature(breatheOn=losing[:1] * 2), ".creature.breatheOn", "is listed twice")
        self.assert_error(creature(model="Rukul Dragon"), ".creature.model", "lower-case name")
        self.assert_error(creature(breatheOn=losing[0]), ".creature.breatheOn", "must be a list")
        self.assert_error(self.broken_story(lambda s: s.update(creature="rukul")), ".creature", "must be an object")
        # The moment it arrives at (2026-11-25): the intro, the prelude in a story with one, or a scene.
        self.assertEqual([], creature(arrives="intro").errors)
        self.assertEqual([], creature(arrives="s2").errors)
        self.assert_error(creature(arrives="prelude"), ".creature.arrives", "must be one of intro, s1, s2, s3")
        prelude = {"text": "The siege has begun.", "video": "a dragon circles the castle at sunset"}
        self.assertEqual([], self.broken_story(lambda s: s.update(prelude=prelude, creature={"model": "rukul", "arrives": "prelude"})).errors)
        self.assert_error(creature(arrives="epilogue"), ".creature.arrives", "must be one of")

    def test_minigames(self):
        # A scene played as a mini-game (2026-11-23). The Sunlit Grove's s3: s3-a loses, s3-b and s3-c are safe.
        rukul = {"model": "rukul", "fallOn": ["s3-b"], "breatheOn": ["s3-a"]}

        def game(minigame, creature=rukul, scene=2):
            def edit(s):
                if creature is not None:
                    s["creature"] = creature
                s["scenes"][scene]["minigame"] = minigame
            return self.broken_story(edit)

        ballista = {"kind": "BALLISTA", "win": "s3-b", "lose": "s3-a"}
        self.assertEqual([], game(ballista).errors)
        self.assert_error(game(dict(ballista, kind="TETRIS")), ".scenes[2].minigame.kind", "must be one of BALLISTA")
        # The gate is a story's opening game (2026-11-25), never a scene's.
        self.assert_error(game(dict(ballista, kind="GATE")), ".scenes[2].minigame.kind", "never a scene's")
        # The breach is a story's game between two scenes (Hold the Gate, 2026-11-27), never a scene's either.
        self.assert_error(game(dict(ballista, kind="BREACH")), ".scenes[2].minigame.kind", "the BREACH is a story's game between two scenes (its breach), never a scene's")
        self.assert_error(game(dict(ballista, kind="TETRIS")), ".scenes[2].minigame.kind", "must be one of BALLISTA, GATE, BREACH")
        self.assert_error(game(dict(ballista, win="s3-a", lose="s3-b")), ".minigame.win", "s3-a is a losing option")
        self.assert_error(game(dict(ballista, win="s3-a", lose="s3-b")), ".minigame.lose", "s3-b is a safe option")
        self.assert_error(game(dict(ballista, win="s1-a")), ".minigame.win", "must be one of this scene's options")
        self.assert_error(game(ballista, creature=None), ".scenes[2].minigame", "the story has none")
        self.assert_error(game(ballista, creature=dict(rukul, fallOn=["s3-c"])), ".minigame.win", "creature's fallOn")
        self.assert_error(game(ballista, creature=dict(rukul, breatheOn=[])), ".minigame.lose", "creature's breatheOn")
        self.assert_error(game("ballista"), ".scenes[2].minigame", "must be an object")

        def two(s):
            s["creature"] = {"model": "rukul", "fallOn": ["s3-b", "s1-a"], "breatheOn": ["s3-a", "s1-b"]}
            s["scenes"][2]["minigame"] = ballista
            s["scenes"][0]["minigame"] = {"kind": "BALLISTA", "win": "s1-a", "lose": "s1-b"}

        self.assert_error(self.broken_story(two), ".scenes", "2 mini-game scenes (s1, s3); a story has at most 1")

    def test_lobby_props(self):
        lobby = helpers.load_json(helpers.FIXTURES / "content" / "lobby.json")

        def run(edit):
            broken = copy.deepcopy(lobby)
            edit(broken)
            return validate.validate(self.companions_file, self.stories, self.genres, self.catalog_ids, self.facts, lobby_file=broken)

        self.assertEqual([], [e for e in run(lambda f: None).errors if e["path"].startswith("lobby")])
        self.assertEqual([], [e for e in run(lambda f: f.update(props=[])).errors if e["path"].startswith("lobby")])
        self.assert_error(run(lambda f: f["props"][0].update(asset="castle")), "lobby.props[0].asset", "unknown prop asset")
        self.assert_error(run(lambda f: f["props"][1].update(slot="LEFT_FLANK")), "lobby.props", "two props use the slot LEFT_FLANK")
        self.assert_error(run(lambda f: f["props"][0].update(slot="TOP")), "lobby.props[0].slot", "unknown slot")
        self.assert_error(run(lambda f: f["props"][0].update(room={"x": 1, "z": 0})), "lobby.props[0].room", "only a story's props stand in the room")
        self.assert_error(run(lambda f: f.update(props=[dict(lobby["props"][0], slot=s) for s in self.facts.slots] + [lobby["props"][0]])), "lobby.props", "7 props, at most 6")
        # The lobby stands around the window only: every prop has a slot (2026-10-28).
        self.assert_error(run(lambda f: f["props"][0].pop("slot")), "lobby.props[0].slot", "a lobby prop needs a slot")
        self.assert_error(validate.validate(self.companions_file, self.stories, self.genres, self.catalog_ids, self.facts, lobby_file=[]), "lobby", "must be an object")

    def test_text_rules(self):
        self.assert_error(self.broken_story(lambda s: s.update(logline="  ")), ".logline", "empty")
        self.assert_error(self.broken_story(lambda s: s.update(logline="two\nlines")), ".logline", "line break")
        self.assert_error(self.broken_story(lambda s: s.update(genre="HORROR")), ".genre", "must be one of")
        self.assert_error(self.broken_story(lambda s: s["setting"].pop("audio")), "setting.audio", "missing")

    def test_story_ids(self):
        self.assert_error(self.broken_story(lambda s: s.update(id="Bad_Id")), ".id", "lowercase")
        self.assert_error(self.broken_story(lambda s: s.update(id="companions")), ".id", "reserved")
        stories = copy.deepcopy(self.stories)
        stories.append(copy.deepcopy(stories[self.grove]))
        self.assert_error(self.run_on(stories=stories), f"stories[{len(stories) - 1}].id", "another story")

    def test_story_id_prefix_is_a_warning(self):
        report = self.broken_story(lambda s: s.update(id="grove-of-light"))
        self.assertEqual([], [e for e in report.errors if e["path"].endswith(".id")])
        self.assertTrue(any("fantasy-" in w["message"] for w in report.warnings))

    def test_deny_list_in_a_brief_field(self):
        self.assert_error(self.broken_story(lambda s: s["setting"].update(anchor="a dead forest")), "setting.anchor", "dead")

    def test_ability_rules(self):
        # Only the kind that rescues has a rescue line (GUARD since 2026-11-28); REVEAL (Aldric) and TIME (Mara) have none.
        self.assert_error(self.broken_companion("aldric", lambda c: c["ability"].update(rescueLine="")), "ability.rescueLine", "REVEAL has no rescueLine; leave it out")
        self.assert_error(self.broken_companion("mara", lambda c: c["ability"].update(rescueLine="Her needle snaps still.")), "ability.rescueLine", "TIME has no rescueLine; leave it out")
        self.assert_error(self.broken_companion("rook", lambda c: c["ability"].pop("rescueLine")), "ability.rescueLine", "missing")
        self.assert_error(self.broken_companion("rook", lambda c: c["ability"].update(rescueLine=" ")), "ability.rescueLine", "empty")
        self.assert_error(self.broken_companion("rook", lambda c: c["ability"].update(rescueLine="x" * 141)), "ability.rescueLine", "141 characters, at most 140")
        # GAMBLE's fail line went with its rescue: a stray one is no error on any kind (the app ignores it; Save drops it).
        for cid in ("aldric", "rook", "mara"):
            with self.subTest(cid):
                self.assertEqual([], self.broken_companion(cid, lambda c: c["ability"].update(failLine="Her luck runs out.")).errors)
        for kind in ("GAMBLE", "WHISPER"):
            with self.subTest(kind):
                self.assert_error(self.broken_companion("rook", lambda c: c["ability"].update(kind=kind)), "ability.kind", "must be one of REVEAL, GUARD, TIME")
        # Mara as she was (GAMBLE, with both lines) has one problem: her kind. Her lines aren't judged until it's known.
        report = self.broken_companion("mara", lambda c: c["ability"].update(kind="GAMBLE", rescueLine="Her needle snaps still.", failLine="Her luck runs out."))
        mara = next(i for i, c in enumerate(self.companions_file["companions"]) if c["id"] == "mara")
        self.assertEqual([f"companions[{mara}].ability.kind"], [e["path"] for e in report.errors])

    def test_companion_uniqueness_and_minimum(self):
        self.assert_error(self.broken_companion("rook", lambda c: c.update(name="Sir Aldric")), ".name", "same name")
        self.assert_error(self.run_on(companions_file={"version": 1, "companions": []}), "companions", "at least one")

    def test_soft_limits_are_warnings(self):
        companions_file = copy.deepcopy(self.companions_file)
        for i in range(2):
            extra = copy.deepcopy(companions_file["companions"][0])
            extra.update(id=f"extra-{i}", name=f"Extra {i}")
            extra["ability"]["name"] = f"Power {i}"
            companions_file["companions"].append(extra)
        report = self.run_on(companions_file=companions_file)
        self.assertEqual([], report.errors)
        self.assertTrue(any("5 companions" in w["message"] for w in report.warnings))
        stories = [s for s in self.stories if s["genre"] != "ACTION"]
        report = self.run_on(stories=stories)
        self.assertTrue(any("ACTION has no stories" in w["message"] for w in report.warnings))

    def test_malformed_input_does_not_crash(self):
        report = self.run_on(companions_file={"companions": [None, 3, {"ability": "x"}]}, stories=[None, {"scenes": "x", "props": 4}])
        self.assertTrue(report.errors)

    def test_normalized_story_still_passes(self):
        story = content_io.normalize(copy.deepcopy(self.stories[self.grove]), content_io.STORY)
        stories = copy.deepcopy(self.stories)
        stories[self.grove] = story
        self.assertEqual([], self.run_on(stories=stories).errors)


if __name__ == "__main__":
    unittest.main()
