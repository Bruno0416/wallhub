"""verify_apk: pure parser tests always run; the real-tool tests build a minimal APK with aapt2,
align it with zipalign (16 KB), sign it with a DISPOSABLE keystore via apksigner and verify it.
They are skipped (reported BLOCKED) when the Android build-tools or keytool are unavailable."""
import glob
import os
import shutil
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path

import helpers  # noqa: F401
import verify_apk as va

SIGNER_OUT = """Verifies
Verified using v1 scheme (JAR signing): false
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Number of signers: 1
Signer #1 certificate DN: CN=WallHub Test
Signer #1 certificate SHA-256 digest: {fp}
Signer #1 certificate SHA-1 digest: 0000000000000000000000000000000000000000
"""
BADGING = """package: name='io.github.bruno0416.wallhub' versionCode='7' versionName='0.3.0' platformBuildVersionName='15'
sdkVersion:'24'
native-code: 'arm64-v8a' 'x86_64'
"""


class TestElfAlignment(unittest.TestCase):
    """Pure-Python static 16 KB check (equivalent of the LOAD Align column of llvm-readelf -l)."""

    def test_aligned_64_and_32_bit_both_endians(self):
        for cls in (1, 2):
            for enc in (1, 2):
                self.assertEqual(va.elf_load_alignments(make_elf(0x4000, cls, enc, loads=3)), [0x4000] * 3, (cls, enc))
        self.assertEqual(va.elf_load_alignments(make_elf(0x10000)), [0x10000])

    def test_small_alignment_detected(self):
        self.assertEqual(va.elf_load_alignments(make_elf(0x1000)), [0x1000])

    def test_garbage_rejected(self):
        for blob in (b"", b"MZ" + b"\0" * 100, b"\x7fELF" + b"\0" * 100, make_elf()[:70]):
            with self.assertRaises(ValueError):
                va.elf_load_alignments(blob)

    def test_apk_level_check(self):
        with tempfile.TemporaryDirectory() as td:
            def build(name, data):
                p = Path(td) / name
                with zipfile.ZipFile(p, "w") as z:
                    z.writestr("lib/arm64-v8a/libx.so", data)
                    z.writestr("lib/x86_64/liby.so", make_elf(0x4000))
                    z.writestr("assets/not-a-lib.so.txt", b"x")
                return p
            self.assertEqual(va.check_elf_alignment(build("ok.apk", make_elf(0x4000))), [])
            bad = va.check_elf_alignment(build("bad.apk", make_elf(0x1000)))
            self.assertEqual(len(bad), 1)
            self.assertIn("lib/arm64-v8a/libx.so", bad[0])
            self.assertIn("0x1000", bad[0])
            self.assertEqual(len(va.check_elf_alignment(build("junk.apk", b"not elf"))), 1)


class TestParsers(unittest.TestCase):
    def test_signer(self):
        d = va.parse_signer_output(SIGNER_OUT.format(fp="AB" * 32))
        self.assertEqual((d["signers"], d["v1"], d["v2"], d["v3"]), (1, False, True, True))
        self.assertEqual(d["certs"], ["ab" * 32])

    def test_v3_only_signature_is_not_hidden_by_v3_1_lines(self):
        # apksigner 37 prints v3.1/v3.2 lines after v3; a v3-only APK (minSdk 29) must stay v3-verified.
        out = "\n".join([
            "Verified using v1 scheme (JAR signing): false",
            "Verified using v2 scheme (APK Signature Scheme v2): false",
            "Verified using v3 scheme (APK Signature Scheme v3): true",
            "Verified using v3.1 scheme (APK Signature Scheme v3.1): false",
            "Verified using v3.2 scheme (APK Signature Scheme v3.2): false",
            "Verified using v4 scheme (APK Signature Scheme v4): false",
            "Number of signers: 1",
        ])
        d = va.parse_signer_output(out)
        self.assertEqual((d["v2"], d["v3"]), (False, True))

    def test_debug_detection(self):
        self.assertTrue(va.is_debug_cert("C=US, O=Android, CN=Android Debug"))
        self.assertFalse(va.is_debug_cert("CN=WallHub Release"))

    def test_badging(self):
        d = va.parse_badging(BADGING)
        self.assertEqual((d["package"], d["version_code"], d["version_name"], d["abis"]),
                         ("io.github.bruno0416.wallhub", "7", "0.3.0", ["arm64-v8a", "x86_64"]))

    def test_badging_sdk_levels(self):
        d = va.parse_badging("package: name='a.b' versionCode='1' versionName='1'\nminSdkVersion:'29'\ntargetSdkVersion:'36'\n")
        self.assertEqual((d["min_sdk"], d["target_sdk"]), ("29", "36"))


