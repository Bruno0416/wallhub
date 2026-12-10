import base64
import json
import os
import shutil
import stat
import subprocess
import tempfile
import unittest
from pathlib import Path

from helpers import CERT, SHA_A, build_assets
import manifest as m
import signing

KEYTOOL = shutil.which("keytool")
JAVA = shutil.which("java")


class TestManifest(unittest.TestCase):
    def setUp(self):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        self.dir = build_assets(Path(td.name) / "out", "0.1.0", SHA_A, code=1)

    def test_generate_contents(self):
        man = json.loads((self.dir / "release-manifest.json").read_text())
        self.assertEqual(man["product"], "wallhub")
        self.assertEqual((man["version"], man["versionCode"], man["tag"]), ("0.1.0", 1, "v0.1.0"))
        self.assertEqual(man["commit"], SHA_A)
        self.assertEqual(man["artifacts"][0]["name"], "wallhub-0.1.0.apk")
        self.assertEqual(man["artifacts"][0]["size"], len(b"APK-DATA"))
        self.assertEqual(man["signingCertSha256"], CERT)
        self.assertNotIn("password", json.dumps(man).lower())

    def test_verify_ok(self):
        self.assertEqual(m.verify_manifest(self.dir, expect_version="0.1.0", expect_commit=SHA_A), [])

    def test_verify_detects_tamper(self):
        (self.dir / "wallhub-0.1.0.apk").write_bytes(b"X")
        problems = m.verify_manifest(self.dir)
        self.assertTrue(any("size mismatch" in p or "sha256 mismatch" in p for p in problems))
        self.assertTrue(any("checksum mismatch" in p for p in problems))

    def test_verify_wrong_expectations(self):
        self.assertTrue(m.verify_manifest(self.dir, expect_version="0.2.0"))
        self.assertTrue(m.verify_manifest(self.dir, expect_commit="c" * 40))

    def test_sums_roundtrip_and_format(self):
        text = (self.dir / "SHA256SUMS").read_text()
        parsed = m.parse_sums(text)
        self.assertEqual(sorted(parsed), ["release-manifest.json", "wallhub-0.1.0.apk"])
        self.assertEqual(m.verify_sums(self.dir), [])
        # sha256sum compatible
        res = subprocess.run(["sha256sum", "-c", "SHA256SUMS"], cwd=self.dir, capture_output=True, text=True)
        self.assertEqual(res.returncode, 0, res.stderr)

    def test_sums_missing_and_malformed(self):
        (self.dir / "wallhub-0.1.0.apk").unlink()
        self.assertTrue(any("missing" in p for p in m.verify_sums(self.dir)))
        (self.dir / "SHA256SUMS").write_text("garbage\n")
        self.assertTrue(m.verify_sums(self.dir))
        (self.dir / "SHA256SUMS").unlink()
        self.assertEqual(m.verify_sums(self.dir), ["SHA256SUMS missing"])

    def test_requires_canonical_apk_name_and_full_sha(self):
        (self.dir / "other.apk").write_bytes(b"1")
        with self.assertRaises(ValueError):
            m.build_manifest(version="0.1.0", version_code=1, commit=SHA_A, application_id="a.b", artifacts=["other.apk"],
                             abis=["arm64-v8a"], cert_sha256=CERT, toolchain={}, out_dir=self.dir)
        with self.assertRaises(ValueError):
            m.build_manifest(version="0.1.0", version_code=1, commit="abc", application_id="a.b",
                             artifacts=["wallhub-0.1.0.apk"], abis=[], cert_sha256=CERT, toolchain={}, out_dir=self.dir)

    def test_cli_verify(self):
        self.assertEqual(m.main(["verify", "--dir", str(self.dir), "--version", "0.1.0"]), 0)
        (self.dir / "wallhub-0.1.0.apk").write_bytes(b"bad")
        self.assertEqual(m.main(["verify", "--dir", str(self.dir)]), 1)


def keystore_env(td: Path, *, alias="release", store_pw="storepw-123", key_pw=None, dn="CN=WallHub Test", kind="PKCS12"):
    """Create a DISPOSABLE keystore with keytool and return (env, path)."""
    key_pw = key_pw or store_pw
    ks = td / f"disposable-{alias}.jks"
    cmd = [KEYTOOL, "-genkeypair", "-alias", alias, "-keyalg", "RSA", "-keysize", "2048", "-validity", "30",
           "-dname", dn, "-keystore", str(ks), "-storetype", kind, "-storepass", store_pw, "-keypass", key_pw]
    subprocess.run(cmd, check=True, capture_output=True)
    env = {"ANDROID_KEYSTORE_BASE64": base64.b64encode(ks.read_bytes()).decode(),
           "ANDROID_KEYSTORE_PASSWORD": store_pw, "ANDROID_KEY_ALIAS": alias, "ANDROID_KEY_PASSWORD": key_pw}
    return env, ks


