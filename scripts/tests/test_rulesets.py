import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RS = ROOT / "scripts/ci/rulesets"


def load(name):
    return json.loads((RS / name).read_text())


def rule(doc, typ):
    return next((r for r in doc["rules"] if r["type"] == typ), None)


class TestRulesets(unittest.TestCase):
    def test_main_requires_promotion_gate_and_merge_commits(self):
        d = load("main.json")
        self.assertEqual(d["name"], "protect-main")
        self.assertEqual(d["conditions"]["ref_name"]["include"], ["refs/heads/main"])
        self.assertEqual([c["context"] for c in rule(d, "required_status_checks")["parameters"]["required_status_checks"]],
                         ["Promotion gate"])
        self.assertEqual(rule(d, "pull_request")["parameters"]["allowed_merge_methods"], ["merge"])
        self.assertIsNotNone(rule(d, "deletion"))
        self.assertIsNotNone(rule(d, "non_fast_forward"))

    def test_candidate_requires_candidate_gate_and_squash(self):
        d = load("candidate.json")
        self.assertEqual([c["context"] for c in rule(d, "required_status_checks")["parameters"]["required_status_checks"]],
                         ["Candidate gate"])
        self.assertEqual(rule(d, "pull_request")["parameters"]["allowed_merge_methods"], ["squash"])
        self.assertIsNotNone(rule(d, "deletion"))
        self.assertIsNotNone(rule(d, "non_fast_forward"))

    def test_tags_protected_against_update_and_delete(self):
        d = load("tags.json")
        self.assertEqual(d["target"], "tag")
        for t in ("deletion", "update", "non_fast_forward"):
            self.assertIsNotNone(rule(d, t), t)

    def test_no_bypass_actors_and_active(self):
        for f in RS.glob("*.json"):
            d = json.loads(f.read_text())
            self.assertEqual(d["bypass_actors"], [], f.name)
            self.assertEqual(d["enforcement"], "active", f.name)

    def test_gate_names_match_workflow_job_names(self):
        ci = (ROOT / ".github/workflows/ci.yml").read_text()
        promo = (ROOT / ".github/workflows/promotion.yml").read_text()
        self.assertIn("    name: Candidate gate\n", ci)
        self.assertIn("    name: Promotion gate\n", promo)


if __name__ == "__main__":
    unittest.main()
