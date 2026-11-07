"""The Room card's and the Room mode's placement math (static/js/room_math.js, branch room-stage-props, 2026-10-26),
run in node against the app's RoomPlannerTest cases. The app's numbers are in Stage space, with the window where PICO
opens it, 1.75 m ahead of the user; the editor's are in the window's frame, so z here is the app's z + 1.75. Skipped
where node isn't installed."""
import json
import math
import shutil
import subprocess
import unittest
from pathlib import Path

import config
import kotlin_facts
from tests import helpers

NODE = shutil.which("node")
RUNNER = Path(__file__).with_name("scene_math_runner.mjs")
# The emulator's 0.0008 m/dp at the app's SCALE 1.0, as RoomPlannerTest sizes the props.
MPD = config.PREVIEW["metersPerDp"]


@unittest.skipUnless(NODE, "node isn't on PATH")
class RoomMathTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        facts = kotlin_facts.load(helpers.REPO).to_json()
        cls.room = facts["room"]
        cls.theater = facts["theater"]
        cls.pine = next(p for p in helpers.load_json(helpers.FIXTURES / "props" / "catalog.json")["props"] if p["id"] == "pine_tree")

    def js(self, *calls):
        result = subprocess.run(
            [NODE, str(RUNNER), "room_math.js"],
            input=json.dumps({"calls": [list(call) for call in calls]}),
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=60,
        )
        self.assertEqual(0, result.returncode, result.stderr)
        return json.loads(result.stdout)

    def place(self, slot, yaw=0, room=None):
        prop = {"asset": "pine_tree", "slot": slot, "yawDeg": yaw}
        if room is not None:
            prop["room"] = room
        return ("roomPlacement", prop, self.pine, MPD, self.theater["scale"], self.room)

    def assertAt(self, expected, placed, places=4):
        self.assertAlmostEqual(expected[0], placed["x"], places=places, msg="x")
        self.assertAlmostEqual(expected[1], placed["z"], places=places, msg="z")

    def test_without_a_spot_each_slot_stands_at_its_default(self):
        slots = ("LEFT_FLANK", "RIGHT_FLANK", "LEFT_OUTER", "RIGHT_OUTER", "LEFT_FRONT", "RIGHT_FRONT")
        placed = self.js(*(self.place(slot) for slot in slots), self.place("LEFT_FLANK", yaw=30))
        for slot, at, p in zip(slots, ((-1.45, 0.1), (1.45, 0.1), (-2.0, -1.0), (2.0, -1.0), (-1.3, 1.35), (1.3, 1.35)), placed):
            with self.subTest(slot):
                self.assertAt(at, p)
                self.assertFalse(p["own"])
        turned = placed[-1]
        self.assertEqual(30, turned["yawDeg"])
        # The pine, 760 dp at 2.5× the window's size, stands 1.52 m tall; its footprint is 0.3 of that.
        self.assertAlmostEqual(1.52, turned["heightM"], places=4)
        self.assertAlmostEqual(0.3 * 1.52, turned["r"], places=4)

    def test_a_spot_places_and_turns_the_prop(self):
        (p,) = self.js(self.place("LEFT_FLANK", yaw=30, room={"x": 0.5, "z": -2, "yawDeg": 45}))
        self.assertAt((0.5, -2), p)
        self.assertEqual((45, True, False), (p["yawDeg"], p["own"], p["pushed"]))

    def test_a_prop_too_close_to_the_user_is_pushed_outward(self):
        (p,) = self.js(self.place("LEFT_FLANK", room={"x": 0.2, "z": 1.45}))
        needed = self.room["userClearanceM"] + 0.3 * 1.52
        length = math.hypot(0.2, 0.3)
        self.assertAt((0.2 / length * needed, 1.75 - 0.3 / length * needed), p)
        self.assertTrue(p["pushed"])

    def test_only_a_prop_between_the_user_and_the_panels_blocks_them(self):
        half = 1040 * MPD  # the Large screen's half-width, 0.832 m: the widest wedge
        r = 0.3 * 1.52
        self.assertEqual([half], self.js(("panelHalfWidthM", self.theater, MPD)))  # the Large screen's, the widest
        cases = {
            "in front of the screen": ((0, 0.8), True),
            "half across the console's edge": ((0.9, 0.5), True),
            "beside the screen": ((-1.45, 0.1), False),
            "behind the window plane": ((0, -0.8), False),
            "beside the user": ((1.3, 1.35), False),
        }
        answers = self.js(*(("blocksPanels", {"x": x, "z": z}, r, half, self.room) for (x, z), _ in cases.values()))
        for (name, (_, expected)), answer in zip(cases.items(), answers):
            self.assertEqual(expected, answer, name)

    def test_the_spot_rules_match_the_apps(self):
        passing, side, behind, ahead, text = self.js(
            ("spotErrors", {"x": -4, "z": 1.45, "yawDeg": 0}, self.room),
            ("spotErrors", {"x": 4.01, "z": 0, "yawDeg": 0}, self.room),
            ("spotErrors", {"x": 0, "z": -4.01, "yawDeg": 0}, self.room),
            ("spotErrors", {"x": 0, "z": 1.46, "yawDeg": 0}, self.room),
            ("spotErrors", {"x": "near", "z": 0, "yawDeg": 0}, self.room),
        )
        self.assertEqual([], passing)
        self.assertEqual([["x", "at most 4 m to either side of the screen"]], side)
        self.assertEqual([["z", "at most 4 m behind the screen"]], behind)
        self.assertEqual([["z", "must stay ahead of you: at most 1.45 m in front of the screen"]], ahead)
        self.assertEqual([["x", "must be a number"]], text)

    def test_warnings_and_overlaps(self):
        r = 0.3 * 1.52
        placements = [
            {"label": "LEFT_FLANK", "x": -1.45, "z": 0.1, "r": r, "pushed": False},
            {"label": "ROOM_1", "x": -1.45, "z": -0.5, "r": r, "pushed": False},
            {"label": "RIGHT_FLANK", "x": 0.3, "z": 0.6, "r": r, "pushed": True},
        ]
        (out,) = self.js(("warnings", placements, 0.64, self.room))
        self.assertEqual({"window": False, "close": False, "overlaps": ["ROOM_1"]}, out["LEFT_FLANK"])
        self.assertEqual(["LEFT_FLANK"], out["ROOM_1"]["overlaps"])
        self.assertEqual({"window": True, "close": True, "overlaps": []}, out["RIGHT_FLANK"])

    def test_room_only_props_are_labelled_among_themselves(self):
        # The app's RoomPlannerTest case (2026-10-28): slotted props keep their slot, the others count among themselves.
        props = [
            {"asset": "pine_tree", "slot": "LEFT_FLANK"},
            {"asset": "pine_tree", "room": {"x": -2.6, "z": -2.2, "yawDeg": 20}},
            {"asset": "pine_tree", "slot": "RIGHT_FLANK"},
            {"asset": "pine_tree", "room": {"x": 2.6, "z": -2.2, "yawDeg": -20}},
            {"asset": "pine_tree"},
        ]
        labels = self.js(*(("propLabel", props, i) for i in range(5)))
        self.assertEqual(["LEFT_FLANK", "ROOM_1", "RIGHT_FLANK", "ROOM_2", "ROOM_3"], labels)
        self.assertEqual(
            ["Left flank", "Room prop 2", "Right outer"],
            self.js(("labelText", "LEFT_FLANK"), ("labelText", "ROOM_2"), ("labelText", "RIGHT_OUTER")),
        )
        # A room-only prop stands at its own spot (the app's z −3.95 is −2.2 here); without one it has none.
        spot, at, nowhere = self.js(
            ("spotOf", props[1], self.room),
            ("roomPlacement", props[1], self.pine, MPD, self.theater["scale"], self.room),
            ("roomPlacement", props[4], self.pine, MPD, self.theater["scale"], self.room),
        )
        self.assertEqual({"spot": {"x": -2.6, "z": -2.2, "yawDeg": 20}, "own": True}, spot)
        self.assertAt((-2.6, -2.2), at)
        self.assertEqual((20, True), (at["yawDeg"], at["own"]))
        self.assertIsNone(nowhere)

    def test_the_panel_column_covers_both_sides_of_the_window(self):
        r = 0.3 * 1.52
        cases = {
            "in front of the screen": ((0, 0.8), True),
            "behind the screen": ((0.3, -2), True),
            "behind, past the console's edge as you see it": ((2.6, -2), False),
            "beside the screen": ((-1.45, 0.1), False),
        }
        answers = self.js(*(("inPanelColumn", {"x": x, "z": z}, r, 0.64, self.room) for (x, z), _ in cases.values()))
        for (name, (_, expected)), answer in zip(cases.items(), answers):
            self.assertEqual(expected, answer, name)

    def test_a_free_spot_keeps_clear_of_the_others(self):
        r = 0.3 * 1.52
        half = 1040 * MPD  # the Large screen's half-width, 0.832 m: the widest wedge
        # The Sunlit Grove's six slots at their default spots, the pine's size each.
        defaults = [{"x": x, "z": z, "r": r} for x, z in ((-1.45, 0.1), (1.45, 0.1), (-2.0, -1.0), (2.0, -1.0), (-1.3, 1.35), (1.3, 1.35))]
        placed = list(defaults)
        spots = []
        for _ in range(10):
            (spot,) = self.js(("freeSpot", placed, r, half, self.room))
            spots.append(spot)
            placed.append({"x": spot["x"], "z": spot["z"], "r": r})
        checks = self.js(*(("spotErrors", s, self.room) for s in spots), *(("inPanelColumn", s, r, half, self.room) for s in spots))
        self.assertEqual([[]] * 10, checks[:10])
        self.assertEqual([False] * 10, checks[10:])
        for i, a in enumerate(placed):
            for b in placed[i + 1:]:
                self.assertGreaterEqual(math.hypot(a["x"] - b["x"], a["z"] - b["z"]), 2 * r + 0.1 - 1e-6, (a, b))
        for s in spots:
            self.assertEqual(0, s["yawDeg"])
            self.assertGreaterEqual(math.hypot(s["x"], s["z"] - self.room["userDistanceM"]), self.room["userClearanceM"] + r)
        # They alternate sides, starting on the left when both sides hold as many.
        self.assertEqual([-1, 1] * 5, [1 if s["x"] > 0 else -1 for s in spots])
        # The same props always give the same spot.
        self.assertEqual(self.js(("freeSpot", defaults, r, half, self.room)), [spots[0]])

    def test_a_full_room_still_gets_the_roomiest_spot(self):
        # Props everywhere a ring reaches: no spot keeps the gap, so the one farthest from its nearest prop.
        crowd = [{"x": x / 2, "z": z / 2, "r": 0.3} for x in range(-8, 9) for z in range(-8, 3)]
        (spot,) = self.js(("freeSpot", crowd, 0.3, 0.64, self.room))
        self.assertEqual([], self.js(("spotErrors", spot, self.room))[0])
        self.assertFalse(self.js(("inPanelColumn", spot, 0.3, 0.64, self.room))[0])

    def test_turning_and_rounding(self):
        toward, front, wrapped, back, spot = self.js(
            ("yawToward", {"x": 0, "z": 0}, {"x": 1, "z": 0}),
            ("facing", 90),
            ("normalizedYaw", 540),
            ("normalizedYaw", -180),
            ("rounded", {"x": 1.234, "z": -0.004, "yawDeg": 190.4}),
        )
        self.assertAlmostEqual(90, toward)
        self.assertAlmostEqual(1, front["x"])
        self.assertAlmostEqual(0, front["z"])
        self.assertEqual((180, 180), (wrapped, back))
        self.assertEqual({"x": 1.23, "z": 0, "yawDeg": -170}, spot)

    def test_a_spot_that_isnt_numbers_has_no_placement(self):
        unknown_slot, unknown_with_a_spot, not_numbers = self.js(
            ("roomPlacement", {"asset": "pine_tree", "slot": "NOWHERE"}, self.pine, MPD, 1, self.room),
            # As in the app, an unknown slot stays skipped even with a spot of its own.
            ("roomPlacement", {"asset": "pine_tree", "slot": "NOWHERE", "room": {"x": 0, "z": -2}}, self.pine, MPD, 1, self.room),
            self.place("LEFT_FLANK", room={"x": "a", "z": 0}),
        )
        self.assertEqual((None, None, None), (unknown_slot, unknown_with_a_spot, not_numbers))
