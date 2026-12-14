import json
import subprocess
import tempfile
import unittest
from pathlib import Path

import helpers  # noqa: F401  (sets sys.path)
import changelog as cl
import prepare_release as prep
import version as v
from changelog import Commit


class TestSemVer(unittest.TestCase):
    def test_parse_and_str(self):
        s = v.SemVer.parse("1.2.3-rc.1+build.5")
        self.assertEqual((s.major, s.minor, s.patch, s.pre, s.build), (1, 2, 3, ("rc", "1"), "build.5"))
        self.assertEqual(s.release_str(), "1.2.3-rc.1")

    def test_invalid(self):
        for bad in ("1.2", "01.2.3", "1.2.3-", "v1.2.3", "1.2.3.4", "a.b.c", ""):
            with self.assertRaises(ValueError, msg=bad):
                v.SemVer.parse(bad)

    def test_precedence_spec_example(self):
        order = ["1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta", "1.0.0-beta.2",
                 "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0", "1.0.1", "1.1.0", "2.0.0"]
        parsed = [v.SemVer.parse(x) for x in order]
        self.assertEqual(sorted(reversed(parsed)), parsed)
        self.assertEqual(v.latest(order), v.SemVer.parse("2.0.0"))

    def test_build_metadata_ignored(self):
        self.assertEqual(v.SemVer.parse("1.0.0+a"), v.SemVer.parse("1.0.0+b"))

    def test_tags(self):
        self.assertEqual(v.tag_for(v.SemVer.parse("0.1.0")), "v0.1.0")
        self.assertIsNone(v.parse_tag("release-1"))
        self.assertEqual(v.parse_tag("v1.0.0-rc.1").is_prerelease, True)


class TestProjectVersionAndCode(unittest.TestCase):
    TOML = '[project]\nname = "x"\n\n[android]\n# comment\nversion_name = "0.1.0"\nversion_code = "7"\n\n[paths]\napp = "android"\n'

    def test_read(self):
        sv, code = v.parse_project_text(self.TOML)
        self.assertEqual((str(sv), code), ("0.1.0", 7))

    def test_requires_name_and_positive_code(self):
        for bad in ('[android]\nversion_name = "0.1.0"\n', '[android]\nversion_name = "0.1.0"\nversion_code = "0"\n',
                    '[android]\nversion_name = "0.1.0"\nversion_code = "x"\n', "[project]\n",
                    '[android]\nversion_name = "1.0"\nversion_code = "1"\n', "not = [toml"):
            with self.assertRaises(ValueError, msg=bad):
                v.parse_project_text(bad)

    def test_write_roundtrip_touches_only_android_versions(self):
        out = v.write_project_version(self.TOML, v.SemVer.parse("0.2.0"), 8)
        self.assertEqual(out, self.TOML.replace('"0.1.0"', '"0.2.0"').replace('"7"', '"8"'))
        self.assertEqual(v.parse_project_text(out), (v.SemVer.parse("0.2.0"), 8))

    def test_version_code_strictly_increasing(self):
        v.check_version_code(5, [1, 4])
        for bad in (4, 3):
            with self.assertRaises(ValueError):
                v.check_version_code(bad, [1, 4])
        with self.assertRaises(ValueError):
            v.check_version_code(0, [])

    def test_check_bump(self):
        a, b = v.SemVer.parse("0.1.0"), v.SemVer.parse("0.2.0")
        v.check_bump(b, 2, a, 1)
        v.check_bump(a, 1, None, None)
        with self.assertRaises(ValueError):
            v.check_bump(a, 2, a, 1)
        with self.assertRaises(ValueError):
            v.check_bump(b, 1, a, 1)

    def test_artifact_name(self):
        import manifest
        self.assertEqual(manifest.artifact_name("0.1.0"), "wallhub-0.1.0.apk")
        self.assertEqual(manifest.artifact_name("0.1.0", "aab"), "wallhub-0.1.0.aab")


