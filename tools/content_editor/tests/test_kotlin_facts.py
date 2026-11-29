import unittest

import config
import kotlin_facts
from tests import helpers


class KotlinFactsTest(unittest.TestCase):
    def test_reads_the_real_sources(self):
        facts = kotlin_facts.load(helpers.REPO)
        self.assertEqual(40, facts.story_limits["title"])
        self.assertEqual(300, facts.story_limits["scene.situation"])
        self.assertNotIn("setting.intro", facts.story_limits)  # no limit since 2026-11-09
        self.assertEqual(24, facts.companion_limits["name"])
        # 2 or 3 options a scene, with stable ids (2026-10-20); up to 16 props a story, 6 around the window (2026-10-28).
        self.assertEqual((3, 2, 3), (facts.scenes_per_story, facts.min_options, facts.max_options))
        self.assertEqual((16, 6), (facts.max_story_props, facts.max_window_props))
        self.assertEqual(["s1", "s2", "s3"], facts.scene_ids)
        self.assertEqual(["a", "b", "c"], facts.option_letters)
        self.assertEqual(["s2-a", "s2-b", "s2-c"], facts.option_ids("s2"))
        self.assertEqual((["EASY", "NORMAL", "HARD"], "NORMAL"), (facts.difficulties, facts.default_difficulty))
        # The mini-games: a scene's, one scene a story (2026-11-23), a story's gate (2026-11-25), whose loss clip is `gate`,
        # and its breach between two scenes (Hold the Gate, 2026-11-27), whose loss clip is `breach`.
        self.assertEqual((["BALLISTA", "GATE", "BREACH", "STOPWORD"], 1), (facts.minigame_kinds, facts.max_minigames))
        self.assertEqual((["BALLISTA", "GATE", "BREACH", "STOPWORD"], 1), (facts.to_json()["minigameKinds"], facts.to_json()["maxMinigames"]))
        self.assertEqual(("gate", "gate"), (facts.gate, facts.to_json()["gate"]))
        # Its offer's own clip (2026-11-25), which plays while the gate waits.
        self.assertEqual(("gate-offer", "gate-offer"), (facts.gate_offer, facts.to_json()["gateOffer"]))
        self.assertEqual((300, 170, 260, 170), tuple(facts.story_limits[f"gate.{k}"] for k in ("offer", "offerVideo", "outcome", "video")))
        # The breach's two clips, its offer's and its loss's, and its limits (the gate's).
        self.assertEqual(("breach", "breach"), (facts.breach, facts.to_json()["breach"]))
        self.assertEqual(("breach-offer", "breach-offer"), (facts.breach_offer, facts.to_json()["breachOffer"]))
        self.assertEqual((300, 170, 260, 170), tuple(facts.story_limits[f"breach.{k}"] for k in ("offer", "offerVideo", "outcome", "video")))
        self.assertEqual(170, facts.to_json()["storyLimits"]["breach.offerVideo"])
        # The console game's three clips and its limits (The Last Word, 2026-11-29).
        self.assertEqual(("console-offer", "console-cut", "console-win"), (facts.console_offer, facts.console_cut, facts.console_win))
        self.assertEqual("console-cut", facts.to_json()["consoleCut"])
        self.assertEqual((360, 400, 300), tuple(facts.story_limits[f"console.{k}"] for k in ("offer", "cut", "win")))
        self.assertEqual(["LEFT_FLANK", "RIGHT_FLANK", "LEFT_OUTER", "RIGHT_OUTER", "LEFT_FRONT", "RIGHT_FRONT"], facts.slots)
        # The abilities since 2026-11-28: only GUARD rescues, so only it has a rescue line; GAMBLE and its fail line are gone.
        self.assertEqual(["REVEAL", "GUARD", "TIME"], facts.kinds)
        self.assertEqual((["GUARD"], ["REVEAL", "TIME"]), (facts.rescue_kinds, facts.non_rescue_kinds))
        self.assertEqual([False, True, False, False], [facts.rescues(kind) for kind in ("REVEAL", "GUARD", "TIME", "GAMBLE")])
        self.assertEqual((["REVEAL", "GUARD", "TIME"], ["REVEAL", "TIME"]), (facts.to_json()["kinds"], facts.to_json()["nonRescueKinds"]))
        self.assertEqual(140, facts.companion_limits["ability.rescueLine"])
        self.assertNotIn("ability.failLine", facts.companion_limits)
        self.assertIn("video/fantasy-sunlit-grove/s1-a.mov", facts.probe_paths)
        # A swinging part's limits and a story's swing moments (2026-10-22).
        self.assertEqual({"maxDegrees": 45, "minPeriodS": 1, "maxPeriodS": 10}, facts.swing)
        self.assertEqual(["intro", "prelude", "s1", "s2", "s3", "epilogue"], facts.moments)
        # A prop effect's name (2026-10-26), and a story score's (2026-10-28).
        self.assertEqual("^[a-z][a-z0-9_]*$", facts.effect_pattern)
        self.assertEqual("^[a-z][a-z0-9_]*$", facts.music_pattern)
        self.assertEqual(facts.music_pattern, facts.to_json()["musicPattern"])

    def test_an_enums_comments_hide_none_of_its_entries(self):
        # MinigameKind.BREACH's KDoc holds a `;` (2026-11-27), which used to end the entries before BREACH.
        text = (
            "enum class Kind(val n: Int) {\n"
            "    /** One; the first. */\n"
            "    ONE(1),\n"
            "    // TWO(2); a line comment\n"
            "    /**\n"
            "     * Three (a { brace and } another; then NOT_AN_ENTRY,\n"
            "     */\n"
            '    THREE(3, "a; b } c"),\n'
            "    FOUR(\n"
            "        4,\n"
            "    ),\n"
            "    ;\n"
            "\n"
            "    val AFTER = 1\n"
            "}\n"
        )
        self.assertEqual(["ONE", "THREE", "FOUR"], kotlin_facts._enum_entries(text, "Kind", "Kind.kt"))
        # Without a `;`, the entries end at the enum's closing brace.
        self.assertEqual(["A", "B"], kotlin_facts._enum_entries("enum class Kind {\n    A,\n    B,\n}\n\nenum class Other {\n    C,\n}\n", "Kind", "Kind.kt"))

    def test_a_missing_breach_limit_or_clip_name_refuses(self):
        # A story's breach (Hold the Gate, 2026-11-27): its limits and its two clips' names come from the Kotlin.
        for relative, old, name in (
            (config.CONTENT_LIMITS_KT, "const val BREACH_OUTCOME = 260", "BREACH_OUTCOME"),
            (config.CLIP_IDS_KT, 'const val BREACH_OFFER = "breach-offer"', "val BREACH_OFFER = "),
            (config.CLIP_IDS_KT, 'const val BREACH = "breach"', "val BREACH = "),
        ):
            with self.subTest(name):
                root = helpers.make_root(with_stills=False)
                try:
                    path = root / relative
                    text = path.read_text(encoding="utf-8")
                    self.assertIn(old, text)
                    path.write_text(text.replace(old, ""), encoding="utf-8")
                    with self.assertRaisesRegex(kotlin_facts.ParseError, name):
                        kotlin_facts.load(root)
                finally:
                    helpers.remove_root(root)

    def test_a_rescues_rule_of_another_shape_refuses(self):
        # The rule is `this == <KIND>` since 2026-11-28: the old `this != REVEAL`, a rule naming two kinds or an unknown kind
        # make the editor refuse to start rather than guess.
        old = "val rescues: Boolean get() = this == GUARD"
        for new in ("val rescues: Boolean get() = this != REVEAL", f"{old} || this == TIME", "val rescues: Boolean get() = this == GAMBLE"):
            with self.subTest(new):
                root = helpers.make_root(with_stills=False)
                try:
                    path = root / config.ABILITY_KIND_KT
                    text = path.read_text(encoding="utf-8")
                    self.assertIn(old, text)
                    path.write_text(text.replace(old, new), encoding="utf-8")
                    with self.assertRaisesRegex(kotlin_facts.ParseError, "`rescues` rule"):
                        kotlin_facts.load(root)
                finally:
                    helpers.remove_root(root)

    def test_a_missing_effect_pattern_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.CONTENT_VALIDATOR_KT
            path.write_text(path.read_text(encoding="utf-8").replace("val EFFECT_NAME = Regex(", "val EFFECT = Regex("), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "EFFECT_NAME"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_a_missing_music_pattern_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.CONTENT_VALIDATOR_KT
            path.write_text(path.read_text(encoding="utf-8").replace("val MUSIC_NAME = Regex(", "val MUSIC = Regex("), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "MUSIC_NAME"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_the_window_holds_one_prop_per_slot(self):
        # MAX_WINDOW_PROPS is the slot count, and a story holds at least as many (2026-10-28).
        for old, new in (("const val MAX_WINDOW_PROPS = 6", "const val MAX_WINDOW_PROPS = 7"), ("const val MAX_STORY_PROPS = 16", "const val MAX_STORY_PROPS = 5")):
            with self.subTest(new):
                root = helpers.make_root(with_stills=False)
                try:
                    path = root / config.CONTENT_LIMITS_KT
                    text = path.read_text(encoding="utf-8")
                    self.assertIn(old, text)
                    path.write_text(text.replace(old, new), encoding="utf-8")
                    with self.assertRaisesRegex(kotlin_facts.ParseError, "MAX_WINDOW_PROPS must be the number of slots"):
                        kotlin_facts.load(root)
                finally:
                    helpers.remove_root(root)

    def test_the_page_gets_the_option_and_difficulty_facts(self):
        page = kotlin_facts.load(helpers.REPO).to_json()
        self.assertEqual((16, 6), (page["maxStoryProps"], page["maxWindowProps"]))
        self.assertNotIn("maxProps", page)
        self.assertEqual((2, 3, ["a", "b", "c"]), (page["minOptions"], page["maxOptions"], page["optionLetters"]))
        self.assertEqual((["EASY", "NORMAL", "HARD"], "NORMAL"), (page["difficulties"], page["defaultDifficulty"]))
        self.assertNotIn("optionsPerScene", page)
        self.assertEqual((45, ["intro", "prelude", "s1", "s2", "s3", "epilogue"]), (page["swing"]["maxDegrees"], page["moments"]))
        self.assertEqual(("intro", "prelude", "epilogue"), (page["intro"], page["prelude"], page["epilogue"]))

    def test_the_3d_preview_gets_the_swing_timing(self):
        # The app's TheaterConfig: a swing eases in over 1 s and out over 1.5 s, and bells start 0.3 of a sweep apart.
        theater = kotlin_facts.load(helpers.REPO).theater
        self.assertEqual((1.0, 1.5, 0.3), (theater["swingStartS"], theater["swingSettleS"], theater["swingPhaseStep"]))

    def test_a_missing_swing_limit_or_moment_name_refuses(self):
        for relative, old, name in (
            (config.CONTENT_LIMITS_KT, "const val MAX_SWING_DEG = 45", "MAX_SWING_DEG"),
            (config.CLIP_IDS_KT, 'const val EPILOGUE = "epilogue"', "EPILOGUE"),
            (config.APP_THEATER_CONFIG_KT, "const val SWING_PHASE_STEP = 0.3f", "SWING_PHASE_STEP"),
        ):
            with self.subTest(name):
                root = helpers.make_root(with_stills=False)
                try:
                    path = root / relative
                    text = path.read_text(encoding="utf-8")
                    self.assertIn(old, text)
                    path.write_text(text.replace(old, ""), encoding="utf-8")
                    with self.assertRaisesRegex(kotlin_facts.ParseError, name):
                        kotlin_facts.load(root)
                finally:
                    helpers.remove_root(root)

    def test_the_3d_preview_gets_the_windows_layout(self):
        # The window's layout and depth, the depth fit and the app's scale (the Stories and Lobby 3D preview, 2026-10-21).
        theater = kotlin_facts.load(helpers.REPO).theater
        self.assertEqual(
            {"screenWidthDp": 1840, "screenHeightDp": 1035, "screenCenterYDp": 382.5, "consoleGapDp": 30, "consoleWidthDp": 1600, "consoleHeightDp": 735,
             "videoCornerDp": 43, "windowDepthDp": 640, "nominalHeightM": 1.0, "planeClearanceM": 0.005, "scale": 1.0,
             "videoPlaneZM": 0.001, "consoleCornerDp": 64},
            {key: theater[key] for key in ("screenWidthDp", "screenHeightDp", "screenCenterYDp", "consoleGapDp", "consoleWidthDp", "consoleHeightDp",
                                           "videoCornerDp", "windowDepthDp", "nominalHeightM", "planeClearanceM", "scale",
                                           "videoPlaneZM", "consoleCornerDp")},
        )

    def test_each_screen_size_lays_out_as_the_app_does(self):
        # The Screen size setting (2026-11-07): TheaterLayout.kt's numbers, which TheaterGeometryTest pins too.
        facts = kotlin_facts.load(helpers.REPO)
        self.assertEqual(["SMALL", "MEDIUM", "LARGE"], list(facts.theater["screenSizes"]))
        self.assertEqual(("MEDIUM", "MEDIUM"), (facts.theater["defaultScreenSize"], facts.theater["screenSize"]))
        expected = {
            "SMALL": (1600, 900, 405, -45, 780, {"RIGHT_FLANK": 930, "RIGHT_OUTER": 1160, "RIGHT_FRONT": 760}, 870),
            "MEDIUM": (1840, 1035, 382.5, -135, 735, {"RIGHT_FLANK": 1050, "RIGHT_OUTER": 1160, "RIGHT_FRONT": 880}, 990),
            "LARGE": (2080, 1170, 315, -270, 600, {"RIGHT_FLANK": 1170, "RIGHT_OUTER": 1240, "RIGHT_FRONT": 1000}, 1110),
        }
        for size, (width, height, center, ground, console, dx, fallback) in expected.items():
            theater = kotlin_facts.theater_for(facts.theater, size)
            got = (theater["screenWidthDp"], theater["screenHeightDp"], theater["screenCenterYDp"], theater["groundLineYDp"], theater["consoleHeightDp"])
            self.assertEqual((width, height, center, ground, console), got, size)
            self.assertEqual(fallback, theater["frontFallbackDxDp"], size)
            offsets = kotlin_facts.slot_offsets_for(theater)
            self.assertEqual(dx, {slot: offsets[slot][0] for slot in dx}, size)
            self.assertEqual(-offsets["RIGHT_FLANK"][0], offsets["LEFT_FLANK"][0], size)
        self.assertEqual(kotlin_facts.slot_offsets_for(facts.theater), facts.slot_offsets)

    def test_the_3d_preview_gets_the_genre_themes_corners(self):
        # UiTheme's screen corners and UiConfig's console corners, by genre (2026-10-23).
        theater = kotlin_facts.load(helpers.REPO).theater
        self.assertEqual(
            {
                "FANTASY": {"screenDp": 31.0, "consoleDp": 42},
                "SCIFI": {"screenDp": 9.0, "consoleDp": 10},
                "ACTION": {"screenDp": 6.0, "consoleDp": 10},
            },
            theater["themeCorners"],
        )

    def test_the_room_card_gets_the_spots_and_their_rules(self):
        # Where a story's props stand in the room (branch room-stage-props, 2026-10-26): RoomConfigCore, and the app's
        # room size from RoomConfig.SCALE.
        room = kotlin_facts.load(helpers.REPO).to_json()["room"]
        self.assertEqual({"FLANK": [1.45, 0.1], "OUTER": [2.0, -1.0], "FRONT": [1.3, 1.35]}, room["spots"])
        self.assertEqual(
            {"maxSideM": 4.0, "maxBehindM": 4.0, "userDistanceM": 1.75, "aheadMarginM": 0.3, "panelMarginM": 0.1, "userClearanceM": 0.5, "scale": 2.5},
            {key: value for key, value in room.items() if key != "spots"},
        )

    def test_a_missing_room_constant_refuses(self):
        for relative, old, name in (
            (config.ROOM_CONFIG_CORE_KT, "const val OUTER_SPOT_Z_M = -1.0f", "OUTER_SPOT_Z_M"),
            (config.ROOM_CONFIG_CORE_KT, "const val AHEAD_MARGIN_M = 0.3f", "AHEAD_MARGIN_M"),
            (config.APP_ROOM_CONFIG_KT, "const val SCALE = 2.5f", "SCALE"),
        ):
            with self.subTest(name):
                root = helpers.make_root(with_stills=False)
                try:
                    path = root / relative
                    text = path.read_text(encoding="utf-8")
                    self.assertIn(old, text)
                    path.write_text(text.replace(old, ""), encoding="utf-8")
                    with self.assertRaisesRegex(kotlin_facts.ParseError, name):
                        kotlin_facts.load(root)
                finally:
                    helpers.remove_root(root)

    def test_a_theme_without_its_console_corner_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.UI_CONFIG_KT
            text = path.read_text(encoding="utf-8")
            self.assertIn("const val SCIFI_CONSOLE_CORNER_DP = 10", text)
            path.write_text(text.replace("const val SCIFI_CONSOLE_CORNER_DP = 10", ""), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "SCIFI_CONSOLE_CORNER_DP"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_a_missing_window_depth_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.THEATER_CONFIG_KT
            path.write_text(path.read_text(encoding="utf-8").replace("const val WINDOW_DEPTH_DP = 640f", ""), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "WINDOW_DEPTH_DP"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_an_unknown_default_difficulty_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.STORY_KT
            path.write_text(path.read_text(encoding="utf-8").replace('val difficulty: String = "NORMAL"', 'val difficulty: String = "LEGENDARY"'), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "Story.kt"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_missing_limit_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.CONTENT_LIMITS_KT
            path.write_text(path.read_text(encoding="utf-8").replace("const val HINT = 130", ""), encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "HINT"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)

    def test_unknown_validator_limit_refuses(self):
        root = helpers.make_root(with_stills=False)
        try:
            path = root / config.CONTENT_VALIDATOR_KT
            path.write_text(path.read_text(encoding="utf-8") + "\n// ContentLimits.NEW_FIELD\n", encoding="utf-8")
            with self.assertRaisesRegex(kotlin_facts.ParseError, "NEW_FIELD"):
                kotlin_facts.load(root)
        finally:
            helpers.remove_root(root)


if __name__ == "__main__":
    unittest.main()
