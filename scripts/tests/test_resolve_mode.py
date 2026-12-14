import tempfile
import unittest
from pathlib import Path

import helpers  # noqa: F401
import resolve_mode as rm


def tree(mode: str, **have) -> Path:
    """Build a repo skeleton. have: flags for app mode components (default all present when mode=app)."""
    td = tempfile.mkdtemp()
    root = Path(td)
    d = {"gradle": True, "version": True, "cargo": True, "lock": True, "kotlin_tests": True, "rust_tests": True}
    d.update(have)
    version = '\n[android]\nversion_name = "0.1.0"\nversion_code = "1"\n' if d["version"] else "\n[android]\n"
    (root / "project.toml").write_text(f'[project]\nname = "wallhub"\nmode = "{mode}"\n{version}')
    if mode == "app":
        (root / "android/app/src/test").mkdir(parents=True)
        (root / "rust/crates/core/src").mkdir(parents=True)
        if d["gradle"]:
            (root / "android/settings.gradle.kts").write_text("include(\":app\")\n")
            (root / "android/gradlew").write_text("#!/bin/sh\n")
            (root / "android/app/build.gradle.kts").write_text("\n")
        if d["cargo"]:
            (root / "rust/Cargo.toml").write_text("[workspace]\n")
        if d["lock"]:
            (root / "rust/Cargo.lock").write_text("# lock\n")
        if d["kotlin_tests"]:
            (root / "android/app/src/test/ATest.kt").write_text("class ATest\n")
        if d["rust_tests"]:
            (root / "rust/crates/core/src/lib.rs").write_text("#[cfg(test)] mod t { #[test] fn x(){} }\n")
    return root


class TestResolveMode(unittest.TestCase):
    def test_bootstrap_clean(self):
        r = rm.resolve(tree("bootstrap"))
        self.assertTrue(r.valid, r.problems)
        self.assertEqual(r.outputs(), {"mode": "bootstrap", "valid": "true", "kotlin": "not_applicable",
                                       "rust": "not_applicable", "android": "not_applicable", "release_capable": "false"})

    def test_bootstrap_with_app_dir_fails(self):
        root = tree("bootstrap")
        (root / "android").mkdir()
        r = rm.resolve(root)
        self.assertFalse(r.valid)
        self.assertIn("switch mode explicitly", r.problems[0])

    def test_bootstrap_with_rust_dir_fails(self):
        root = tree("bootstrap")
        (root / "rust").mkdir()
        self.assertFalse(rm.resolve(root).valid)

    def test_app_complete(self):
        r = rm.resolve(tree("app"))
        self.assertTrue(r.valid, r.problems)
        o = r.outputs()
        self.assertEqual((o["mode"], o["kotlin"], o["rust"], o["android"], o["release_capable"]),
                         ("app", "applicable", "applicable", "applicable", "true"))

    def test_app_missing_each_component(self):
        for missing in ("gradle", "version", "cargo", "lock", "kotlin_tests", "rust_tests"):
            r = rm.resolve(tree("app", **{missing: False}))
            self.assertFalse(r.valid, missing)
            self.assertEqual(r.outputs()["kotlin"], "not_applicable")  # never silently "applicable" when invalid

    def test_accidental_gradle_deletion_in_app_mode_fails(self):
        root = tree("app")
        (root / "android/settings.gradle.kts").unlink()
        r = rm.resolve(root)
        self.assertFalse(r.valid)
        self.assertEqual(r.outputs()["valid"], "false")
        self.assertEqual(r.outputs()["mode"], "app")  # mode is NOT inferred from the missing file

    def test_bad_project_version(self):
        root = tree("app")
        (root / "project.toml").write_text('[project]\nname = "wallhub"\nmode = "app"\n[android]\nversion_name = "0.1"\nversion_code = "1"\n')
        self.assertFalse(rm.resolve(root).valid)

    def test_mode_regression_app_to_bootstrap(self):
        r = rm.resolve(tree("bootstrap"), base_mode="app")
        self.assertFalse(r.valid)
        self.assertTrue(any("regression" in p for p in r.problems))

    def test_mode_progression_ok(self):
        self.assertTrue(rm.resolve(tree("app"), base_mode="bootstrap").valid)
        self.assertTrue(rm.resolve(tree("app"), base_mode="app").valid)
        self.assertTrue(rm.resolve(tree("bootstrap"), base_mode="bootstrap").valid)

    def test_invalid_mode_and_missing_file_and_bad_toml(self):
        root = Path(tempfile.mkdtemp())
        self.assertFalse(rm.resolve(root).valid)
        (root / "project.toml").write_text('[project]\nmode = "banana"\n')
        self.assertFalse(rm.resolve(root).valid)
        (root / "project.toml").write_text("not = [toml")
        self.assertFalse(rm.resolve(root).valid)

    def test_cli_exit_codes_and_github_output(self):
        import os
        root = tree("bootstrap")
        out = root / "gh_out"
        os.environ["GITHUB_OUTPUT"] = str(out)
        try:
            self.assertEqual(rm.main(["--root", str(root)]), 0)
            self.assertIn("mode=bootstrap", out.read_text())
            (root / "rust").mkdir()
            self.assertEqual(rm.main(["--root", str(root)]), 1)
        finally:
            del os.environ["GITHUB_OUTPUT"]

    def test_real_repo_project_toml_is_valid(self):
        root = Path(__file__).resolve().parents[2]
        r = rm.resolve(root)
        self.assertTrue(r.valid, r.problems)


