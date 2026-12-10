import copy
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "dev"))

import gen_dart_tokens as g  # noqa: E402


def repo_tokens() -> dict:
    return json.loads(g.TOKENS.read_text(encoding="utf-8"))


class TestResolve(unittest.TestCase):
    def test_alias_chain(self):
        root = {"a": {"$value": "#112233"}, "b": {"$value": "{a}"}, "c": {"$value": "{b}"}}
        self.assertEqual(g.get(root, "c"), "#112233")

    def test_missing_alias_fails(self):
        root = {"a": {"$value": "{nope.x}"}}
        with self.assertRaises(g.TokenError):
            g.get(root, "a")

    def test_cycle_fails(self):
        root = {"a": {"$value": "{b}"}, "b": {"$value": "{a}"}}
        with self.assertRaises(g.TokenError):
            g.get(root, "a")

    def test_color_literal(self):
        self.assertEqual(g.color_literal("#6649bd", "x"), "Color(0xFF6649BD)")
        self.assertEqual(g.color_literal("#6649BD80", "x"), "Color(0x806649BD)")
        with self.assertRaises(g.TokenError):
            g.color_literal("rgb(1,2,3)", "x")


class TestGenerate(unittest.TestCase):
    def test_repo_tokens_generate_all_roles(self):
        text = g.generate(repo_tokens())
        self.assertTrue(text.startswith(g.HEADER))
        for mode in g.MODES:
            self.assertIn(f"const ColorTokens {mode}ColorTokens", text)
        for role in g.MORPH_ROLES + g.EXTENSION_ROLES:
            self.assertEqual(text.count(f"  {role}: Color("), 2, role)
        self.assertIn("static const String fontFamily = \"Plus Jakarta Sans\";", text)

    def test_missing_mandatory_role_fails(self):
        root = repo_tokens()
        del root["color"]["dark"]["inverseSurface"]
        with self.assertRaisesRegex(g.TokenError, "color.dark.inverseSurface"):
            g.generate(root)

    def test_missing_extension_role_fails(self):
        root = repo_tokens()
        del root["color"]["light"]["extension"]["onImage"]
        with self.assertRaisesRegex(g.TokenError, "onImage"):
            g.generate(root)

    def test_broken_alias_in_role_fails(self):
        root = repo_tokens()
        root["color"]["light"]["primary"]["$value"] = "{palette.primary.41}"
        with self.assertRaisesRegex(g.TokenError, "unresolved alias"):
            g.generate(root)

    def test_value_change_flows_to_output(self):
        root = repo_tokens()
        before = g.generate(root)
        root2 = copy.deepcopy(root)
        root2["palette"]["primary"]["40"]["$value"] = "#010203"
        after = g.generate(root2)
        self.assertNotEqual(before, after)
        self.assertIn("Color(0xFF010203)", after)


class TestCheckMode(unittest.TestCase):
    def test_committed_dart_is_up_to_date(self):
        self.assertEqual(g.main(["--check"]), 0)

    def test_check_detects_drift_and_missing(self):
        with tempfile.TemporaryDirectory() as td:
            out = Path(td) / "x.g.dart"
            self.assertEqual(g.main(["--check", "--output", str(out)]), 1)
            self.assertEqual(g.main(["--output", str(out)]), 0)
            self.assertEqual(g.main(["--check", "--output", str(out)]), 0)
            out.write_text(out.read_text().replace("Color(0xFF6649BD)", "Color(0xFF000000)", 1))
            self.assertEqual(g.main(["--check", "--output", str(out)]), 1)

    def test_broken_tokens_exit_2(self):
        with tempfile.TemporaryDirectory() as td:
            bad = Path(td) / "t.json"
            root = repo_tokens()
            del root["color"]["light"]["primary"]
            bad.write_text(json.dumps(root))
            out = Path(td) / "x.g.dart"
            self.assertEqual(g.main(["--tokens", str(bad), "--output", str(out)]), 2)
            self.assertFalse(out.exists())


if __name__ == "__main__":
    unittest.main()