@unittest.skipUnless(KEYTOOL and JAVA, "BLOCKED: keytool/java not available")
class TestSigning(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls._td = tempfile.TemporaryDirectory()
        cls.tmp = Path(cls._td.name)
        cls.env, cls.ks = keystore_env(cls.tmp)

    @classmethod
    def tearDownClass(cls):
        cls._td.cleanup()

    def test_check_ok(self):
        self.assertGreater(len(signing.check_env(self.env)), 64)

    def test_missing_secrets_named_not_valued(self):
        env = dict(self.env)
        del env["ANDROID_KEY_PASSWORD"]
        env["ANDROID_KEY_ALIAS"] = ""
        with self.assertRaises(signing.SigningError) as cm:
            signing.check_env(env)
        msg = str(cm.exception)
        self.assertIn("ANDROID_KEY_PASSWORD", msg)
        self.assertIn("ANDROID_KEY_ALIAS", msg)
        self.assertNotIn(self.env["ANDROID_KEYSTORE_PASSWORD"], msg)

    def test_bad_base64_and_bad_magic(self):
        for value in ("not base64 !!!", base64.b64encode(b"A" * 100).decode(), base64.b64encode(b"x").decode()):
            with self.assertRaises(signing.SigningError):
                signing.check_env({**self.env, "ANDROID_KEYSTORE_BASE64": value})

    def test_materialize_permissions_and_cert(self):
        d = self.tmp / "runner_temp"
        path, fp = signing.materialize(self.env, d)
        self.assertEqual(stat.S_IMODE(path.stat().st_mode), 0o600)
        self.assertEqual(len(fp), 64)
        out = subprocess.run([KEYTOOL, "-list", "-v", "-keystore", str(path), "-storepass:env", "SP"],
                             env={**os.environ, "SP": self.env["ANDROID_KEYSTORE_PASSWORD"]}, capture_output=True, text=True).stdout
        self.assertIn(":".join(fp[i:i + 2] for i in range(0, 64, 2)).upper(), out)
        self.assertTrue(signing.cleanup(path))
        self.assertFalse(path.exists())
        self.assertFalse(signing.cleanup(path))

    def test_wrong_store_password(self):
        with self.assertRaises(signing.SigningError) as cm:
            signing.materialize({**self.env, "ANDROID_KEYSTORE_PASSWORD": "wrong-pw"}, self.tmp / "t1")
        self.assertIn("ANDROID_KEYSTORE_PASSWORD", str(cm.exception))
        self.assertFalse((self.tmp / "t1" / signing.KEYSTORE_FILE).exists())  # cleaned on failure

    def test_wrong_alias(self):
        with self.assertRaises(signing.SigningError) as cm:
            signing.materialize({**self.env, "ANDROID_KEY_ALIAS": "nope"}, self.tmp / "t2")
        self.assertIn("ANDROID_KEY_ALIAS", str(cm.exception))

    def test_wrong_key_password_jks(self):
        env, _ = keystore_env(self.tmp, alias="k2", store_pw="storepw-456", key_pw="keypw-789", kind="JKS")
        path, fp = signing.materialize(env, self.tmp / "t3")
        signing.cleanup(path)
        with self.assertRaises(signing.SigningError) as cm:
            signing.materialize({**env, "ANDROID_KEY_PASSWORD": "bad-key-pw"}, self.tmp / "t4")
        self.assertIn("ANDROID_KEY_PASSWORD", str(cm.exception))

    def test_cert_pin(self):
        path, fp = signing.materialize(self.env, self.tmp / "t5")
        signing.cleanup(path)
        path, _ = signing.materialize(self.env, self.tmp / "t6", expected_cert=fp.upper())
        signing.cleanup(path)
        with self.assertRaises(signing.SigningError):
            signing.materialize(self.env, self.tmp / "t7", expected_cert="0" * 64)

    def test_secrets_never_in_output(self):
        res = subprocess.run(["python3", str(Path(signing.__file__)), "materialize", "--dir", str(self.tmp / "t8")],
                             env={**os.environ, **self.env}, capture_output=True, text=True)
        self.assertEqual(res.returncode, 0, res.stderr)
        for secret in (self.env["ANDROID_KEYSTORE_PASSWORD"], self.env["ANDROID_KEYSTORE_BASE64"][:40]):
            self.assertNotIn(secret, res.stdout + res.stderr)
        subprocess.run(["python3", str(Path(signing.__file__)), "cleanup", "--dir", str(self.tmp / "t8")], check=True,
                       capture_output=True)
        self.assertFalse((self.tmp / "t8" / signing.KEYSTORE_FILE).exists())


if __name__ == "__main__":
    unittest.main()
