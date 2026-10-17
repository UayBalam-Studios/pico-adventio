"""The Art tab's operations over a temporary root: portraits and genre images, checks, trash, and Save."""
import io
import unittest

import config
import service
from tests import helpers


class ArtTest(unittest.TestCase):
    def setUp(self):
        self.root = helpers.make_root()
        self.editor = service.Editor(self.root, stills_runner=helpers.FakeStills())
        self.companions = self.root / config.ART_DIR / "companions"
        self.genres = self.root / config.ART_DIR / "genres"

    def tearDown(self):
        helpers.remove_root(self.root)

    def upload(self, data, name="art.png"):
        return self.editor.upload(io.BytesIO(data), len(data), name)

    def slot(self, listing, kind, art_id):
        return next(s for s in listing["slots"] if s["kind"] == kind and s["id"] == art_id)

    def assert_api_error(self, status, code, call):
        with self.assertRaises(service.ApiError) as caught:
            call()
        self.assertEqual((status, code), (caught.exception.status, caught.exception.code), caught.exception.message)

    def test_listing_has_a_slot_per_companion_and_genre(self):
        listing = self.editor.art()
        self.assertEqual(["aldric", "rook", "mara"], [s["id"] for s in listing["slots"] if s["kind"] == "companion"])
        self.assertEqual(3, sum(1 for s in listing["slots"] if s["kind"] == "genre"))
        self.assertTrue(all(s["file"] is None for s in listing["slots"]))
        self.assertEqual({"companion": 1024, "genre": 600}, listing["max"])

    def test_apply_and_replace_a_portrait(self):
        record = self.upload(helpers.png(1024, 1024))
        self.assertEqual(("png", {"width": 1024, "height": 1024, "complete": True}), (record["kind"], record["image"]))
        result = self.editor.apply_art("companion", "aldric", record["uploadId"])
        self.assertTrue((self.companions / "aldric.png").is_file())
        self.assertEqual(1024, self.slot(result["art"], "companion", "aldric")["file"]["width"])
        second = self.upload(helpers.png(800, 800))
        result = self.editor.apply_art("companion", "aldric", second["uploadId"])
        self.assertEqual(1, len(result["trashed"]))
        self.assertEqual(800, self.slot(result["art"], "companion", "aldric")["file"]["width"])

    def test_genre_images_have_their_own_limit(self):
        record = self.upload(helpers.png(1024, 1024))
        self.assert_api_error(400, "bad_image", lambda: self.editor.apply_art("genre", "FANTASY", record["uploadId"]))
        small = self.upload(helpers.png(600, 600))
        self.editor.apply_art("genre", "FANTASY", small["uploadId"])
        self.assertTrue((self.genres / "FANTASY.png").is_file())

    def test_non_square_cut_short_or_unknown_ids_are_refused(self):
        wide = self.upload(helpers.png(1024, 512))
        self.assert_api_error(400, "bad_image", lambda: self.editor.apply_art("companion", "rook", wide["uploadId"]))
        cut = self.upload(helpers.png(512, 512, complete=False))
        self.assert_api_error(400, "bad_image", lambda: self.editor.apply_art("companion", "rook", cut["uploadId"]))
        ok = self.upload(helpers.png())
        self.assert_api_error(404, "unknown_id", lambda: self.editor.apply_art("companion", "nobody", ok["uploadId"]))
        self.assert_api_error(400, "bad_kind", lambda: self.editor.apply_art("story", "rook", ok["uploadId"]))
        jpeg = self.upload(helpers.jpeg(), "art.jpg")
        self.assert_api_error(400, "bad_upload", lambda: self.editor.apply_art("companion", "rook", jpeg["uploadId"]))

    def test_remove_moves_the_image_to_the_trash(self):
        record = self.upload(helpers.png())
        self.editor.apply_art("companion", "mara", record["uploadId"])
        result = self.editor.remove_art("companion", "mara")
        self.assertFalse((self.companions / "mara.png").exists())
        self.assertEqual(1, len(result["trashed"]))
        self.assert_api_error(404, "nothing", lambda: self.editor.remove_art("companion", "mara"))

    def test_wrong_case_and_strays_are_reported_and_trashable(self):
        self.companions.mkdir(parents=True)
        (self.companions / "Aldric.png").write_bytes(helpers.png())
        (self.companions / "old.png").write_bytes(helpers.png())
        listing = self.editor.art()
        self.assertEqual([f"{config.ART_DIR}/companions/Aldric.png"], listing["wrongCase"])
        self.assertIn(f"{config.ART_DIR}/companions/old.png", listing["orphans"])
        ok, lines = self.editor.check()
        self.assertFalse(ok)
        self.assertTrue(any("Aldric.png: wrong letter case" in line for line in lines))
        for path in listing["orphans"]:
            self.editor.trash_orphan(path)
        self.assertEqual([], self.editor.art()["orphans"])

    def test_a_bad_file_dropped_in_by_hand_fails_the_check(self):
        self.genres.mkdir(parents=True)
        (self.genres / "SCIFI.png").write_bytes(b"not a png")
        listing = self.editor.art()
        self.assertEqual(["not a PNG: the app won't draw it"], self.slot(listing, "genre", "SCIFI")["problems"])
        ok, _ = self.editor.check()
        self.assertFalse(ok)

    def test_deleting_a_companion_trashes_its_portrait_on_save(self):
        record = self.upload(helpers.png())
        self.editor.apply_art("companion", "mara", record["uploadId"])
        content = self.editor.content()
        companions = content["companionsFile"]
        companions["companions"] = [c for c in companions["companions"] if c["id"] != "mara"]
        payload = {
            "fingerprint": content["fingerprint"],
            "companionsFile": companions,
            "companionOrigins": [c["id"] for c in companions["companions"]],
            "stories": content["stories"],
            "deleted": {"stories": [], "companions": ["mara"]},
        }
        result = self.editor.save(payload)
        self.assertFalse((self.companions / "mara.png").exists())
        self.assertTrue(any(path.endswith("mara.png") for path in result["trashed"]))


if __name__ == "__main__":
    unittest.main()