COMMITS = [
    Commit("feat(search): add colour filter (#12)"),
    Commit("fix(downloads): resume after network loss"),
    Commit("perf(core): faster thumbnail decode"),
    Commit("docs: update roadmap"), Commit("ci: pin actions"), Commit("chore: bump"), Commit("test: more"),
    Commit("refactor(core): split module"), Commit("style: format"), Commit("build: deps"),
    Commit("fix(security): redact tokens in logs"),
    Commit("feat!: drop provider X"),
    Commit("refactor: internal", "BREAKING CHANGE: config format changed"),
    Commit("feat(ui): Theme", "Changelog: Changed"),
    Commit("feat: secret experiment", "Changelog: skip"),
    Commit("revert: undo widget"),
    Commit("Merge branch 'x'"), Commit("not conventional"),
]


class TestChangelog(unittest.TestCase):
    def test_classification(self):
        e = cl.collect(COMMITS)
        self.assertIn("Add colour filter", e["Added"])
        self.assertIn("Resume after network loss", e["Fixed"])
        self.assertEqual(e["Performance"], ["Faster thumbnail decode"])
        self.assertEqual(e["Security"], ["Redact tokens in logs"])
        self.assertIn("Theme", e["Changed"])
        self.assertIn("Undo widget", e["Removed"])
        self.assertIn("**BREAKING:** Drop provider X", e["Added"])
        self.assertIn("**BREAKING:** Internal", e["Changed"])
        flat = " ".join(sum(e.values(), []))
        for internal in ("roadmap", "pin actions", "bump", "More", "Split module", "Format", "Deps", "secret experiment"):
            self.assertNotIn(internal, flat)

    def test_generate_section_and_validate(self):
        sec = cl.generate_section("0.2.0", "2026-12-10", COMMITS)
        self.assertTrue(sec.startswith("## [0.2.0] - 2026-12-10\n"))
        self.assertLess(sec.index("### Added"), sec.index("### Changed"))
        self.assertLess(sec.index("### Changed"), sec.index("### Fixed"))
        self.assertLess(sec.index("### Fixed"), sec.index("### Performance"))
        self.assertEqual(cl.validate(f"# C\n\n## [Unreleased]\n\n{sec}", "0.2.0"), [])

    def test_empty_generation_refused(self):
        with self.assertRaises(ValueError):
            cl.generate_section("0.2.0", "2026-12-10", [Commit("docs: x"), Commit("ci: y")])

    def test_unknown_trailer_rejected(self):
        with self.assertRaises(ValueError):
            cl.collect([Commit("feat: x", "Changelog: Bogus")])

    def test_validate_problems(self):
        base = "# C\n\n## [Unreleased]\n\n## [1.0.0] - 2026-01-01\n\n### Added\n\n- x\n"
        self.assertEqual(cl.validate(base, "1.0.0"), [])
        self.assertTrue(cl.validate(base, "1.1.0"))                                  # missing
        self.assertTrue(cl.validate(base + "\n## [1.0.0] - 2026-01-02\n\n- y\n", "1.0.0"))  # duplicate
        self.assertTrue(cl.validate("## [1.0.0] - 2026-01-01\n\n### Added\n\n", "1.0.0"))  # empty
        self.assertTrue(cl.validate("## [1.0.0]\n\n### Added\n\n- x\n", "1.0.0"))           # no date
        self.assertTrue(cl.validate("## [1.0.0] - 2026-01-01\n\n### Bogus\n\n- x\n", "1.0.0"))
        self.assertTrue(cl.validate("## [1.0.0] - 2026-01-01\n\n- a\n\n## [2.0.0] - 2026-02-01\n\n- b\n", "2.0.0"))

    def test_extract_equals_section_body(self):
        text = "# C\n\n## [Unreleased]\n\nNothing.\n\n## [1.0.0] - 2026-01-01\n\n### Added\n\n- x\n\n## [0.9.0] - 2025-12-01\n\n- old\n"
        self.assertEqual(cl.extract(text, "1.0.0"), "### Added\n\n- x\n")
        with self.assertRaises(ValueError):
            cl.extract(text, "2.0.0")

    def test_release_section_moves_unreleased(self):
        text = ("# C\n\n## [Unreleased]\n\n### Added\n\n- Manual entry\n\n## [0.1.0] - 2026-01-01\n\n### Added\n\n- first\n")
        out = cl.release_section(text, "0.2.0", "2026-12-10", [Commit("feat: from commit"), Commit("feat: manual entry")])
        self.assertEqual(cl.validate(out, "0.2.0"), [])
        body = cl.extract(out, "0.2.0")
        self.assertIn("- Manual entry", body)
        self.assertIn("- From commit", body)
        self.assertEqual(body.count("anual entry"), 1)
        self.assertEqual(cl.extract(out, "0.1.0"), "### Added\n\n- first\n")
        self.assertIn("No unreleased changes.", out)
        with self.assertRaises(ValueError):
            cl.release_section(out, "0.2.0", "2026-12-11", COMMITS)

    def test_compare_links(self):
        text = "# C\n\n## [Unreleased]\n\n## [0.2.0] - 2026-02-01\n\n- b\n\n## [0.1.0] - 2026-01-01\n\n- a\n"
        out = cl.update_links(text, "https://github.com/o/r")
        self.assertIn("[Unreleased]: https://github.com/o/r/compare/v0.2.0...HEAD", out)
        self.assertIn("[0.2.0]: https://github.com/o/r/compare/v0.1.0...v0.2.0", out)
        self.assertIn("[0.1.0]: https://github.com/o/r/releases/tag/v0.1.0", out)
        self.assertEqual(cl.validate(out, "0.2.0", "https://github.com/o/r"), [])
        self.assertTrue(cl.validate(text, "0.2.0", "https://github.com/o/r"))
        self.assertEqual(cl.extract(out, "0.1.0"), "- a\n")  # link block not part of notes


