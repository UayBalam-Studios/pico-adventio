import unittest

import config
import content_io
from tests import helpers


class ContentIoTest(unittest.TestCase):
    def test_fixture_files_round_trip_byte_for_byte(self):
        for path in sorted((helpers.FIXTURES / "content").rglob("*.json")):
            data = path.read_bytes()
            obj = content_io.loads(data, path.name)
            spec = content_io.COMPANIONS_FILE if path.name == "companions.json" else content_io.STORY if path.parent.name == "stories" else None
            out = content_io.dumps(content_io.normalize(obj, spec) if spec else obj)
            self.assertEqual(data, out, path.name)

    def test_normalize_orders_keys_and_drops_null_optionals(self):
        companion = {
            "ability": {"failLine": None, "name": "N", "kind": "REVEAL", "rescueLine": None},
            "extra": 1,
            "id": "x",
        }
        out = content_io.normalize({"companions": [companion], "version": 1}, content_io.COMPANIONS_FILE)
        self.assertEqual(["version", "companions"], list(out))
        self.assertEqual(["id", "ability", "extra"], list(out["companions"][0]))
        self.assertEqual({"kind": "REVEAL", "name": "N"}, out["companions"][0]["ability"])

    def test_normalize_drops_the_descoped_clip_briefs(self):
        # The companion clips are descoped (2026-10-19): their briefs go on save; other unknown keys stay.
        companion = {
            "id": "x",
            "visual": "a look",
            "equipment": {"name": "E", "visual": "a prop", "note": 2},
            "ability": {"kind": "GUARD", "name": "N", "rescueLine": "R", "videoCue": "a rescue"},
            "extra": 1,
        }
        out = content_io.normalize({"version": 1, "companions": [companion]}, content_io.COMPANIONS_FILE)["companions"][0]
        self.assertEqual(["id", "equipment", "ability", "extra"], list(out))
        self.assertEqual({"name": "E", "note": 2}, out["equipment"])
        self.assertEqual({"kind": "GUARD", "name": "N", "rescueLine": "R"}, out["ability"])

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