def sdk_tool(name):
    cands = sorted(glob.glob(os.path.expanduser(f"~/Android/Sdk/build-tools/*/{name}")), reverse=True)
    env_sdk = os.environ.get("ANDROID_HOME")
    if env_sdk:
        cands = sorted(glob.glob(f"{env_sdk}/build-tools/*/{name}"), reverse=True) + cands
    return next((c for c in cands if os.access(c, os.X_OK)), None)


APKSIGNER, AAPT2, ZIPALIGN = sdk_tool("apksigner"), sdk_tool("aapt2"), sdk_tool("zipalign")
ANDROID_JAR = next(iter(sorted(glob.glob(os.path.expanduser("~/Android/Sdk/platforms/android-3[0-9]/android.jar")), reverse=True)), None)
KEYTOOL = shutil.which("keytool")
HAVE_TOOLS = all([APKSIGNER, AAPT2, ZIPALIGN, ANDROID_JAR, KEYTOOL])
BT = str(Path(APKSIGNER).parent) if APKSIGNER else None


def make_elf(align: int = 0x4000, cls: int = 2, enc: int = 1, loads: int = 1) -> bytes:
    """Minimal ELF with `loads` PT_LOAD program headers aligned to `align` (header fields only)."""
    import struct
    e = "<" if enc == 1 else ">"
    ident = b"\x7fELF" + bytes([cls, enc, 1]) + b"\0" * 9
    if cls == 2:
        head = ident + struct.pack(e + "HHIQQQIHHHHHH", 3, 183, 1, 0, 64, 0, 0, 64, 56, loads, 0, 0, 0)
        ph = b"".join(struct.pack(e + "IIQQQQQQ", 1, 5, 0, 0, 0, 0, 0, align) for _ in range(loads))
    else:
        head = ident + struct.pack(e + "HHIIIIIHHHHHH", 3, 40, 1, 0, 52, 0, 0, 52, 32, loads, 0, 0, 0)
        ph = b"".join(struct.pack(e + "IIIIIIII", 1, 0, 0, 0, 0, 0, 5, align) for _ in range(loads))
    return head + ph + b"\0" * 5000


def make_apk(td: Path, *, so: bool = True, align: bool = True, dn: str = "CN=WallHub Test", abis=("arm64-v8a",),
             elf_align: int = 0x4000) -> tuple[Path, str]:
    manifest = td / "AndroidManifest.xml"
    manifest.write_text('<?xml version="1.0" encoding="utf-8"?>\n'
                        '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                        'package="io.github.bruno0416.wallhub" android:versionCode="7" android:versionName="0.3.0">'
                        '<uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/>'
                        '<application android:label="t"/></manifest>')
    base = td / "base.apk"
    subprocess.run([AAPT2, "link", "-o", str(base), "--manifest", str(manifest), "-I", ANDROID_JAR,
                    "--version-code", "7", "--version-name", "0.3.0"], check=True, capture_output=True)
    if so:
        with zipfile.ZipFile(base, "a") as z:
            for abi in abis:
                zi = zipfile.ZipInfo(f"lib/{abi}/libengine_bridge.so")
                zi.compress_type = zipfile.ZIP_STORED
                z.writestr(zi, make_elf(elf_align))
    aligned = td / "aligned.apk"
    if align:
        subprocess.run([ZIPALIGN, "-f", "-P", "16", "4", str(base), str(aligned)], check=True, capture_output=True)
    else:
        shutil.copy(base, aligned)
    ks = td / "t.jks"
    subprocess.run([KEYTOOL, "-genkeypair", "-alias", "k", "-keyalg", "RSA", "-keysize", "2048", "-validity", "30",
                    "-dname", dn, "-keystore", str(ks), "-storetype", "PKCS12", "-storepass", "testpass1",
                    "-keypass", "testpass1"], check=True, capture_output=True)
    out = td / "signed.apk"
    subprocess.run([APKSIGNER, "sign", "--ks", str(ks), "--ks-pass", "pass:testpass1", "--key-pass", "pass:testpass1",
                    "--ks-key-alias", "k", "--out", str(out), *([] if align else ["--alignment-preserved"]), str(aligned)], check=True, capture_output=True)
    fp = subprocess.run([KEYTOOL, "-list", "-v", "-keystore", str(ks), "-storepass", "testpass1"], capture_output=True,
                        text=True).stdout
    sha = next(line.split("SHA256:")[1].strip().replace(":", "").lower() for line in fp.splitlines() if "SHA256:" in line)
    return out, sha


