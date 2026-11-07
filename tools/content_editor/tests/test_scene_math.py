"""The 3D preview's placement math (static/js/scene_math.js), run in node against the app's PropPlanner cases and
props.py's fit, so the preview can't drift from the app. Skipped where node isn't installed."""
import json
import shutil
import subprocess
import unittest
from pathlib import Path

import config
import kotlin_facts
import props
from tests import helpers

NODE = shutil.which("node")
RUNNER = Path(__file__).with_name("scene_math_runner.mjs")


@unittest.skipUnless(NODE, "node isn't on PATH")
class SceneMathTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        facts = kotlin_facts.load(helpers.REPO)
        cls.theater = facts.theater
        cls.offsets = facts.to_json()["slotOffsets"]
        cls.slots = facts.slots
        cls.catalog = {p["id"]: p for p in helpers.load_json(helpers.FIXTURES / "props" / "catalog.json")["props"]}

    def js(self, *calls):
        result = subprocess.run(
            [NODE, str(RUNNER)],
            input=json.dumps({"calls": [list(call) for call in calls]}),
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=60,
        )
        self.assertEqual(0, result.returncode, result.stderr)
        return json.loads(result.stdout)

    def theater_with(self, **changes):
        return dict(self.theater, **changes)

    def assertVec(self, expected, actual, places=4):
        for axis, value in zip("xyz", expected):
            self.assertAlmostEqual(value, actual[axis], places=places, msg=axis)

    def plan(self, slot, theater, mpd=0.001):
        """The fixture pine in [slot], as PropPlannerTest places it (metersPerDp 0.001)."""
        return ("placement", {"asset": "pine_tree", "slot": slot}, self.catalog["pine_tree"], theater, self.offsets, mpd)

    def test_the_apps_planner_cases(self):
        # PropPlannerTest: front allowed, behind allowed (its default).
        front = self.theater_with(frontAllowed=True, behindAllowed=True)
        flank, outer = self.js(self.plan("LEFT_FLANK", front), self.plan("RIGHT_OUTER", front))
        self.assertVec((-1.05, -0.135, 0.06), flank["position"])
        self.assertAlmostEqual(0.76, flank["scale"], places=4)
        self.assertEqual(1, flank["fit"])
        self.assertAlmostEqual(174 / 228, outer["fit"], places=4)
        self.assertAlmostEqual(0.76 * 174 / 228, outer["scale"], places=4)
        # Front not allowed: the fronts move out and back, the flanks go behind.
        no_front = self.theater_with(frontAllowed=False, behindAllowed=True)
        left_front, left_flank = self.js(self.plan("LEFT_FRONT", no_front), self.plan("LEFT_FLANK", no_front))
        self.assertVec((-0.99, -0.135, -0.04), left_front["position"])
        self.assertAlmostEqual(-0.04, left_flank["position"]["z"])
        # Behind not allowed (today): the outers come just in front of the plane.
        no_behind = self.theater_with(frontAllowed=True, behindAllowed=False)
        right_outer, right_front = self.js(self.plan("RIGHT_OUTER", no_behind), self.plan("RIGHT_FRONT", no_behind))
        self.assertVec((1.16, -0.135, 0.02), right_outer["position"])
        self.assertAlmostEqual(0.16, right_front["position"]["z"])
        # SCALE 0.8 scales x, y and the size, never z.
        full, small = self.js(self.plan("LEFT_FLANK", front), self.plan("LEFT_FLANK", self.theater_with(frontAllowed=True, behindAllowed=True, scale=0.8)))
        self.assertAlmostEqual(full["position"]["x"] * 0.8, small["position"]["x"], places=5)
        self.assertAlmostEqual(full["position"]["z"], small["position"]["z"])
        self.assertAlmostEqual(full["scale"] * 0.8, small["scale"], places=5)

    def test_the_apps_depth_fit_cases(self):
        box = 640 * 0.0008
        c = self.theater["planeClearanceM"]
        no_behind = self.theater_with(behindAllowed=False)
        shelf, inside, past, pine, behind = self.js(
            ("depthFit", 0.06, 0.06 - 0.103, 0.163, box, no_behind),
            ("depthFit", 0.16, 0.1, 0.3, box, no_behind),
            ("depthFit", 0.4, 0.2, 0.6, box, no_behind),
            ("depthFit", 0.06, 0.06 - 0.29, 0.06 + 0.29, box, no_behind),
            ("depthFit", 0.06, -0.3, 0.9, box, self.theater_with(behindAllowed=True)),
        )
        self.assertAlmostEqual(c + 0.043, shelf["shiftM"], places=6)
        self.assertEqual(1, shelf["scale"])
        self.assertEqual({"shiftM": 0, "scale": 1}, inside)
        self.assertAlmostEqual(box - c - 0.6, past["shiftM"], places=6)
        # The Sunlit Grove's right-flank pine on the emulator (docs/evidence/props-depth-fit): dz 0.196, scale 0.866.
        self.assertEqual("0.196", f"{pine['shiftM']:.3f}")
        self.assertEqual("0.866", f"{pine['scale']:.3f}")
        self.assertEqual({"shiftM": 0, "scale": 1}, behind)

    def test_slot_offsets_and_fits_match_props_py(self):
        calls, expected = [], []
        for slot in self.slots:
            for asset in self.catalog.values():
                dx, z = props.slot_offset(slot, self.theater, {s: (o["dxDp"], o["zM"]) for s, o in self.offsets.items()})
                calls.append(("slotOffset", slot, self.theater, self.offsets))
                calls.append(("widthFit", dx, asset["heightDp"], asset["halfWidthFrac"], self.theater))
                expected.append(({"dxDp": dx, "zM": z}, props.fit(dx, asset["heightDp"], asset["halfWidthFrac"], self.theater)))
        results = self.js(*calls)
        for (offset, fit), got_offset, got_fit in zip(expected, results[0::2], results[1::2]):
            self.assertEqual(offset, got_offset)
            self.assertAlmostEqual(fit, got_fit, places=9)

    def test_each_screen_size_matches_kotlin_facts(self):
        # The Screen size switch (2026-11-07): theaterFor and slotOffsetsFor mirror kotlin_facts' theater_for and slot_offsets_for.
        sizes = list(self.theater["screenSizes"])
        results = self.js(*(("theaterFor", self.theater, size) for size in sizes))
        offsets = self.js(*(("slotOffsetsFor", t) for t in results))
        for size, got, got_offsets in zip(sizes, results, offsets):
            want = kotlin_facts.theater_for(self.theater, size)
            for key in ("screenSize", "screenWidthDp", "screenHeightDp", "consoleHeightDp", "screenCenterYDp", "groundLineYDp", "frontFallbackDxDp"):
                self.assertEqual(want[key], got[key], f"{size} {key}")
            want_offsets = {s: {"dxDp": dx, "zM": z} for s, (dx, z) in kotlin_facts.slot_offsets_for(want).items()}
            self.assertEqual(want_offsets, got_offsets, size)

    def test_the_window_layout(self):
        (layout,) = self.js(("windowLayout", self.theater, config.PREVIEW["metersPerDp"], config.PREVIEW["consoleStoryDp"]))
        self.assertAlmostEqual(1.08, layout["halfWidthM"])
        self.assertAlmostEqual(0.72, layout["halfHeightM"])
        self.assertAlmostEqual(0.512, layout["depthM"])
        self.assertAlmostEqual(-0.108, layout["groundY"])
        self.assertAlmostEqual(0.306, layout["screen"]["centerY"])
        self.assertAlmostEqual(1.472, layout["screen"]["width"])
        self.assertAlmostEqual(0.0344, layout["screen"]["corner"])
        self.assertAlmostEqual(0.001, layout["screen"]["z"])
        self.assertAlmostEqual(-0.132, layout["console"]["top"])
        self.assertAlmostEqual(1.28, layout["console"]["width"])
        self.assertAlmostEqual(0.28, layout["console"]["height"])
        self.assertAlmostEqual(0.0512, layout["console"]["corner"])

    def test_a_storys_genre_sets_the_window_corners(self):
        # A genre's UI theme rounds the screen and the console (2026-10-23); the lobby and unknown genres keep the lobby's.
        meters, console = config.PREVIEW["metersPerDp"], config.PREVIEW["consoleStoryDp"]
        scifi, lobby, other = self.js(
            ("windowLayout", self.theater, meters, console, "SCIFI"),
            ("windowLayout", self.theater, meters, console, None),
            ("windowLayout", self.theater, meters, console, "HORROR"),
        )
        self.assertAlmostEqual(0.0072, scifi["screen"]["corner"])
        self.assertAlmostEqual(0.008, scifi["console"]["corner"])
        for layout in (lobby, other):
            self.assertAlmostEqual(0.0344, layout["screen"]["corner"])
            self.assertAlmostEqual(0.0512, layout["console"]["corner"])
        self.assertAlmostEqual(lobby["screen"]["width"], scifi["screen"]["width"])

    def test_a_swing_mirrors_the_apps(self):
        # SwingTest's pivot (bell_tower.glb's tripo_part_3) and offsets, and the tween's ends (2026-10-22).
        pivot, first, second, wrapped, start, half, quarter, offset = self.js(
            ("swingPivot", {"x": -0.0765, "y": 0.572, "z": 0.013}, {"x": 0.0785, "y": 0.808, "z": 0.167}),
            ("swingOffsetS", 0, 3, 0.3),
            ("swingOffsetS", 1, 3, 0.3),
            ("swingOffsetS", 4, 3, 0.3),
            ("swingAngle", 0, 15, 3),
            ("swingAngle", 1.5, 15, 3),
            ("swingAngle", 0.75, 15, 3),
            ("swingAngle", 0, 15, 3, 1.5),
        )
        self.assertVec((0.001, 0.808, 0.09), pivot, places=6)
        self.assertEqual(0, first)
        self.assertAlmostEqual(0.45, second, places=9)
        self.assertAlmostEqual(0.3, wrapped, places=6)
        # From -degrees, to +degrees at half the period, through rest in between; an offset shifts the start.
        self.assertAlmostEqual(-15, start, places=9)
        self.assertAlmostEqual(15, half, places=9)
        self.assertAlmostEqual(0, quarter, places=9)
        self.assertAlmostEqual(15, offset, places=9)

    def test_log_lines_use_the_apps_format(self):
        placed = [
            {"assetId": "pine_tree", "slot": "RIGHT_FLANK", "fit": {"shiftM": 0.19604, "scale": 0.86552},
             "bounds": {"min": {"x": 0.495, "y": -0.0352, "z": 0.005}, "max": {"x": 0.9931, "y": 0.4912, "z": 0.507}}},
            {"assetId": "rock_cluster", "slot": "RIGHT_FRONT", "fit": {"shiftM": 0, "scale": 1},
             "bounds": {"min": {"x": 0.478, "y": -0.0352, "z": 0.046}, "max": {"x": 0.738, "y": 0.109, "z": 0.274}}},
            {"assetId": "bell_tower", "slot": "LEFT_FLANK", "fit": {"shiftM": 0, "scale": 1},
             "bounds": {"min": {"x": -0.9, "y": -0.0352, "z": 0.02}, "max": {"x": -0.6, "y": 0.5, "z": 0.3}},
             "swing": {"part": "tripo_part_3", "pivot": {"x": 0.001, "y": 0.808, "z": 0.09}, "degrees": 15, "periodS": 3, "offsetS": 0.45}},
        ]
        (lines,) = self.js(("logLines", placed, 2))
        self.assertEqual(
            [
                "prop_depth_fit asset=pine_tree slot=RIGHT_FLANK dz=0.196 scale=0.866",
                "prop_bounds asset=pine_tree slot=RIGHT_FLANK min=0.495,-0.035,0.005 max=0.993,0.491,0.507",
                "prop_bounds asset=rock_cluster slot=RIGHT_FRONT min=0.478,-0.035,0.046 max=0.738,0.109,0.274",
                "prop_bounds asset=bell_tower slot=LEFT_FLANK min=-0.900,-0.035,0.020 max=-0.600,0.500,0.300",
                # PropRenderer's prop_swing_rig: floats with two decimals (EvtFormat), the pivot and moved as it formats them.
                "prop_swing_rig asset=bell_tower slot=LEFT_FLANK part=tripo_part_3 pivot=0.001,0.808,0.090 degrees=15.00 period_s=3.00 offset_s=0.45 moved=0.0000",
                # Two room-only props (2026-10-28) don't stand around the window.
                "props_placed count=3 skipped=2 moved=1",
            ],
            lines,
        )


if __name__ == "__main__":
    unittest.main()
