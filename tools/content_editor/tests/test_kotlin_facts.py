import unittest

import config
import kotlin_facts
from tests import helpers


class KotlinFactsTest(unittest.TestCase):
    def test_reads_the_real_sources(self):
        facts = kotlin_facts.load(helpers.REPO)
        self.assertEqual(40, facts.story_limits["title"])
        self.assertEqual(300, facts.story_limits["scene.situation"])
        self.assertEqual(24, facts.companion_limits["name"])
        self.assertEqual((3, 3, 6), (facts.scenes_per_story, facts.options_per_scene, facts.max_props))
        self.assertEqual(["s1", "s2", "s3"], facts.scene_ids)
        self.assertEqual(["s2-a", "s2-b", "s2-c"], facts.option_ids("s2"))
        self.assertEqual(["LEFT_FLANK", "RIGHT_FLANK", "LEFT_OUTER", "RIGHT_OUTER", "LEFT_FRONT", "RIGHT_FRONT"], facts.slots)
        self.assertEqual(["REVEAL", "GUARD", "GAMBLE"], facts.kinds)
        self.assertTrue(facts.rescues("GUARD") and facts.rescues("GAMBLE") and not facts.rescues("REVEAL"))
        self.assertIn("video/fantasy-sunlit-grove/s1-a.mov", facts.probe_paths)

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
