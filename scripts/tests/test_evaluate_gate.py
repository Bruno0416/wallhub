import copy
import os
import unittest

import helpers  # noqa: F401
import evaluate_gate as g


def needs(mode="bootstrap", **results):
    na = "not_applicable" if mode == "bootstrap" else "applicable"
    base = {
        "mode": {"result": "success", "outputs": {"mode": mode, "valid": "true", "flutter": na, "rust": na, "android": na}},
        "infra-checks": {"result": "success", "outputs": {}},
    }
    for j in ("flutter-checks", "rust-checks", "android-lint", "android-package", "android-smoke"):
        base[j] = {"result": "skipped" if mode == "bootstrap" else "success", "outputs": {}}
    for k, v in results.items():
        base[k.replace("_", "-")]["result"] = v
    return base


class TestGate(unittest.TestCase):
    def ok(self, n, event="push"):
        rows, problems = g.evaluate(n, event)
        return not problems

    def test_bootstrap_all_good(self):
        self.assertTrue(self.ok(needs()))

    def test_app_all_good(self):
        self.assertTrue(self.ok(needs("app")))

    def test_skipped_is_failure_in_app_mode(self):
        self.assertFalse(self.ok(needs("app", flutter_checks="skipped")))

    def test_failure_and_cancelled_always_fail(self):
        for res in ("failure", "cancelled"):
            self.assertFalse(self.ok(needs(infra_checks=res)))
            self.assertFalse(self.ok(needs("app", rust_checks=res)))
            self.assertFalse(self.ok(needs(flutter_checks=res)))  # even if declared n/a

    def test_infra_skipped_fails(self):
        self.assertFalse(self.ok(needs(infra_checks="skipped")))

    def test_mode_failure_fails(self):
        n = needs()
        n["mode"]["result"] = "failure"
        self.assertFalse(self.ok(n))

    def test_invalid_mode_output_fails_even_if_job_succeeded(self):
        n = needs()
        n["mode"]["outputs"]["valid"] = "false"
        self.assertFalse(self.ok(n))

    def test_smoke_skipped_on_pull_request_only(self):
        n = needs("app", android_smoke="skipped")
        self.assertTrue(self.ok(n, "pull_request"))
        self.assertFalse(self.ok(n, "push"))

    def test_package_skipped_on_pr_still_fails_in_app_mode(self):
        self.assertFalse(self.ok(needs("app", android_package="skipped"), "pull_request"))

    def test_missing_dependency_fails(self):
        n = needs()
        del n["infra-checks"]
        self.assertFalse(self.ok(n))

    def test_unregistered_job_must_be_green(self):
        n = needs()
        n["extra"] = {"result": "failure", "outputs": {}}
        self.assertFalse(self.ok(n))
        n["extra"]["result"] = "success"
        self.assertTrue(self.ok(n))

    def test_promotion_profile(self):
        ok = {"mode": {"result": "success", "outputs": {"valid": "true"}}, "infra-checks": {"result": "success"},
              "policy": {"result": "success"}}
        self.assertEqual(g.evaluate(ok, "pull_request", g.PROMOTION_RULES)[1], [])
        for job in ok:
            bad = {k: dict(v) for k, v in ok.items()}
            for res in ("failure", "skipped", "cancelled"):
                bad[job]["result"] = res
                self.assertTrue(g.evaluate(bad, "pull_request", g.PROMOTION_RULES)[1], (job, res))

    def test_cli(self):
        import json
        os.environ["NEEDS_JSON"] = json.dumps(needs())
        try:
            self.assertEqual(g.main(["--event", "push"]), 0)
            os.environ["NEEDS_JSON"] = json.dumps(needs(infra_checks="failure"))
            self.assertEqual(g.main(["--event", "push"]), 1)
            os.environ["NEEDS_JSON"] = "{"
            self.assertEqual(g.main([]), 1)
        finally:
            del os.environ["NEEDS_JSON"]


if __name__ == "__main__":
    unittest.main()
