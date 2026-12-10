import copy
import json
import subprocess
import unittest
from pathlib import Path

import helpers  # noqa: F401
import check_github_settings as cgs

RS_DIR = Path(__file__).resolve().parents[1] / "ci" / "rulesets"
EXPECTED = [json.loads(p.read_text()) for p in sorted(RS_DIR.glob("*.json"))]
REPO = "Bruno0416/wallhub"


def good_world() -> dict:
    w = {
        f"repos/{REPO}": {"allow_auto_merge": True, "allow_merge_commit": True, "allow_squash_merge": True,
                          "allow_rebase_merge": False},
        f"repos/{REPO}/actions/permissions/workflow": {"default_workflow_permissions": "read",
                                                       "can_approve_pull_request_reviews": False},
        f"repos/{REPO}/rulesets?per_page=100": [{"id": i + 1, "name": e["name"]} for i, e in enumerate(EXPECTED)],
    }
    for i, e in enumerate(EXPECTED):
        w[f"repos/{REPO}/rulesets/{i + 1}"] = {**copy.deepcopy(e), "id": i + 1}
    for env in ("automation", "release-signing"):
        w[f"repos/{REPO}/environments/{env}"] = {"deployment_branch_policy": {"protected_branches": False,
                                                                              "custom_branch_policies": True}}
        w[f"repos/{REPO}/environments/{env}/deployment-branch-policies"] = {
            "branch_policies": [{"name": "candidate", "type": "branch"}, {"name": "main", "type": "branch"}]}
    return w


def audit(world: dict):
    calls = []

    def runner(args, stdin=None):
        calls.append(args)
        path = args[args.index("--method") + 2]
        if path not in world:
            return subprocess.CompletedProcess(args, 1, "", "gh: Not Found (HTTP 404)")
        return subprocess.CompletedProcess(args, 0, json.dumps(world[path]), "")

    rows = cgs.audit(cgs.ReadOnlyGh(REPO, runner), EXPECTED)
    return rows, calls


def failures(rows):
    return [r[0] for r in rows if not r[1]]


class TestGithubSettings(unittest.TestCase):
    def test_everything_good_passes_and_only_gets(self):
        rows, calls = audit(good_world())
        self.assertEqual(failures(rows), [])
        self.assertTrue(all(c[c.index("--method") + 1] == "GET" for c in calls))

    def test_auto_merge_off_fails(self):
        w = good_world()
        w[f"repos/{REPO}"]["allow_auto_merge"] = False
        self.assertEqual(failures(audit(w)[0]), ["repo.allow_auto_merge"])

    def test_actions_default_permissions_write_fails(self):
        w = good_world()
        w[f"repos/{REPO}/actions/permissions/workflow"]["default_workflow_permissions"] = "write"
        self.assertIn("actions.default_workflow_permissions", failures(audit(w)[0]))

    def test_environment_with_extra_or_missing_branch_fails(self):
        w = good_world()
        w[f"repos/{REPO}/environments/automation/deployment-branch-policies"]["branch_policies"].append(
            {"name": "feature/*", "type": "branch"})
        self.assertEqual(len(failures(audit(w)[0])), 1)
        w = good_world()
        w[f"repos/{REPO}/environments/release-signing/deployment-branch-policies"]["branch_policies"].pop()
        self.assertEqual(len(failures(audit(w)[0])), 1)

    def test_environment_without_custom_policies_fails(self):
        w = good_world()
        w[f"repos/{REPO}/environments/release-signing"]["deployment_branch_policy"] = None
        self.assertTrue(any("custom branch policies" in f for f in failures(audit(w)[0])))

    def test_missing_environment_fails(self):
        w = good_world()
        del w[f"repos/{REPO}/environments/automation"]
        self.assertEqual(failures(audit(w)[0]), ["environment automation"])

    def test_missing_ruleset_fails(self):
        w = good_world()
        w[f"repos/{REPO}/rulesets?per_page=100"] = w[f"repos/{REPO}/rulesets?per_page=100"][1:]
        self.assertEqual(len(failures(audit(w)[0])), 1)

    def test_ruleset_drift_detected(self):
        w = good_world()
        main_id = next(r["id"] for r in w[f"repos/{REPO}/rulesets?per_page=100"] if r["name"] == "protect-main")
        rs = w[f"repos/{REPO}/rulesets/{main_id}"]
        rs["rules"] = [r for r in rs["rules"] if r["type"] != "required_status_checks"]
        self.assertTrue(any("rules" in f for f in failures(audit(w)[0])))
        w = good_world()
        w[f"repos/{REPO}/rulesets/{main_id}"]["bypass_actors"] = [{"actor_id": 1, "actor_type": "Team"}]
        self.assertTrue(any("bypass" in f for f in failures(audit(w)[0])))
        w = good_world()
        w[f"repos/{REPO}/rulesets/{main_id}"]["enforcement"] = "evaluate"
        self.assertTrue(any("enforcement" in f for f in failures(audit(w)[0])))

    def test_mutating_calls_are_refused(self):
        gh = cgs.ReadOnlyGh(REPO, lambda a, s=None: None)
        for method in ("POST", "PUT", "PATCH", "DELETE"):
            with self.assertRaises(RuntimeError):
                gh.api(method, "repos/{repo}")


if __name__ == "__main__":
    unittest.main()
