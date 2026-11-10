"""The Props tab's operations over a temporary root: models, the catalog, fits, budgets and Save's fingerprint."""
import io
import json
import unittest

import config
import props
import service
from tests import helpers


class PropsTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.editor = service.Editor(self.root, stills_runner=helpers.FakeStills())
        self.folder = self.root / config.PROPS_DIR

    def tearDown(self):
        helpers.remove_root(self.root)

    def upload(self, data, name="model.glb"):
        return self.editor.upload(io.BytesIO(data), len(data), name)

    def catalog(self):
        return json.loads((self.root / config.CATALOG).read_text(encoding="utf-8"))

    def entry(self, prop_id):
        return next(p for p in self.catalog()["props"] if p["id"] == prop_id)

    def assert_api_error(self, status, code, call):
        with self.assertRaises(service.ApiError) as caught:
            call()
        self.assertEqual((status, code), (caught.exception.status, caught.exception.code), caught.exception.message)

    def test_listing_matches_the_placeholders(self):
        listing = self.editor.props()
        self.assertEqual(10, len(listing["props"]))
        pine = next(p for p in listing["props"] if p["id"] == "pine_tree")
        self.assertEqual("placeholder", pine["uses"])
        self.assertEqual([], pine["errors"])
        fits = {(p["story"], p["slot"]): p["fit"] for p in pine["placements"]}
        self.assertEqual(0.763, fits[("fantasy-sunlit-grove", "RIGHT_OUTER")])  # the launch content's smallest fit (0.807 before the screen grew, 2026-11-06)
        self.assertEqual(1.0, fits[("fantasy-sunlit-grove", "LEFT_FLANK")])
        self.assertEqual([], listing["orphans"])
        self.assertTrue(all(s["triangles"] > 0 and not s["over"] for s in listing["stories"]))
        # The lobby's two lantern posts: their own triangle row, and placements marked as the lobby's.
        self.assertEqual(("lobby", "Lobby", False), (listing["lobby"]["id"], listing["lobby"]["title"], listing["lobby"]["over"]))
        lantern = next(p for p in listing["props"] if p["id"] == "lantern_post")
        lobby = [(p["slot"], p["fit"]) for p in lantern["placements"] if p["lobby"]]
        self.assertEqual([("LEFT_FLANK", 1.0), ("RIGHT_FLANK", 1.0)], sorted(lobby))
        self.assertEqual(2 * (lantern["probe"] or {}).get("triangles", 0), listing["lobby"]["triangles"])

    def test_room_only_props_count_without_a_fit(self):
        # A story's prop without a slot (2026-10-28) stands only in the room: no fit or top, its own label, and its
        # triangles in the story's total.
        story_id = "fantasy-sunlit-grove"
        before = next(s for s in self.editor.props()["stories"] if s["id"] == story_id)["triangles"]
        content = self.editor.content()
        story = next(e["data"] for e in content["stories"] if e["origin"] == story_id)
        story["props"] = story["props"] + [{"asset": "pine_tree", "room": {"x": -2.6, "z": -2.2, "yawDeg": 20}}, {"asset": "rock_cluster", "room": {"x": 2.6, "z": -2.2}}]
        self.editor.save(
            {
                "fingerprint": content["fingerprint"],
                "companionsFile": content["companionsFile"],
                "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
                "lobbyFile": content["lobbyFile"],
                "stories": content["stories"],
                "deleted": {"stories": [], "companions": []},
            }
        )
        # Saved as the app reads it: no slot, and the spot.
        saved = json.loads((self.root / config.DOCS_CONTENT / config.STORIES_DIR / f"{story_id}.json").read_text(encoding="utf-8"))
        self.assertEqual({"asset": "rock_cluster", "room": {"x": 2.6, "z": -2.2}}, saved["props"][-1])
        listing = self.editor.props()
        pine = next(p for p in listing["props"] if p["id"] == "pine_tree")
        room = [p for p in pine["placements"] if p["slot"] is None]
        self.assertEqual([("ROOM_1", 20, None, None)], [(p["label"], p["yawDeg"], p["fit"], p["topDp"]) for p in room])
        self.assertEqual([], pine["errors"])
        rock = next(p for p in listing["props"] if p["id"] == "rock_cluster")
        self.assertEqual(["ROOM_2"], [p["label"] for p in rock["placements"] if p["slot"] is None])
        after = next(s for s in listing["stories"] if s["id"] == story_id)["triangles"]
        self.assertEqual(before + pine["probe"]["triangles"] + rock["probe"]["triangles"], after)

    def test_upload_fits_the_model_and_apply_updates_the_catalog(self):
        record = self.upload(helpers.glb("cargo_crate", scale=2.0, translation=(0.5, 1.0, 0.0)))
        self.assertEqual("model", record["kind"])
        self.assertFalse(record["before"]["fits"])
        self.assertTrue(record["after"]["fits"])
        result = self.editor.apply_prop("pine_tree", record["uploadId"], 700, 0)
        self.assertTrue((self.folder / "pine_tree.glb").is_file())
        self.assertEqual("final", result["prop"]["uses"])
        self.assertEqual({"id": "pine_tree", "heightDp": 700, "halfWidthFrac": 0.84, "file": "pine_tree.glb", "ph": "PH_pine_tree.glb"}, self.entry("pine_tree"))
        # Exactly gen_placeholder_props.write_catalog's format.
        self.assertEqual(props.catalog_bytes(self.catalog()), (self.root / config.CATALOG).read_bytes())

    def test_replace_trashes_the_old_final(self):
        first = self.upload(helpers.glb("oil_barrel"))
        self.editor.apply_prop("oil_barrel", first["uploadId"])
        second = self.upload(helpers.glb("oil_barrel", scale=4.0))
        result = self.editor.apply_prop("oil_barrel", second["uploadId"], None, 90)
        self.assertEqual(1, len(result["trashed"]))
        self.assertTrue(result["trashed"][0].endswith("oil_barrel.glb"))

    def test_back_to_the_placeholder_restores_the_table_width(self):
        record = self.upload(helpers.glb("rock_cluster", scale=3.0))
        self.editor.apply_prop("pine_tree", record["uploadId"])
        self.assertNotEqual(0.3, self.entry("pine_tree")["halfWidthFrac"])
        result = self.editor.remove_prop_file("pine_tree")
        self.assertEqual(0.3, self.entry("pine_tree")["halfWidthFrac"])
        self.assertEqual("placeholder", result["prop"]["uses"])
        self.assertFalse((self.folder / "pine_tree.glb").exists())

    def test_a_bad_model_is_refused(self):
        record = self.upload(helpers.glb(gltf_edit=lambda g: g["buffers"].append({"uri": "x.bin", "byteLength": 4})))
        self.assertIsNotNone(record["before"]["error"])
        self.assert_api_error(400, "bad_model", lambda: self.editor.apply_prop("pine_tree", record["uploadId"]))
        self.assertFalse((self.folder / "pine_tree.glb").exists())

    def test_create_a_prop_without_placeholder_then_delete_it(self):
        record = self.upload(helpers.glb("road_barrier", scale=0.5))
        result = self.editor.create_prop("stone_arch", 500, record["uploadId"], 0)
        self.assertIn("stone_arch", result["catalogIds"])
        self.assertEqual({"id": "stone_arch", "heightDp": 500, "halfWidthFrac": 1.01, "file": "stone_arch.glb"}, self.entry("stone_arch"))
        self.assertEqual("final", result["prop"]["uses"])
        self.assert_api_error(400, "no_placeholder", lambda: self.editor.remove_prop_file("stone_arch"))
        result = self.editor.delete_prop("stone_arch")
        self.assertNotIn("stone_arch", result["catalogIds"])
        self.assertFalse((self.folder / "stone_arch.glb").exists())

    def test_create_refuses_bad_or_taken_ids_and_heights(self):
        record = self.upload(helpers.glb())
        self.assert_api_error(400, "bad_id", lambda: self.editor.create_prop("Stone-Arch", 500, record["uploadId"]))
        self.assert_api_error(409, "exists", lambda: self.editor.create_prop("pine_tree", 500, record["uploadId"]))
        self.assert_api_error(400, "bad_height", lambda: self.editor.create_prop("stone_arch", 0, record["uploadId"]))
        self.assert_api_error(400, "bad_facing", lambda: self.editor.create_prop("stone_arch", 400, record["uploadId"], 45))

    def test_a_prop_in_use_cant_be_deleted(self):
        self.assert_api_error(409, "in_use", lambda: self.editor.delete_prop("pine_tree"))

    def test_a_prop_only_the_lobby_uses_cant_be_deleted(self):
        record = self.upload(helpers.glb("cargo_crate"))
        self.editor.create_prop("stone_arch", 300, record["uploadId"], 0)
        content = self.editor.content()
        lobby = dict(content["lobbyFile"])
        lobby["props"] = lobby["props"] + [{"asset": "stone_arch", "slot": "LEFT_OUTER", "yawDeg": 0}]
        self.editor.save(
            {
                "fingerprint": content["fingerprint"],
                "companionsFile": content["companionsFile"],
                "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
                "lobbyFile": lobby,
                "stories": content["stories"],
                "deleted": {"stories": [], "companions": []},
            }
        )
        with self.assertRaises(service.ApiError) as caught:
            self.editor.delete_prop("stone_arch")
        self.assertEqual((409, "in_use"), (caught.exception.status, caught.exception.code))
        self.assertIn("the lobby", caught.exception.message)

    def test_height_and_fit_errors(self):
        # pine_tree stands in an OUTER slot: at 1400 dp it would shrink under 0.6 and stand above the window.
        result = self.editor.set_prop_height("pine_tree", 1400)
        self.assertEqual(1400, self.entry("pine_tree")["heightDp"])
        self.assertTrue(any("shrunk" in e for e in result["prop"]["errors"]))
        self.assert_api_error(400, "bad_height", lambda: self.editor.set_prop_height("pine_tree", 99999))

    def test_only_the_lobbys_props_must_fit_under_the_window(self):
        # A story's props stand in the room (2026-10-28): above the window's top is a warning for a story's prop, which
        # stands around the window only when the room is off or refused, and an error for the lobby's.
        result = self.editor.set_prop_height("pine_tree", 1400)
        self.assertTrue(any("above the window's" in w and "around the window" in w for w in result["prop"]["warnings"]), result["prop"]["warnings"])
        self.assertFalse(any("above the window's" in e for e in result["prop"]["errors"]))
        result = self.editor.set_prop_height("lantern_post", 1200)
        self.assertTrue(any(e.startswith(f"{props.LOBBY_ID} ") and "above the window's" in e for e in result["prop"]["errors"]), result["prop"]["errors"])

    def test_a_part_can_swing_and_stop(self):
        # A swinging part (2026-10-22): written after the entry's other keys, in the catalog's format, and listed.
        result = self.editor.set_prop_swing("pine_tree", {"part": "PH_pine_tree", "degrees": "15", "periodS": 3.0})
        swing = {"part": "PH_pine_tree", "degrees": 15, "periodS": 3}
        self.assertEqual(
            {"id": "pine_tree", "heightDp": 760, "halfWidthFrac": 0.3, "file": "pine_tree.glb", "ph": "PH_pine_tree.glb", "swing": swing},
            self.entry("pine_tree"),
        )
        self.assertEqual(props.catalog_bytes(self.catalog()), (self.root / config.CATALOG).read_bytes())
        self.assertEqual((swing, []), (result["prop"]["swing"], result["prop"]["errors"]))
        self.assertEqual(["PH_pine_tree"], result["prop"]["probe"]["parts"])
        self.assertEqual({"maxDegrees": 45, "minPeriodS": 1, "maxPeriodS": 10}, result["props"]["limits"]["swing"])
        result = self.editor.set_prop_swing("pine_tree", None)
        self.assertNotIn("swing", self.entry("pine_tree"))
        self.assertIsNone(result["prop"]["swing"])

    def test_a_bad_swing_is_refused(self):
        for swing, fragment in (
            ({"part": "bell", "degrees": 15, "periodS": 3}, "isn't in the model"),
            ({"part": "PH_pine_tree", "degrees": 0, "periodS": 3}, "more than 0 and at most 45"),
            ({"part": "PH_pine_tree", "degrees": 46, "periodS": 3}, "at most 45"),
            ({"part": "PH_pine_tree", "degrees": 15, "periodS": 12}, "1 to 10 s"),
            ({"part": "PH_pine_tree", "degrees": "a lot", "periodS": 3}, "must be numbers"),
            ({"part": 7, "degrees": 15, "periodS": 3}, "name of a part"),
            ("bell", "must be an object"),
        ):
            with self.subTest(swing=swing):
                with self.assertRaises(service.ApiError) as caught:
                    self.editor.set_prop_swing("pine_tree", swing)
                self.assertEqual((400, "bad_swing"), (caught.exception.status, caught.exception.code))
                self.assertIn(fragment, caught.exception.message)
        self.assertNotIn("swing", self.entry("pine_tree"))

    def test_a_swing_the_model_lacks_is_an_error_and_fails_the_check(self):
        # A hand-edited catalog, or a replaced model without the part: the app would log prop_swing_missing.
        catalog = self.catalog()
        next(p for p in catalog["props"] if p["id"] == "pine_tree")["swing"] = {"part": "bell", "degrees": 15, "periodS": 3}
        (self.root / config.CATALOG).write_bytes(props.catalog_bytes(catalog))
        pine = next(p for p in self.editor.props()["props"] if p["id"] == "pine_tree")
        self.assertTrue(any("the swing's part bell isn't in the model" in e for e in pine["errors"]), pine["errors"])
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any("bell isn't in the model" in line for line in lines), lines)

    def bundle(self, name="fireflies"):
        """A packed Spatial Editor effect in the app's assets; the editor only looks at its name."""
        (self.root / config.ASSETS_DIR / f"{name}{props.BUNDLE}").write_bytes(b"bundle")

    def test_an_effect_can_be_set_and_cleared(self):
        # A Spatial Editor effect (2026-10-26): written after the entry's other keys, in the catalog's format, and listed.
        self.bundle()
        result = self.editor.set_prop_effect("pine_tree", "fireflies")
        self.assertEqual(
            {"id": "pine_tree", "heightDp": 760, "halfWidthFrac": 0.3, "file": "pine_tree.glb", "ph": "PH_pine_tree.glb", "effect": "fireflies"},
            self.entry("pine_tree"),
        )
        self.assertEqual(props.catalog_bytes(self.catalog()), (self.root / config.CATALOG).read_bytes())
        self.assertEqual(("fireflies", []), (result["prop"]["effect"], result["prop"]["errors"]))
        self.assertEqual((["fireflies"], "^[a-z][a-z0-9_]*$"), (result["props"]["effects"], result["props"]["limits"]["effectPattern"]))
        self.assertFalse([line for line in self.editor.check()[1] if "effect" in line])
        result = self.editor.set_prop_effect("pine_tree", None)
        self.assertNotIn("effect", self.entry("pine_tree"))
        self.assertIsNone(result["prop"]["effect"])

    def test_a_bad_effect_is_refused(self):
        self.bundle()
        for effect, fragment in (("Fireflies", "lower-case"), ("fire flies", "lower-case"), (7, "lower-case"), ("glow", "no assets/glow.bundle")):
            with self.subTest(effect=effect):
                with self.assertRaises(service.ApiError) as caught:
                    self.editor.set_prop_effect("pine_tree", effect)
                self.assertEqual((400, "bad_effect"), (caught.exception.status, caught.exception.code))
                self.assertIn(fragment, caught.exception.message)
        self.assertNotIn("effect", self.entry("pine_tree"))

    def test_an_effect_without_its_bundle_is_an_error_and_fails_the_check(self):
        # A hand-edited catalog, or a deleted bundle: the app would log prop_effect_missing and PropFilesTest fails.
        catalog = self.catalog()
        next(p for p in catalog["props"] if p["id"] == "pine_tree")["effect"] = "glow"
        (self.root / config.CATALOG).write_bytes(props.catalog_bytes(catalog))
        pine = next(p for p in self.editor.props()["props"] if p["id"] == "pine_tree")
        self.assertTrue(any("no assets/glow.bundle" in e for e in pine["errors"]), pine["errors"])
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any("props/pine_tree: the effect glow" in line for line in lines), lines)

    def test_a_display_can_be_set_and_cleared(self):
        # A display (2026-11-09): a bundle named like one of the model's materials, written after the entry's other keys.
        self.bundle("pine_tree_part0")
        result = self.editor.set_prop_display("pine_tree", "pine_tree_part0")
        self.assertEqual(
            {"id": "pine_tree", "heightDp": 760, "halfWidthFrac": 0.3, "file": "pine_tree.glb", "ph": "PH_pine_tree.glb", "display": "pine_tree_part0"},
            self.entry("pine_tree"),
        )
        self.assertEqual(props.catalog_bytes(self.catalog()), (self.root / config.CATALOG).read_bytes())
        self.assertEqual(("pine_tree_part0", []), (result["prop"]["display"], result["prop"]["errors"]))
        self.assertIn("pine_tree_part0", result["prop"]["probe"]["materialNames"])
        self.assertFalse([line for line in self.editor.check()[1] if "display" in line])
        result = self.editor.set_prop_display("pine_tree", "")
        self.assertNotIn("display", self.entry("pine_tree"))
        self.assertIsNone(result["prop"]["display"])

    def test_a_bad_display_is_refused(self):
        self.bundle("pine_tree_part0")
        self.bundle("fireflies")
        cases = (
            ("Pine_Tree_Part0", "lower-case"),
            (7, "lower-case"),
            ("pine_tree_part1", "no assets/pine_tree_part1.bundle"),
            ("fireflies", "no material named fireflies"),
        )
        for display, fragment in cases:
            with self.subTest(display=display):
                with self.assertRaises(service.ApiError) as caught:
                    self.editor.set_prop_display("pine_tree", display)
                self.assertEqual((400, "bad_display"), (caught.exception.status, caught.exception.code))
                self.assertIn(fragment, caught.exception.message)
        self.assertNotIn("display", self.entry("pine_tree"))

    def test_a_display_the_model_lacks_is_an_error_and_fails_the_check(self):
        # A hand-edited catalog: the app would log prop_display_missing and PropFilesTest fails.
        self.bundle("screens")
        catalog = self.catalog()
        next(p for p in catalog["props"] if p["id"] == "pine_tree")["display"] = "screens"
        (self.root / config.CATALOG).write_bytes(props.catalog_bytes(catalog))
        pine = next(p for p in self.editor.props()["props"] if p["id"] == "pine_tree")
        self.assertTrue(any("no material named screens" in e for e in pine["errors"]), pine["errors"])
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any("props/pine_tree: the model has no material named screens" in line for line in lines), lines)

    def test_a_shared_model_stays_with_the_props_that_use_it(self):
        # enchanted_pine_tree (2026-10-26) is pine_tree's model, placeholder and all, with an effect.
        self.bundle()
        catalog = self.catalog()
        catalog["props"].append({"id": "enchanted_pine_tree", "heightDp": 760, "halfWidthFrac": 0.3, "file": "pine_tree.glb", "ph": "PH_pine_tree.glb", "effect": "fireflies"})
        (self.root / config.CATALOG).write_bytes(props.catalog_bytes(catalog))
        record = self.upload(helpers.glb("rock_cluster", scale=3.0))
        self.editor.apply_prop("pine_tree", record["uploadId"], 700)
        # The replaced model is both props', so both widths follow; only pine_tree's height changed.
        width = self.entry("pine_tree")["halfWidthFrac"]
        self.assertNotEqual(0.3, width)
        self.assertEqual((width, 760), (self.entry("enchanted_pine_tree")["halfWidthFrac"], self.entry("enchanted_pine_tree")["heightDp"]))
        listing = {p["id"]: p for p in self.editor.props()["props"]}
        self.assertEqual((["enchanted_pine_tree"], ["pine_tree"]), (listing["pine_tree"]["sharedWith"], listing["enchanted_pine_tree"]["sharedWith"]))
        self.assertEqual(("final", []), (listing["enchanted_pine_tree"]["uses"], listing["enchanted_pine_tree"]["errors"]))
        self.assert_api_error(409, "shared", lambda: self.editor.remove_prop_file("enchanted_pine_tree"))
        self.assert_api_error(409, "shared", lambda: self.editor.remove_prop_file("pine_tree"))
        result = self.editor.delete_prop("enchanted_pine_tree")
        self.assertEqual([], result["trashed"])
        self.assertTrue((self.folder / "pine_tree.glb").is_file() and (self.folder / "PH_pine_tree.glb").is_file())
        self.assertEqual("final", next(p for p in result["props"]["props"] if p["id"] == "pine_tree")["uses"])
        # Alone again, pine_tree can go back to its placeholder.
        self.assertEqual("placeholder", self.editor.remove_prop_file("pine_tree")["prop"]["uses"])

    def test_save_still_works_after_a_prop_change(self):
        content = self.editor.content()
        record = self.upload(helpers.glb("lantern_post"))
        self.editor.apply_prop("lantern_post", record["uploadId"], 760)
        payload = {
            "fingerprint": content["fingerprint"],
            "companionsFile": content["companionsFile"],
            "companionOrigins": [c["id"] for c in content["companionsFile"]["companions"]],
            "stories": content["stories"],
            "deleted": {"stories": [], "companions": []},
        }
        self.assertIn("written", self.editor.save(payload))

    def test_orphans_and_wrong_case_can_be_trashed(self):
        (self.folder / "old_tree.glb").write_bytes(helpers.glb())
        (self.folder / "Pine_Tree.glb").write_bytes(helpers.glb())
        listing = self.editor.props()
        self.assertEqual([f"{config.PROPS_DIR}/old_tree.glb"], listing["orphans"])
        self.assertEqual(["Pine_Tree.glb"], listing["wrongCase"])
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any("Pine_Tree.glb: wrong letter case" in line for line in lines))
        self.editor.trash_orphan(f"{config.PROPS_DIR}/old_tree.glb")
        self.editor.trash_orphan(f"{config.PROPS_DIR}/Pine_Tree.glb")
        self.assertEqual(([], []), (self.editor.props()["orphans"], self.editor.props()["wrongCase"]))


