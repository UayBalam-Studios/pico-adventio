import csv
import io
import re
import unittest

import content_io
import kotlin_facts
import shotlist
from tests import helpers

# Two rows of the studio's v1.4 shot list, which the generated file reproduces byte for byte.
V14_ROOK_RESCUE = (
    "Cinematic film portrait, soft warm key light, shallow depth of field: steady medium shot of a softly lit dark "
    "studio backdrop with drifting dust motes. A scarred stuntman in a padded red racing jacket and fingerless gloves "
    "steps in front of the camera, leaping across the frame and rolling to his feet."
)
V14_NIGHT_EXPRESS_S3A = (
    "Cinematic action film, steady tracking camera, high contrast, warm sodium light: slow first-person push-in of a "
    "speeding passenger train at night on a mountain railway, sparks from the wheels, moonlit cliffs. A red brake "
    "cord dangles loose as a broken bridge appears ahead in the headlight."
)


class ShotlistTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.facts = kotlin_facts.load(helpers.REPO)
        snap = content_io.Repo(helpers.REPO).load()
        cls.genres = snap.genres
        content = helpers.FIXTURES / "content"
        cls.companions = helpers.load_json(content / "companions.json")["companions"]
        cls.stories = [helpers.load_json(p) for p in sorted((content / "stories").glob("*.json"))]
        cls.rows = shotlist.rows_for(cls.companions, cls.stories, cls.genres, cls.facts)
        cls.by_id = {row.clip_id: row for row in cls.rows}

    def test_prd_self_test_brief(self):
        brief = self.by_id[shotlist.SELF_TEST_CLIP].brief
        self.assertEqual(shotlist.SELF_TEST_BRIEF, brief)
        self.assertEqual(338, len(brief))

    def test_reproduces_v14_rows(self):
        self.assertEqual(V14_ROOK_RESCUE, self.by_id["companions/rook/rescue"].brief)
        row = self.by_id["action-night-express/s3-a"]
        self.assertEqual(V14_NIGHT_EXPRESS_S3A, row.brief)
        self.assertEqual(["action-night-express/s3-a", "app/src/main/assets/video/action-night-express/s3-a.mp4",
                          "app/src/main/assets/video/action-night-express/s3-a.jpg", "DANGER", "no", "4", V14_NIGHT_EXPRESS_S3A],
                         row.csv_fields())

    def test_row_order_and_count(self):
        ids = [row.clip_id for row in self.rows]
        self.assertEqual(89, len(ids))
        self.assertEqual(["companions/aldric/presentation", "companions/rook/presentation", "companions/rook/rescue"], ids[:3])
        grove = [i.split("/")[1] for i in ids if i.startswith("fantasy-sunlit-grove/")]
        self.assertEqual(["intro", "s1", "s1-a", "s1-b", "s1-c", "s2", "s2-a", "s2-b", "s2-c", "s3", "s3-a", "s3-b", "s3-c", "epilogue"], grove)
        self.assertEqual(347, max(len(row.brief) for row in self.rows))

    def test_csv_bytes_use_crlf_and_minimal_quoting(self):
        data = shotlist.csv_bytes(self.rows)
        self.assertTrue(data.startswith(b"clip_id,file,thumbnail,beat,loop,target_s,brief\r\n"))
        self.assertEqual(90, data.count(b"\r\n"))
        parsed = list(csv.reader(io.StringIO(data.decode("utf-8"), newline="")))
        self.assertEqual(V14_ROOK_RESCUE, parsed[3][6])

    def test_capitalizes_only_the_first_letter(self):
        self.assertTrue(shotlist.compose("S", "cam", "anchor", "a ROVER drives").endswith("A ROVER drives."))

    def test_deny_list_matches_whole_words_only(self):
        self.assertEqual(["dead"], shotlist.denied_words("A dead end"))
        self.assertEqual(["shot"], shotlist.denied_words("one more Shot"))
        self.assertEqual([], shotlist.denied_words("a snapshot of painted hills"))
        self.assertEqual(["dead body"], shotlist.denied_words("a Dead body"))

    def test_deny_list_equals_the_prd(self):
        prd = (helpers.REPO / "docs" / "PRD.md").read_text(encoding="utf-8")
        line = re.search(r"case-insensitive match of the deny-list: (.*?)\.\n", prd).group(1)
        self.assertEqual(line.split(", "), shotlist.DENY_LIST)


if __name__ == "__main__":
    unittest.main()