class TestBaseComparison(unittest.TestCase):
    """Fail-closed base comparison and [paths] protection (real git repositories)."""

    def repo(self, base_toml: str) -> Path:
        import os
        import subprocess
        root = tree("bootstrap")
        env = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@example.invalid", "GIT_COMMITTER_NAME": "t",
               "GIT_COMMITTER_EMAIL": "t@example.invalid", "PATH": os.environ["PATH"], "HOME": str(root)}

        def g(*a):
            subprocess.run(["git", "-C", str(root), "-c", "commit.gpgsign=false", *a], check=True,
                           capture_output=True, text=True, env=env)
        head = (root / "project.toml").read_text()
        (root / "project.toml").write_text(base_toml)
        g("init", "-q", "-b", "main")
        g("add", "project.toml")
        g("commit", "-q", "-m", "base")
        (root / "project.toml").write_text(head)
        return root

    def run_cli(self, root, *args):
        import contextlib
        import io
        with contextlib.redirect_stdout(io.StringIO()):
            return rm.main(["--root", str(root), *args])

    BOOT = '[project]\nname = "wallhub"\nmode = "bootstrap"\n'

    def test_readable_base_passes(self):
        self.assertEqual(self.run_cli(self.repo(self.BOOT), "--base-ref", "main"), 0)

    def test_unreadable_ref_fails_closed(self):
        root = self.repo(self.BOOT)
        self.assertEqual(self.run_cli(root, "--base-ref", "origin/does-not-exist"), 1)

    def test_ref_without_project_toml_fails_unless_allowed(self):
        import subprocess
        root = self.repo(self.BOOT)
        subprocess.run(["git", "-C", str(root), "rm", "-q", "--cached", "project.toml"], check=True)
        subprocess.run(["git", "-C", str(root), "-c", "user.name=t", "-c", "user.email=t@example.invalid",
                        "-c", "commit.gpgsign=false", "commit", "-q", "-m", "drop"], check=True, capture_output=True)
        self.assertEqual(self.run_cli(root, "--base-ref", "HEAD"), 1)
        self.assertEqual(self.run_cli(root, "--base-ref", "HEAD", "--allow-missing-base"), 0)

    def test_multiple_base_refs_all_checked(self):
        root = self.repo(self.BOOT)
        self.assertEqual(self.run_cli(root, "--base-ref", "main", "--base-ref", "HEAD"), 0)
        self.assertEqual(self.run_cli(root, "--base-ref", "main", "--base-ref", "nope"), 1)

    def test_regression_against_any_base_fails(self):
        root = self.repo(self.BOOT.replace("bootstrap", "app"))
        self.assertEqual(self.run_cli(root, "--base-ref", "main"), 1)

    def test_paths_change_in_app_mode_fails(self):
        base = ("app", {**rm.DEFAULT_PATHS})
        root = tree("app")
        (root / "project.toml").write_text('[project]\nname = "wallhub"\nmode = "app"\n[android]\nversion_name = "0.1.0"\nversion_code = "1"\n[paths]\napp = "mobile"\n')
        (root / "mobile").mkdir()
        r = rm.resolve(root, base[0], base[1])
        self.assertFalse(r.valid)
        self.assertTrue(any("paths changed; requires ADR" in p for p in r.problems))

    def test_paths_unchanged_in_app_mode_passes(self):
        r = rm.resolve(tree("app"), "app", {**rm.DEFAULT_PATHS})
        self.assertTrue(r.valid, r.problems)

    def test_flutter_to_native_paths_migration_is_allowed_once(self):
        flutter = {"app": "app", "rust": "rust", "pubspec": "app/pubspec.yaml", "changelog": "CHANGELOG.md"}
        r = rm.resolve(tree("app"), "app", flutter)
        self.assertTrue(r.valid, r.problems)
        # any other change next to it is still rejected
        self.assertFalse(rm.resolve(tree("app"), "app", {**flutter, "rust": "core"}).valid)

    def test_paths_change_allowed_in_bootstrap(self):
        r = rm.resolve(tree("bootstrap"), "bootstrap", {**rm.DEFAULT_PATHS, "app": "elsewhere"})
        self.assertTrue(r.valid, r.problems)

    def test_paths_change_via_git_base_in_app_mode(self):
        app_toml = '[project]\nname = "wallhub"\nmode = "app"\n[android]\nversion_name = "0.1.0"\nversion_code = "1"\n'
        root = self.repo(app_toml)
        shutil_tree = tree("app")
        for sub in ("android", "rust"):
            import shutil
            shutil.copytree(shutil_tree / sub, root / sub)
        (root / "project.toml").write_text(app_toml + '[paths]\nrust = "core"\n')
        self.assertEqual(self.run_cli(root, "--base-ref", "main"), 1)
        (root / "project.toml").write_text(app_toml)
        self.assertEqual(self.run_cli(root, "--base-ref", "main"), 0)


if __name__ == "__main__":
    unittest.main()