class TestPrepareRelease(unittest.TestCase):
    def make(self, mode="app", version="0.1.0+1"):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        root = Path(td.name)
        name, _, code = version.partition("+")
        (root / "project.toml").write_text(f'[project]\nname="wallhub"\nmode="{mode}"\n\n[android]\nversion_name = "{name}"\nversion_code = "{code}"\n')
        (root / "CHANGELOG.md").write_text("# C\n\n## [Unreleased]\n\nNo unreleased changes.\n\n## [0.1.0] - 2026-01-01\n\n### Added\n\n- first\n")
        return root

    def test_refuses_in_bootstrap(self):
        root = self.make("bootstrap")
        with self.assertRaises(ValueError) as cm:
            prep.prepare(root, "0.2.0", "2026-12-10", [Commit("feat: x")], None)
        self.assertIn("only allowed in mode 'app'", str(cm.exception))

    def test_bumps_version_and_code(self):
        root = self.make()
        out = prep.prepare(root, "0.2.0", "2026-12-10", [Commit("feat: new thing")], "v0.1.0")
        self.assertEqual(out, {"version": "0.2.0", "version_code": 2, "tag": "v0.2.0"})
        self.assertIn('version_name = "0.2.0"\nversion_code = "2"', (root / "project.toml").read_text())
        self.assertEqual(cl.validate((root / "CHANGELOG.md").read_text(), "0.2.0"), [])

    def test_rejects_non_increasing_version(self):
        root = self.make()
        for bad in ("0.1.0", "0.0.9"):
            with self.assertRaises(ValueError):
                prep.prepare(root, bad, "2026-12-10", [Commit("feat: x")], "v0.1.0")

    def test_rejects_empty_release_and_leaves_files_untouched(self):
        root = self.make()
        before = (root / "CHANGELOG.md").read_text()
        with self.assertRaises(ValueError):
            prep.prepare(root, "0.2.0", "2026-12-10", [Commit("docs: x")], "v0.1.0")
        self.assertEqual((root / "CHANGELOG.md").read_text(), before)
        self.assertIn('version_code = "1"', (root / "project.toml").read_text())

    def test_git_commits_parser(self):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        r = Path(td.name)
        env = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@example.invalid", "GIT_COMMITTER_NAME": "t",
               "GIT_COMMITTER_EMAIL": "t@example.invalid", "PATH": __import__("os").environ["PATH"], "HOME": td.name}
        run = lambda *a: subprocess.run(["git", "-C", str(r), *a], check=True, capture_output=True, env=env)  # noqa: E731
        run("init", "-q")
        (r / "a").write_text("1")
        run("add", "a")
        run("-c", "commit.gpgsign=false", "commit", "-q", "-m", "feat(x): one", "-m", "Changelog: Security")
        cs = cl.git_commits(r, "HEAD")
        self.assertEqual(len(cs), 1)
        self.assertEqual(cl.classify(cs[0])[0], "Security")


if __name__ == "__main__":
    unittest.main()
