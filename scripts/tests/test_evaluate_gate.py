import json
import os
import unittest

import helpers  # noqa: F401
import evaluate_gate as g

SHA = "a" * 40
HEAVY = ("kotlin-checks", "rust-checks", "android-package", "android-smoke")


def needs(mode="bootstrap", **results):
    na = "not_applicable" if mode == "bootstrap" else "applicable"
    base = {
        "mode": {"result": "success", "outputs": {"mode": mode, "valid": "true", "kotlin": na, "rust": na, "android": na}},
        "infra-checks": {"result": "success", "outputs": {}},
    }
    for j in HEAVY:
        base[j] = {"result": "skipped" if mode == "bootstrap" else "success", "outputs": {}}
    for k, v in results.items():
        base[k.replace("_", "-")]["result"] = v
    return base


def reused(**outputs):
    """A push whose tree was proven identical to a validated PR head: every heavy job is skipped."""
    n = needs("app")
    n["mode"]["outputs"].update({"reuse": "true", "reuse_source": SHA, **outputs})
    for j in ("infra-checks", *HEAVY):
        n[j]["result"] = "skipped"
    return n


def docs_scope(**outputs):
    """A pull request that only changes documentation on a green candidate tip: code jobs skipped, infra runs."""
    n = needs("app")
    n["mode"]["outputs"].update({"scope": "docs", "scope_base": SHA, **outputs})
    for j in HEAVY:
        n[j]["result"] = "skipped"
    return n


