"""Static wiring checks on the real workflows/actions: facts that were wrong once and must stay right."""
import re
import unittest
from pathlib import Path

import helpers  # noqa: F401

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
WF = ROOT / ".github" / "workflows"
ACT = ROOT / ".github" / "actions"


def load(path: Path) -> dict:
    return yaml.safe_load(path.read_text(encoding="utf-8"))


@unittest.skipIf(yaml is None, "BLOCKED: PyYAML missing")
class TestWiring(unittest.TestCase):
    def test_manifest_commit_is_the_built_ref_not_the_event_sha(self):
        action = load(ACT / "build-apk" / "action.yml")
        step = next(s for s in action["runs"]["steps"] if s.get("name", "").startswith("Write release manifest"))
        self.assertEqual(step["env"]["COMMIT"], "${{ inputs.commit }}")
        self.assertIn('--commit "$COMMIT"', step["run"])
        self.assertTrue(action["inputs"]["commit"]["required"])

    def test_package_workflow_passes_ref_as_commit_in_both_jobs(self):
        doc = load(WF / "android-package.yml")
        for job in ("package-signed", "package-unsigned"):
            build = next(s for s in doc["jobs"][job]["steps"] if s.get("id") == "build")
            self.assertEqual(build["with"]["commit"], "${{ inputs.ref }}", job)
            co = next(s for s in doc["jobs"][job]["steps"] if str(s.get("uses", "")).startswith("actions/checkout"))
            self.assertEqual(co["with"]["ref"], "${{ inputs.ref }}", job)

    def test_callers_build_the_sha_they_decided_on(self):
        ci = load(WF / "ci.yml")["jobs"]["android-package"]["with"]
        self.assertEqual(ci["ref"], "${{ needs.mode.outputs.sha }}")
        rel = load(WF / "release.yml")["jobs"]["package"]["with"]
        self.assertEqual(rel["ref"], "${{ needs.decide.outputs.sha }}")

    def test_signing_secrets_only_in_the_steps_that_need_them(self):
        pkg = load(WF / "android-package.yml")["jobs"]["package-signed"]
        self.assertNotIn("env", pkg)
        action = load(ACT / "build-apk" / "action.yml")
        holders = {s["name"]: set(s.get("env", {})) for s in action["runs"]["steps"]}
        for name, env in holders.items():
            if "ANDROID_KEYSTORE_BASE64" in env:
                self.assertTrue(name.startswith(("Check signing", "Materialize")), name)
        signed = next(e for n, e in holders.items() if n.startswith("Build release APK (signed)"))
        self.assertNotIn("ANDROID_KEYSTORE_BASE64", signed)
        self.assertTrue({"ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD"} <= signed)
        unsigned = next(e for n, e in holders.items() if n.startswith("Build release APK (unsigned"))
        self.assertFalse(any(k.startswith("ANDROID_KEY") for k in unsigned))

    def test_app_private_key_only_in_token_step(self):
        for name in ("ci.yml", "release-prepare.yml"):
            doc = load(WF / name)
            for jid, job in doc["jobs"].items():
                self.assertNotIn("WALLHUB_APP_PRIVATE_KEY", str(job.get("env", {})), (name, jid))
                for step in job.get("steps", []):
                    for val in (step.get("env") or {}).values():  # only a boolean presence test is tolerated
                        if "WALLHUB_APP_PRIVATE_KEY" in str(val):
                            self.assertRegex(str(val), r"WALLHUB_APP_PRIVATE_KEY != ''", (name, step))
                    if "WALLHUB_APP_PRIVATE_KEY" in str(step.get("with", {})):
                        self.assertTrue(str(step.get("uses", "")).startswith("actions/create-github-app-token@"), (name, step))

    def test_no_armv7_and_rust_targets_match_abis(self):
        for p in list(WF.glob("*.yml")) + list(ACT.glob("**/action.yml")) + [ROOT / "scripts/ci/build_apk.sh"]:
            self.assertNotRegex(p.read_text(encoding="utf-8"), r"armv7|armeabi|android-arm\b", p.name)
        action = load(ACT / "build-apk" / "action.yml")
        self.assertEqual(action["inputs"]["abis"]["default"], "arm64-v8a,x86_64")
        toolchain = next(s for s in action["runs"]["steps"] if s.get("id") == "toolchain")
        self.assertEqual(toolchain["with"]["rust-targets"], "aarch64-linux-android,x86_64-linux-android")

    def test_smoke_report_name_includes_run_attempt(self):
        text = (WF / "android-smoke.yml").read_text(encoding="utf-8")
        self.assertRegex(text, r"smoke-report-\$\{\{ inputs\.ref \}\}-\$\{\{ github\.run_attempt \}\}")

    def test_release_pins_the_bootstrap_root_and_checks_candidate_ancestry(self):
        text = (WF / "release.yml").read_text(encoding="utf-8")
        self.assertNotIn("--allow-root ", text)
        self.assertRegex(text, r"--allow-root-sha [0-9a-f]{40}")
        self.assertIn("--candidate-ref origin/candidate", text)

    def test_release_skips_rebuild_only_when_adopting(self):
        doc = load(WF / "release.yml")["jobs"]
        self.assertIn("adopt != 'true'", doc["package"]["if"])
        self.assertIn("always()", doc["publish"]["if"])
        self.assertIn("adopt == 'true'", doc["publish"]["if"])
        self.assertIn("needs.smoke.result == 'success'", doc["publish"]["if"])

    def test_kotlin_scope_sets_up_java_android_and_gradle_cache(self):
        doc = load(WF / "android-checks.yml")
        step = next(s for s in doc["jobs"]["checks"]["steps"] if str(s.get("uses", "")).endswith("setup-toolchain"))
        self.assertEqual(step["with"]["java"], "true")
        self.assertIn("inputs.scope == 'kotlin'", step["with"]["android"])
        self.assertIn("inputs.scope == 'kotlin'", step["with"]["gradle-cache"])

    # -- local-first CI (docs/release/ci-cost-audit.md) ----------------------------------------------------------
    def test_ci_runs_the_battery_once_per_change_and_never_on_drafts(self):
        doc = load(WF / "ci.yml")
        trig = doc.get("on", doc.get(True))
        self.assertEqual(trig["push"]["branches"], ["candidate"])
        self.assertEqual(trig["pull_request"]["branches"], ["candidate"])
        self.assertEqual(trig["pull_request"]["types"], ["opened", "synchronize", "reopened", "ready_for_review"])
        self.assertIn("draft", doc["jobs"]["mode"]["if"])
        self.assertEqual(doc["concurrency"]["cancel-in-progress"], "${{ github.event_name == 'pull_request' }}")
        gate = doc["jobs"]["gate"]
        self.assertEqual(gate["name"], "Candidate gate")
        self.assertEqual(gate["if"], "always()")
        self.assertEqual(gate["env"] if "env" in gate else gate["steps"][-1]["env"]["DRAFT"],
                         "${{ github.event.pull_request.draft }}")

    def test_every_heavy_job_is_skippable_only_through_the_provenance_outputs(self):
        jobs = load(WF / "ci.yml")["jobs"]
        for job in ("infra-checks", "kotlin-checks", "rust-checks", "android-package", "android-smoke"):
            self.assertIn("needs.mode.outputs.reuse != 'true'", jobs[job]["if"], job)
        for job in ("kotlin-checks", "rust-checks", "android-package", "android-smoke"):
            self.assertIn("needs.mode.outputs.scope != 'docs'", jobs[job]["if"], job)
        self.assertNotIn("needs.mode.outputs.scope", jobs["infra-checks"]["if"])  # infra runs for docs-only changes
        needs = set(jobs["gate"]["needs"])
        self.assertEqual(needs, {"mode", "infra-checks", "kotlin-checks", "rust-checks", "android-package", "android-smoke"})

    def test_pull_requests_are_validated_at_their_head_commit(self):
        jobs = load(WF / "ci.yml")["jobs"]
        co = next(s for s in jobs["mode"]["steps"] if str(s.get("uses", "")).startswith("actions/checkout"))
        self.assertEqual(co["with"]["ref"], "${{ github.event.pull_request.head.sha || github.sha }}")
        for job in ("infra-checks",):
            co = next(s for s in jobs[job]["steps"] if str(s.get("uses", "")).startswith("actions/checkout"))
            self.assertEqual(co["with"]["ref"], "${{ needs.mode.outputs.sha }}")
        for job in ("kotlin-checks", "rust-checks", "android-package", "android-smoke"):
            self.assertEqual(jobs[job]["with"]["ref"], "${{ needs.mode.outputs.sha }}")

    def test_signed_candidate_build_only_on_the_push_safety_net_and_smoke_shares_the_artifact(self):
        jobs = load(WF / "ci.yml")["jobs"]
        self.assertEqual(jobs["android-package"]["with"]["signing"], "${{ github.event_name == 'push' }}")
        self.assertEqual(jobs["android-package"]["with"]["artifact-name"], jobs["android-smoke"]["with"]["artifact-name"])
        self.assertIn("android-package", jobs["android-smoke"]["needs"])
        self.assertTrue(jobs["android-package"]["with"]["lint"])
        self.assertNotIn("android-lint", jobs)

    def test_promotion_reruns_infra_only_when_the_tree_differs(self):
        jobs = load(WF / "promotion.yml")["jobs"]
        self.assertEqual(jobs["infra-checks"]["if"], "needs.mode.outputs.tree_identical != 'true'")
        self.assertEqual(jobs["gate"]["name"], "Promotion gate")
        self.assertEqual(set(jobs["gate"]["needs"]), {"mode", "infra-checks", "policy"})

    def test_no_workflow_listens_to_tags_releases_or_creation(self):
        for p in WF.glob("*.yml"):
            doc = load(p)
            trig = doc.get("on", doc.get(True))
            events = set(trig) if isinstance(trig, dict) else set(trig if isinstance(trig, list) else [trig])
            self.assertFalse(events & {"create", "release", "push_tags", "registry_package"}, p.name)
            push = trig.get("push") if isinstance(trig, dict) else None
            if isinstance(push, dict):
                self.assertNotIn("tags", push, p.name)
                self.assertNotIn("tags-ignore", push, p.name)

    def test_one_workflow_per_event_and_branch(self):
        """A given push/PR never starts two workflows that do the same work for the same commit."""
        seen: dict = {}
        for p in WF.glob("*.yml"):
            doc = load(p)
            trig = doc.get("on", doc.get(True))
            if not isinstance(trig, dict):
                continue
            for event in ("push", "pull_request"):
                for branch in (trig.get(event) or {}).get("branches", []):
                    key = (event, branch)
                    self.assertNotIn(key, seen, f"{p.name} and {seen.get(key)} both run on {key}")
                    seen[key] = p.name
        self.assertEqual(seen, {("push", "candidate"): "ci.yml", ("pull_request", "candidate"): "ci.yml",
                                ("pull_request", "main"): "promotion.yml", ("push", "main"): "release.yml"})

    def test_build_action_validates_the_wrapper_lints_on_request_and_never_signs_with_lint(self):
        action = load(ACT / "build-apk" / "action.yml")
        names = [s.get("name", "") for s in action["runs"]["steps"]]
        self.assertIn("Validate Gradle wrapper", names)
        lint = next(s for s in action["runs"]["steps"] if s.get("name", "").startswith("Android lint"))
        self.assertEqual(lint["if"], "inputs.lint == 'true'")
        self.assertEqual(action["inputs"]["lint"]["default"], "false")
        release = load(WF / "release.yml")["jobs"]["package"]["with"]
        self.assertNotIn("lint", release)

    def test_actions_caches_are_pinned_and_gradle_cache_is_opt_in(self):
        action = load(ACT / "setup-toolchain" / "action.yml")
        self.assertEqual(action["inputs"]["gradle-cache"]["default"], "false")
        for step in action["runs"]["steps"]:
            if "cache" in step.get("name", "").lower() or "gradle" in step.get("name", "").lower():
                self.assertRegex(step["uses"], r"@[0-9a-f]{40}$")


if __name__ == "__main__":
    unittest.main()
