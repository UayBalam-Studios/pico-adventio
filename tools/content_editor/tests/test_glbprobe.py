"""glbprobe: reading a .glb's container, rules, triangles, textures and bounds, and fitting it to 1.0 unit tall."""
import base64
import json
import struct
import unittest

import glbprobe
from tests import helpers


def json_and_bin(data):
    json_len = struct.unpack_from("<I", data, 12)[0]
    return json.loads(data[20 : 20 + json_len]), data[20 + json_len :]


class ProbeTest(unittest.TestCase):
    def test_placeholders_measure_like_their_table(self):
        for prop_id, spec in helpers.placeholders.CATALOG.items():
            with self.subTest(prop_id):
                found = glbprobe.probe_bytes(helpers.glb(prop_id))
                self.assertIsNone(found["error"], found["errors"])
                self.assertAlmostEqual(1.0, found["height"], delta=0.03)
                self.assertTrue(found["exact"])
                self.assertLessEqual(abs(found["halfWidthAsIs"] - spec["halfWidthFrac"]), 0.04 if prop_id == "console_pillar" else 0.02)
                self.assertGreater(found["triangles"], 0)

    def test_pine_tree_fits_as_built(self):
        found = glbprobe.probe_bytes(helpers.glb("pine_tree"))
        self.assertTrue(found["fits"])
        self.assertEqual(0.3, found["halfWidthFrac"])
        self.assertEqual(160, found["triangles"])

    def test_scaled_and_offset_model(self):
        found = glbprobe.probe_bytes(helpers.glb("pine_tree", scale=2.5, translation=(0.4, 0.7, -0.3)))
        self.assertFalse(found["fits"])
        self.assertAlmostEqual(2.5, found["height"], places=4)
        self.assertAlmostEqual(0.7, found["bottom"], places=4)
        self.assertEqual([0.4, -0.3], [round(c, 4) for c in found["center"]])
        # Per unit height, about the bottom center: the same as the placeholder's.
        self.assertEqual(0.3, found["halfWidthFrac"])

    def test_matrix_node(self):
        # Scale 2 and translation (1, 0, 0), column-major.
        matrix = [2, 0, 0, 0, 0, 2, 0, 0, 0, 0, 2, 0, 1, 0, 0, 1]
        found = glbprobe.probe_bytes(helpers.glb("cargo_crate", matrix=matrix))
        self.assertAlmostEqual(2.0, found["height"], places=4)
        self.assertEqual([1.0, 0.0], [round(c, 4) for c in found["center"]])

    def test_rotation_node(self):
        # 90° about Z lays the pine tree on its side: its height becomes its old width.
        half = 2 ** -0.5
        found = glbprobe.probe_bytes(helpers.glb("pine_tree", gltf_edit=lambda g: g["nodes"][-1].update(rotation=[0, 0, half, half], scale=[1, 1, 1], translation=[0, 0, 0])))
        self.assertAlmostEqual(0.6, found["height"], delta=0.01)

    def test_bounds_fall_back_to_accessor_min_max(self):
        def compress(gltf):
            gltf["extensionsUsed"] = ["KHR_draco_mesh_compression"]
            for primitive in gltf["meshes"][0]["primitives"]:
                primitive["extensions"] = {"KHR_draco_mesh_compression": {"bufferView": 0, "attributes": {"POSITION": 0}}}

        found = glbprobe.probe_bytes(helpers.glb("pine_tree", gltf_edit=compress))
        self.assertIsNone(found["error"])
        self.assertFalse(found["exact"])
        # Box corners are farther out than the cones' rims, so the estimate errs large.
        self.assertGreater(found["halfWidthAsIs"], 0.4)

    def test_parts_list_the_named_nodes(self):
        # What a swing can name (2026-10-22): every named node of the scene, in natural order, without the editor's root.
        self.assertEqual(["PH_pine_tree"], glbprobe.probe_bytes(helpers.glb("pine_tree"))["parts"])

        def add_parts(gltf):
            root = gltf["scenes"][0]["nodes"][0]
            for name in ("part_10", "part_2"):
                gltf["nodes"].append({"name": name, "mesh": 0, "translation": [0, 0.5, 0]})
                gltf["nodes"][root]["children"].append(len(gltf["nodes"]) - 1)

        found = glbprobe.probe_bytes(helpers.glb("pine_tree", gltf_edit=add_parts))
        self.assertEqual(["PH_pine_tree", "export_root", "part_2", "part_10"], found["parts"])
        self.assertEqual([], found["warnings"])
        fitted, _ = glbprobe.normalize(helpers.glb("pine_tree", scale=2.0, gltf_edit=add_parts))
        self.assertNotIn(glbprobe.WRAPPER_NAME, glbprobe.probe_bytes(fitted)["parts"])

    def test_material_names_are_listed(self):
        # What a display can name (2026-11-09): the model's named materials, sorted, each once.
        self.assertEqual(["pine_tree_part0", "pine_tree_part1", "pine_tree_part2", "pine_tree_part3"], glbprobe.probe_bytes(helpers.glb("pine_tree"))["materialNames"])
        fitted, _ = glbprobe.normalize(helpers.glb("pine_tree", scale=2.0))
        self.assertIn("pine_tree_part0", glbprobe.probe_bytes(fitted)["materialNames"])

    def test_a_repeated_part_name_warns(self):
        def twins(gltf):
            root = gltf["scenes"][0]["nodes"][0]
            for _ in range(2):
                gltf["nodes"].append({"name": "bell", "mesh": 0})
                gltf["nodes"][root]["children"].append(len(gltf["nodes"]) - 1)

        found = glbprobe.probe_bytes(helpers.glb("pine_tree", gltf_edit=twins))
        self.assertIn("bell", found["parts"])
        self.assertEqual(["several parts are named bell: a swing moves the first one the app finds"], found["warnings"])

    def test_textures_report_their_size(self):
        png = helpers.png(1024, 512)

        def add_image(gltf):
            gltf["images"] = [{"mimeType": "image/png", "uri": "data:image/png;base64," + base64.b64encode(png).decode()}]

        found = glbprobe.probe_bytes(helpers.glb("pine_tree", gltf_edit=add_image))
        self.assertEqual([{"mime": "image/png", "width": 1024, "height": 512}], found["textures"])
        self.assertEqual(1024, found["maxTexture"])