class TestGate(unittest.TestCase):
    def ok(self, n, event="push"):
        rows, problems = g.evaluate(n, event)
        return not problems

    def test_bootstrap_all_good(self):
        self.assertTrue(self.ok(needs()))

    def test_app_all_good(self):
        self.assertTrue(self.ok(needs("app")))

    def test_skipped_is_failure_in_app_mode(self):
        self.assertFalse(self.ok(needs("app", kotlin_checks="skipped")))

    def test_failure_and_cancelled_always_fail(self):
        for res in ("failure", "cancelled"):
            self.assertFalse(self.ok(needs(infra_checks=res)))
            self.assertFalse(self.ok(needs("app", rust_checks=res)))
            self.assertFalse(self.ok(needs(kotlin_checks=res)))  # even if declared n/a
            n = reused()
            n["android-package"]["result"] = res
            self.assertFalse(self.ok(n))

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

    def test_smoke_skipped_fails_in_app_mode_on_both_events(self):
        n = needs("app", android_smoke="skipped")
        self.assertFalse(self.ok(n, "pull_request"))
        self.assertFalse(self.ok(n, "push"))

    def test_package_skipped_on_pr_still_fails_in_app_mode(self):
        self.assertFalse(self.ok(needs("app", android_package="skipped"), "pull_request"))

    def test_android_lint_is_no_longer_a_gate_dependency(self):
        self.assertNotIn("android-lint", g.RULES)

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

    # -- reuse of a validated PR head on push ---------------------------------------------------
    def test_reuse_passes_on_push_with_evidence(self):
        rows, problems = g.evaluate(reused(), "push")
        self.assertEqual(problems, [])
        self.assertTrue(all(s == g.NA for j, s, _ in rows if j != "mode"))

    def test_reuse_requires_push_event(self):
        self.assertFalse(self.ok(reused(), "pull_request"))

    def test_reuse_requires_a_real_source_sha(self):
        for bad in ("", "main", "a" * 39, "A" * 40):
            self.assertFalse(self.ok(reused(reuse_source=bad)), bad)

    def test_reuse_flag_must_be_exactly_true(self):
        for bad in ("false", "", "True", "1"):
            self.assertFalse(self.ok(reused(reuse=bad)), bad)

    def test_skipped_without_any_evidence_fails_on_push(self):
        n = needs("app")
        for j in ("infra-checks", *HEAVY):
            n[j]["result"] = "skipped"
        self.assertFalse(self.ok(n))

    def test_reuse_does_not_excuse_a_failed_mode_job(self):
        n = reused()
        n["mode"]["result"] = "failure"
        self.assertFalse(self.ok(n))

    # -- docs-only scope on pull requests -----------------------------------------------------
    def test_docs_scope_passes_on_pr_with_infra_green(self):
        rows, problems = g.evaluate(docs_scope(), "pull_request")
        self.assertEqual(problems, [])
        self.assertEqual(dict((j, s) for j, s, _ in rows)["infra-checks"], g.PASS)

    def test_docs_scope_never_skips_infra(self):
        n = docs_scope()
        n["infra-checks"]["result"] = "skipped"
        self.assertFalse(self.ok(n, "pull_request"))
        n["infra-checks"]["result"] = "failure"
        self.assertFalse(self.ok(n, "pull_request"))

    def test_docs_scope_requires_pull_request_event_and_evidence(self):
        self.assertFalse(self.ok(docs_scope(), "push"))
        self.assertFalse(self.ok(docs_scope(scope_base=""), "pull_request"))
        self.assertFalse(self.ok(docs_scope(scope="full"), "pull_request"))

    # -- drafts ---------------------------------------------------------------------------------
    def test_draft_never_passes(self):
        n = needs()  # everything would otherwise be green
        rows, problems = g.evaluate(n, "pull_request", draft=True)
        self.assertTrue(problems)
        self.assertEqual(rows[0][1], g.FAIL)

    def test_draft_with_all_jobs_skipped_fails_with_a_clear_message(self):
        n = {j: {"result": "skipped", "outputs": {}} for j in g.RULES}
        _, problems = g.evaluate(n, "pull_request", draft=True)
        self.assertIn("draft", problems[0])

    # -- promotion profile ----------------------------------------------------------------------
    def promo(self, **mode_out):
        return {"mode": {"result": "success", "outputs": {"valid": "true", **mode_out}},
                "infra-checks": {"result": "success"}, "policy": {"result": "success"}}

    def test_promotion_profile(self):
        ok = self.promo()
        self.assertEqual(g.evaluate(ok, "pull_request", g.PROMOTION_RULES)[1], [])
        for job in ok:
            bad = {k: dict(v) for k, v in ok.items()}
            for res in ("failure", "skipped", "cancelled"):
                bad[job]["result"] = res
                self.assertTrue(g.evaluate(bad, "pull_request", g.PROMOTION_RULES)[1], (job, res))

    def test_promotion_infra_skip_needs_tree_identity(self):
        n = self.promo(tree_identical="true")
        n["infra-checks"]["result"] = "skipped"
        self.assertEqual(g.evaluate(n, "pull_request", g.PROMOTION_RULES)[1], [])
        for bad in ("false", "", "TRUE"):
            n = self.promo(tree_identical=bad)
            n["infra-checks"]["result"] = "skipped"
            self.assertTrue(g.evaluate(n, "pull_request", g.PROMOTION_RULES)[1], bad)

    def test_promotion_tree_identity_never_skips_policy_or_mode(self):
        for job in ("policy", "mode"):
            n = self.promo(tree_identical="true")
            n[job]["result"] = "skipped"
            self.assertTrue(g.evaluate(n, "pull_request", g.PROMOTION_RULES)[1], job)

    def test_cli(self):
        os.environ["NEEDS_JSON"] = json.dumps(needs())
        try:
            self.assertEqual(g.main(["--event", "push"]), 0)
            self.assertEqual(g.main(["--event", "pull_request", "--draft", "true"]), 1)
            self.assertEqual(g.main(["--event", "pull_request", "--draft", "false"]), 0)
            os.environ["NEEDS_JSON"] = json.dumps(needs(infra_checks="failure"))
            self.assertEqual(g.main(["--event", "push"]), 1)
            os.environ["NEEDS_JSON"] = "{"
            self.assertEqual(g.main([]), 1)
        finally:
            del os.environ["NEEDS_JSON"]


if __name__ == "__main__":
    unittest.main()