class CatalogMergeTest(unittest.TestCase):
    """tools/gen_placeholder_props.py --catalog keeps what the editor wrote."""

    def setUp(self):
        self.root = helpers.make_root()
        self.path = self.root / config.CATALOG

    def tearDown(self):
        helpers.remove_root(self.root)

    def test_merge_keeps_entries_and_adds_missing_recipes(self):
        catalog = json.loads(self.path.read_text(encoding="utf-8"))
        catalog["props"] = [p for p in catalog["props"] if p["id"] != "oil_barrel"]
        catalog["props"][0].update(heightDp=700, halfWidthFrac=0.42)
        catalog["props"][1].pop("ph")
        catalog["props"][2]["swing"] = {"part": "bell", "degrees": 15, "periodS": 3}
        catalog["props"][2]["effect"] = "fireflies"
        catalog["props"][2]["display"] = "screens"
        catalog["props"].append(props.entry("stone_arch", 500, 0.55))
        self.path.write_bytes(props.catalog_bytes(catalog))
        helpers.placeholders.write_catalog(str(self.path))
        merged = json.loads(self.path.read_text(encoding="utf-8"))
        ids = [p["id"] for p in merged["props"]]
        self.assertEqual("oil_barrel", ids[-1])
        self.assertIn("stone_arch", ids)
        self.assertEqual((700, 0.42), (merged["props"][0]["heightDp"], merged["props"][0]["halfWidthFrac"]))
        # A swing (2026-10-22) and an effect (2026-10-26) the editor wrote survive too.
        self.assertEqual({"part": "bell", "degrees": 15, "periodS": 3}, merged["props"][2]["swing"])
        self.assertEqual("fireflies", merged["props"][2]["effect"])
        self.assertEqual("screens", merged["props"][2]["display"])
        self.assertEqual(f"PH_{merged['props'][1]['id']}.glb", merged["props"][1]["ph"])
        self.assertNotIn("ph", next(p for p in merged["props"] if p["id"] == "stone_arch"))
        self.assertEqual(props.catalog_bytes(merged), self.path.read_bytes())


if __name__ == "__main__":
    unittest.main()
