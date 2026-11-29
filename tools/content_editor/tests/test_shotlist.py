import copy
import csv
import io
import re
import unittest

import content_io
import shotlist
from tests import helpers

# A row of the studio's v1.4 shot list, whose brief the generated file reproduces byte for byte (its length column
# says 10 s since the lengths widened on 2026-10-22; v1.4 said 4).
V14_NIGHT_EXPRESS_S3A = (
    "Cinematic action film, steady tracking camera, high contrast, warm sodium light: slow first-person push-in of a "
    "speeding passenger train at night on a mountain railway, sparks from the wheels, moonlit cliffs. A red brake "
    "cord dangles loose as a broken bridge appears ahead in the headlight."
)


class ShotlistTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        snap = content_io.Repo(helpers.REPO).load()
        cls.genres = snap.genres
        content = helpers.FIXTURES / "content"
        cls.stories = [helpers.load_json(p) for p in sorted((content / "stories").glob("*.json"))]
        cls.rows = shotlist.rows_for(cls.stories, cls.genres)
        cls.by_id = {row.clip_id: row for row in cls.rows}

    def test_prd_self_test_brief(self):
        brief = self.by_id[shotlist.SELF_TEST_CLIP].brief
        self.assertEqual(shotlist.SELF_TEST_BRIEF, brief)
        self.assertEqual(338, len(brief))

    def test_reproduces_v14_rows(self):
        row = self.by_id["action-night-express/s3-a"]
        self.assertEqual(V14_NIGHT_EXPRESS_S3A, row.brief)
        self.assertEqual(["action-night-express/s3-a", "app/src/main/assets/video/action-night-express/s3-a.mp4",
                          "app/src/main/assets/video/action-night-express/s3-a.jpg", "DANGER", "no", "10", V14_NIGHT_EXPRESS_S3A],
                         row.csv_fields())

    def test_row_order_and_count(self):
        ids = [row.clip_id for row in self.rows]
        self.assertEqual(84, len(ids))
        # Companions have no clips (descoped 2026-10-19): every row is a story's.
        self.assertEqual({"story"}, {row.owner for row in self.rows})
        self.assertEqual("action-avalanche-run/intro", ids[0])
        grove = [i.split("/")[1] for i in ids if i.startswith("fantasy-sunlit-grove/")]
        self.assertEqual(["intro", "s1", "s1-a", "s1-b", "s1-c", "s2", "s2-a", "s2-b", "s2-c", "s3", "s3-a", "s3-b", "s3-c", "epilogue"], grove)
        self.assertEqual(347, max(len(row.brief) for row in self.rows))

    def test_a_prelude_has_its_row_after_the_intro(self):
        # A story's prelude (2026-11-25): its clip follows the intro's, framed and timed like it.
        story = copy.deepcopy(next(s for s in self.stories if s["id"] == "fantasy-sunlit-grove"))
        story["prelude"] = {"text": "The siege has begun.", "video": "a dragon circles the castle at sunset"}
        rows = shotlist.rows_for([story], self.genres)
        self.assertEqual(["intro", "prelude", "s1"], [row.name for row in rows][:3])
        row = rows[1]
        self.assertEqual(("PRELUDE", "prelude.video"), (row.beat, row.action_path))
        self.assertIn("A dragon circles the castle at sunset.", row.brief)

    def test_a_gate_has_its_rows_after_the_intro(self):
        # A story's gate (2026-11-25): its offer's clip follows the intro's, framed and timed like a scene's, then its loss's
        # clip, framed and timed like a losing choice's.
        story = copy.deepcopy(next(s for s in self.stories if s["id"] == "fantasy-sunlit-grove"))
        story["gate"] = {
            "kind": "GATE",
            "offer": "Bar it!",
            "offerVideo": "running to the open castle gate at dusk",
            "outcome": "The goblins pour in.",
            "video": "the castle gate bursts open at dusk",
        }
        story["prelude"] = {"text": "The siege has begun.", "video": "a dragon circles the castle at sunset"}
        rows = shotlist.rows_for([story], self.genres)
        self.assertEqual(["intro", "gate-offer", "gate", "prelude", "s1"], [row.name for row in rows][:5])
        offer = rows[1]
        # No clip loops since 2026-11-27: the app holds its last frame and fades it to gray.
        self.assertEqual(("SCENARIO", "gate.offerVideo", "fantasy-sunlit-grove/gate-offer", False), (offer.beat, offer.action_path, offer.clip_id, offer.loop))
        self.assertIn("Running to the open castle gate at dusk.", offer.brief)
        row = rows[2]
        self.assertEqual(("DANGER", "gate.video", "fantasy-sunlit-grove/gate"), (row.beat, row.action_path, row.clip_id))
        self.assertIn("The castle gate bursts open at dusk.", row.brief)

    def test_a_breach_has_its_rows_after_its_scenes_options(self):
        # A story's breach (Hold the Gate, 2026-11-27): after the options of the scene it follows, before the next scene, its
        # offer's clip, framed and timed like a scene's, then its loss's, framed and timed like a losing choice's.
        story = copy.deepcopy(next(s for s in self.stories if s["id"] == "fantasy-sunlit-grove"))
        story["breach"] = {
            "kind": "BREACH",
            "after": "s1",
            "offer": "Hold it!",
            "offerVideo": "a battering ram rolls toward the barred castle gate at dusk",
            "outcome": "The gate splinters.",
            "video": "the castle gate splinters under a battering ram at dusk",
        }
        rows = shotlist.rows_for([story], self.genres)
        names = [row.name for row in rows]
        self.assertEqual(["intro", "s1", "s1-a", "s1-b", "s1-c", "breach-offer", "breach", "s2", "s2-a"], names[:9])
        self.assertEqual(16, len(names))
        offer, loss = rows[5], rows[6]
        self.assertEqual(("SCENARIO", "breach.offerVideo", "fantasy-sunlit-grove/breach-offer", False), (offer.beat, offer.action_path, offer.clip_id, offer.loop))
        self.assertEqual("app/src/main/assets/video/fantasy-sunlit-grove/breach-offer.mp4", offer.file)
        self.assertIn("A battering ram rolls toward the barred castle gate at dusk.", offer.brief)
        self.assertEqual(("DANGER", "breach.video", "fantasy-sunlit-grove/breach"), (loss.beat, loss.action_path, loss.clip_id))
        self.assertIn("The castle gate splinters under a battering ram at dusk.", loss.brief)
        # After the last scene, its rows come before the epilogue; for a scene the story doesn't have, too (once each).
        for after in ("s3", "s9", None):
            story["breach"]["after"] = after
            names = [row.name for row in shotlist.rows_for([story], self.genres)]
            self.assertEqual(["s3-c", "breach-offer", "breach", "epilogue"], names[-4:], after)
            self.assertEqual(1, names.count("breach"), after)

    def test_the_consoles_three_rows_follow_its_scenes_choices(self):
        # A story's console game (The Last Word, 2026-11-29): its offer and its cut like a scene's, its win like a safe choice's.
        story = copy.deepcopy(next(s for s in self.stories if s["id"] == "fantasy-sunlit-grove"))
        story["console"] = {
            "kind": "STOPWORD", "after": "s3", "offer": "o", "offerVideo": "a glowing eye opens", "cut": "c",
            "cutVideo": "the camera turns to a red lever", "win": "w", "winVideo": "a red lever slams down", "lose": "s3-a",
        }
        rows = shotlist.rows_for([story], self.genres)
        self.assertEqual(["s3-c", "console-offer", "console-cut", "console-win", "epilogue"], [row.name for row in rows][-5:])
        offer, cut, win = rows[-4:-1]
        self.assertEqual(["SCENARIO", "SCENARIO", "SAFE"], [offer.beat, cut.beat, win.beat])
        self.assertEqual(["console.offerVideo", "console.cutVideo", "console.winVideo"], [offer.action_path, cut.action_path, win.action_path])
        story["console"]["after"] = "s1"
        self.assertEqual(["s1-c", "console-offer", "console-cut", "console-win", "s2"], [row.name for row in shotlist.rows_for([story], self.genres)][4:9])

    def test_a_two_choice_scene_has_one_row_less(self):
        # core's flexible fixture: s1 keeps s1-b (losing) and s1-c, and s2 has two losing cards (2026-10-20).
        flexible = helpers.load_json(helpers.FIXTURES / "variants" / "fantasy-flexible.json")
        rows = shotlist.rows_for([flexible], self.genres)
        self.assertEqual(
            ["intro", "s1", "s1-b", "s1-c", "s2", "s2-a", "s2-b", "s2-c", "s3", "s3-a", "s3-b", "s3-c", "epilogue"],
            [row.name for row in rows],
        )
        beats = {row.name: row.beat for row in rows}
        self.assertEqual(("DANGER", "SAFE", "SAFE", "DANGER", "DANGER"), (beats["s1-b"], beats["s1-c"], beats["s2-a"], beats["s2-b"], beats["s2-c"]))

    def test_csv_bytes_use_crlf_and_minimal_quoting(self):
        data = shotlist.csv_bytes(self.rows)
        self.assertTrue(data.startswith(b"clip_id,file,thumbnail,beat,loop,target_s,brief\r\n"))
        self.assertEqual(85, data.count(b"\r\n"))
        parsed = list(csv.reader(io.StringIO(data.decode("utf-8"), newline="")))
        self.assertEqual(V14_NIGHT_EXPRESS_S3A, parsed[25][6])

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