class ErrorTest(unittest.TestCase):
    def assert_error(self, data, text):
        found = glbprobe.probe_bytes(data)
        self.assertIsNotNone(found["error"])
        self.assertIn(text, " ".join(found["errors"]))

    def test_not_a_glb(self):
        self.assert_error(b"GIF89a" + bytes(40), "not a binary glTF")

    def test_truncated(self):
        self.assert_error(helpers.glb()[:-10], "cut short")

    def test_lfs_pointer(self):
        found = glbprobe.probe_bytes(glbprobe.LFS_POINTER + b"\noid sha256:00\nsize 1\n")
        self.assertTrue(found["lfsPointer"])
        self.assertIn("Git LFS pointer", found["error"])

    def test_external_buffer(self):
        self.assert_error(helpers.glb(gltf_edit=lambda g: g["buffers"].append({"uri": "model.bin", "byteLength": 4})), "separate file")

    def test_unsupported_required_extension(self):
        def require(gltf):
            gltf["extensionsUsed"] = gltf["extensionsRequired"] = ["EXT_lights_ies"]

        self.assert_error(helpers.glb(gltf_edit=require), "EXT_lights_ies")

    def test_points(self):
        def points(gltf):
            gltf["meshes"][0]["primitives"][0]["mode"] = 0

        self.assert_error(helpers.glb(gltf_edit=points), "POINTS")

    def test_supported_extension_is_fine_and_unknown_used_warns(self):
        def use(gltf):
            gltf["extensionsUsed"] = ["KHR_materials_unlit", "EXT_lights_ies"]

        found = glbprobe.probe_bytes(helpers.glb(gltf_edit=use))
        self.assertIsNone(found["error"])
        self.assertEqual(["the PICO loader ignores EXT_lights_ies"], found["warnings"])


class NormalizeTest(unittest.TestCase):
    def test_fits_a_model_without_touching_its_binary(self):
        original = helpers.glb("pine_tree", scale=2.5, translation=(0.4, 0.7, -0.3))
        fixed, changed = glbprobe.normalize(original)
        self.assertTrue(changed)
        found = glbprobe.probe_bytes(fixed)
        self.assertTrue(found["fits"], found)
        self.assertAlmostEqual(1.0, found["height"], places=4)
        self.assertAlmostEqual(0.0, found["bottom"], places=4)
        self.assertEqual(0.3, found["halfWidthFrac"])
        self.assertTrue(found["wrapped"])
        self.assertEqual(json_and_bin(original)[1], json_and_bin(fixed)[1])
        gltf = json_and_bin(fixed)[0]
        self.assertEqual(glbprobe.WRAPPER_NAME, gltf["nodes"][gltf["scenes"][0]["nodes"][0]]["name"])

    def test_a_fitting_model_is_left_alone(self):
        original = helpers.glb("pine_tree")
        self.assertEqual((original, False), glbprobe.normalize(original))

    def test_facing_turns_about_the_pivot(self):
        fixed, changed = glbprobe.normalize(helpers.glb("cargo_crate", scale=3.0, translation=(2.0, 0.0, 0.0)), 90)
        self.assertTrue(changed)
        found = glbprobe.probe_bytes(fixed)
        self.assertTrue(found["fits"], found)
        gltf = json_and_bin(fixed)[0]
        wrapper = gltf["nodes"][gltf["scenes"][0]["nodes"][0]]
        self.assertAlmostEqual(2 ** -0.5, wrapper["rotation"][1], places=6)
        # The crate is 1.3 wide and 1.0 deep: turned 90°, its x extent becomes the depth.
        bounds = found["bounds"]
        self.assertAlmostEqual(1.02 / 1.0, bounds["max"][0] - bounds["min"][0], delta=0.01)

    def test_facing_alone_on_a_fitting_model(self):
        fixed, changed = glbprobe.normalize(helpers.glb("pine_tree"), 180)
        self.assertTrue(changed)
        self.assertTrue(glbprobe.probe_bytes(fixed)["fits"])

    def test_bad_input_is_returned_unchanged(self):
        self.assertEqual((b"nope", False), glbprobe.normalize(b"nope"))


if __name__ == "__main__":
    unittest.main()
