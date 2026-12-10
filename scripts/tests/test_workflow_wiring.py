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
        self.assertEqual(ci["ref"], "${{ github.sha }}")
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
        checks = (WF / "android-checks.yml").read_text(encoding="utf-8")
        self.assertIn("aarch64-linux-android,x86_64-linux-android", checks)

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

    def test_frb_codegen_binary_is_cached_by_version(self):
        doc = load(WF / "android-checks.yml")
        cache = next(s for s in doc["jobs"]["checks"]["steps"] if str(s.get("uses", "")).startswith("actions/cache@"))
        self.assertIn("steps.frb.outputs.version", cache["with"]["key"])
        self.assertTrue(re.match(r"^actions/cache@[0-9a-f]{40}$", cache["uses"]))


if __name__ == "__main__":
    unittest.main()