@unittest.skipUnless(HAVE_TOOLS, "BLOCKED: Android build-tools (apksigner/aapt2/zipalign), android.jar or keytool not found")
class TestRealTools(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls._td = tempfile.TemporaryDirectory()
        cls.td = Path(cls._td.name)

    @classmethod
    def tearDownClass(cls):
        cls._td.cleanup()

    def verify(self, apk, **kw):
        args = dict(expected_package="io.github.bruno0416.wallhub", expected_version="0.3.0", expected_code=7,
                    expected_abis=["arm64-v8a"], expected_cert=None, build_tools=BT)
        args.update(kw)
        return va.verify(apk, **args)

    def test_good_apk_passes(self):
        d = self.td / "good"
        d.mkdir()
        apk, sha = make_apk(d)
        facts, problems = self.verify(apk, expected_cert=sha)
        self.assertEqual(problems, [])
        self.assertEqual((facts["certSha256"], facts["abis"], facts["versionCode"]), (sha, ["arm64-v8a"], "7"))

    def test_wrong_cert_pin_fails(self):
        d = self.td / "pin"
        d.mkdir()
        apk, _ = make_apk(d)
        _, problems = self.verify(apk, expected_cert="0" * 64)
        self.assertTrue(any("pinned fingerprint" in p for p in problems), problems)

    def test_debug_cert_rejected(self):
        d = self.td / "dbg"
        d.mkdir()
        apk, _ = make_apk(d, dn="C=US, O=Android, CN=Android Debug")
        _, problems = self.verify(apk)
        self.assertTrue(any("DEBUG" in p for p in problems), problems)

    def test_debug_cert_allowed_only_for_verification_builds(self):
        d = self.td / "dbg2"
        d.mkdir()
        apk, _ = make_apk(d, dn="C=US, O=Android, CN=Android Debug")
        _, problems = self.verify(apk, allow_debug_cert=True)
        self.assertEqual(problems, [])

    def test_metadata_mismatches(self):
        d = self.td / "meta"
        d.mkdir()
        apk, _ = make_apk(d)
        _, problems = self.verify(apk, expected_package="other.app", expected_version="9.9.9", expected_code=8)
        self.assertEqual(len(problems), 3, problems)

    def test_missing_native_lib(self):
        d = self.td / "nolib"
        d.mkdir()
        apk, _ = make_apk(d, so=False)
        _, problems = self.verify(apk)
        self.assertTrue(any("ABIs" in p for p in problems), problems)

    def test_extra_abi_rejected(self):
        d = self.td / "abis"
        d.mkdir()
        apk, _ = make_apk(d, abis=("arm64-v8a", "x86_64"))
        _, problems = self.verify(apk)
        self.assertTrue(any("ABIs" in p for p in problems), problems)

    def test_both_shipped_abis_pass(self):
        d = self.td / "both"
        d.mkdir()
        apk, _ = make_apk(d, abis=("arm64-v8a", "x86_64"))
        _, problems = self.verify(apk, expected_abis=["arm64-v8a", "x86_64"])
        self.assertEqual(problems, [])

    def test_elf_with_4k_load_alignment_rejected_even_when_zip_is_aligned(self):
        d = self.td / "elf4k"
        d.mkdir()
        apk, _ = make_apk(d, abis=("arm64-v8a", "x86_64"), elf_align=0x1000)
        _, problems = self.verify(apk, expected_abis=["arm64-v8a", "x86_64"])
        self.assertTrue(any("PT_LOAD alignment 0x1000" in p for p in problems), problems)

    def test_unaligned_native_libs_rejected(self):
        d = self.td / "unaligned"
        d.mkdir()
        apk, _ = make_apk(d, align=False)
        _, problems = self.verify(apk)
        self.assertTrue(any("16 KB" in p for p in problems), problems)

    def test_tampered_apk_fails_signature(self):
        d = self.td / "tamper"
        d.mkdir()
        apk, _ = make_apk(d)
        data = bytearray(apk.read_bytes())
        data[200] ^= 0xFF
        bad = d / "bad.apk"
        bad.write_bytes(bytes(data))
        _, problems = self.verify(bad)
        self.assertTrue(problems)

    def test_cli_exit_codes(self):
        d = self.td / "cli"
        d.mkdir()
        apk, sha = make_apk(d)
        self.assertEqual(va.main([str(apk), "--build-tools", BT, "--package", "io.github.bruno0416.wallhub",
                                  "--cert-sha256", sha, "--abis", "arm64-v8a", "--version-code", "7"]), 0)
        self.assertEqual(va.main([str(apk), "--build-tools", BT, "--cert-sha256", "1" * 64]), 1)


if __name__ == "__main__":
    unittest.main()
