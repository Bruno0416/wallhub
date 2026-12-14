"""Tests for scripts/release/review_manifest.py (owner review build manifest)."""
import json
import tempfile
import unittest
from pathlib import Path

import helpers  # noqa: F401
import review_manifest as rm

SHA = "a" * 40
FACTS = {"applicationId": "io.example.app.review", "versionName": "0.1.0-review", "versionCode": "2",
         "abis": ["x86_64", "arm64-v8a"], "certSha256": "b" * 64}


class TestReviewManifest(unittest.TestCase):
    def setUp(self):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        self.dir = Path(td.name)
        (self.dir / "app-review.apk").write_bytes(b"apk-bytes")

    def build(self, **kw):
        args = dict(apk=self.dir / "app-review.apk", facts=FACTS, version="0.1.0-review", version_code=2,
                    application_id="io.example.app.review", commit=SHA, toolchain={"rust": "1.95.0", "gradle": "9.6.1"},
                    built_at="2026-12-10T00:00:00+00:00")
        args.update(kw)
        return rm.build_manifest(**args)

    def test_manifest_content(self):
        m = self.build()
        self.assertEqual(m["signing"], "debug-key review (not distributable)")
        self.assertEqual(m["abis"], ["arm64-v8a", "x86_64"])
        self.assertEqual((m["version"], m["versionCode"], m["applicationId"]), ("0.1.0-review", 2, "io.example.app.review"))
        self.assertEqual(m["apk"]["size"], len(b"apk-bytes"))
        self.assertEqual(len(m["apk"]["sha256"]), 64)
        self.assertEqual(m["toolchain"], {"gradle": "9.6.1", "rust": "1.95.0"})
        self.assertEqual(m["workingTree"], "clean")

    def test_write_creates_manifest_and_sums_that_match(self):
        m = self.build()
        rm.write(self.dir, m)
        self.assertEqual(json.loads((self.dir / "build-manifest.json").read_text())["apk"]["name"], "app-review.apk")
        self.assertEqual((self.dir / "SHA256SUMS").read_text(), f"{m['apk']['sha256']}  app-review.apk\n")

    def test_rejects_mismatching_facts_and_bad_commit(self):
        for kw in (dict(application_id="io.example.app"), dict(version="0.2.0-review"), dict(version_code=3), dict(commit="abc")):
            with self.assertRaises(ValueError, msg=kw):
                self.build(**kw)
        with self.assertRaises(ValueError):
            self.build(apk=self.dir / "missing.apk")

    def test_cli(self):
        (self.dir / "facts.json").write_text(json.dumps(FACTS))
        rc = rm.main(["write", "--dir", str(self.dir), "--apk", "app-review.apk", "--facts", str(self.dir / "facts.json"),
                      "--version", "0.1.0-review", "--version-code", "2", "--application-id", "io.example.app.review",
                      "--commit", SHA, "--tree-state", "dirty", "--toolchain", "ndk=28.2"])
        self.assertEqual(rc, 0)
        data = json.loads((self.dir / "build-manifest.json").read_text())
        self.assertEqual((data["workingTree"], data["toolchain"]), ("dirty", {"ndk": "28.2"}))


if __name__ == "__main__":
    unittest.main()
