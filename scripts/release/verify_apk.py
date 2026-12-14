#!/usr/bin/env python3
"""Verify a release APK with the Android build-tools (apksigner, aapt2, zipalign).

Checks: signature (v2/v3, exactly one signer), signer cert SHA-256 == expected, Android debug
certificate rejected, applicationId/versionName/versionCode, minSdk/targetSdk (optional), exact ABI set, native .so present
for every ABI, 16 KB compatibility checked statically (no 16 KB emulator needed): zipalign -c -P 16 4
for the APK layout AND every PT_LOAD segment of every lib/*/*.so aligned to >= 0x4000 (the same fact
`llvm-readelf -l lib.so` prints in its LOAD "Align" column; parsed here in pure Python so the check runs
anywhere build-tools do).
Prints a JSON facts document on success (consumed by manifest generation)."""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import die  # noqa: E402


def find_tool(name: str, build_tools: str | None = None) -> str:
    cands = []
    if build_tools:
        cands.append(Path(build_tools) / name)
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk and (Path(sdk) / "build-tools").is_dir():
        for d in sorted((Path(sdk) / "build-tools").iterdir(), reverse=True):
            cands.append(d / name)
    for c in cands:
        if c.is_file() and os.access(c, os.X_OK):
            return str(c)
    found = shutil.which(name)
    if found:
        return found
    raise FileNotFoundError(f"{name} not found (set --build-tools or ANDROID_HOME)")


# "Signer #1 certificate X" (v1/v2) or "V3.0 Signer: certificate X" (v3+)
SIGNER_PREFIX = r"(?:Signer #\d+ |V\d(?:\.\d)? Signer: )certificate "


def parse_signer_output(out: str) -> dict:
    d = {"signers": 0, "certs": [], "dns": [], "v1": False, "v2": False, "v3": False}
    for line in out.splitlines():
        if m := re.match(r"Number of signers:\s*(\d+)", line):
            d["signers"] = int(m.group(1))
        elif m := re.match(SIGNER_PREFIX + r"SHA-256 digest:\s*([0-9a-fA-F]{64})", line):
            if m.group(1).lower() not in d["certs"]:
                d["certs"].append(m.group(1).lower())
        elif m := re.match(SIGNER_PREFIX + r"DN:\s*(.*)$", line):
            if m.group(1).strip() not in d["dns"]:
                d["dns"].append(m.group(1).strip())
        elif m := re.match(r"Verified using v(\d) scheme.*:\s*(true|false)", line):
            d[f"v{m.group(1)}"] = m.group(2) == "true"
    return d


def parse_badging(out: str) -> dict:
    d = {"package": None, "version_code": None, "version_name": None, "abis": [], "min_sdk": None, "target_sdk": None}
    for line in out.splitlines():
        if m := re.match(r"minSdkVersion:'(\d+)'", line):
            d["min_sdk"] = m.group(1)
        elif m := re.match(r"targetSdkVersion:'(\d+)'", line):
            d["target_sdk"] = m.group(1)
        if line.startswith("package:"):
            for key, field in (("name", "package"), ("versionCode", "version_code"), ("versionName", "version_name")):
                m = re.search(rf"\b{key}='([^']*)'", line)
                if m:
                    d[field] = m.group(1)
        elif line.startswith("native-code:"):
            d["abis"] = re.findall(r"'([^']+)'", line)
    return d


def apk_native_libs(apk: Path) -> dict:
    libs: dict = {}
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            m = re.match(r"^lib/([^/]+)/[^/]+\.so$", n)
            if m:
                libs.setdefault(m.group(1), []).append(n)
    return libs


MIN_LOAD_ALIGN = 0x4000  # 16 KB


def elf_load_alignments(data: bytes) -> list:
    """p_align of every PT_LOAD program header of an ELF file (what `llvm-readelf -l` shows as LOAD Align)."""
    if data[:4] != b"\x7fELF":
        raise ValueError("not an ELF file")
    cls, enc = data[4], data[5]
    if cls not in (1, 2) or enc not in (1, 2):
        raise ValueError("unsupported ELF class/encoding")
    e = "<" if enc == 1 else ">"
    try:
        if cls == 2:
            phoff, = struct.unpack_from(e + "Q", data, 0x20)
            phentsize, phnum = struct.unpack_from(e + "HH", data, 0x36)
            fields = ("I", 0, "Q", 48)  # p_type at 0, p_align at 48
        else:
            phoff, = struct.unpack_from(e + "I", data, 0x1C)
            phentsize, phnum = struct.unpack_from(e + "HH", data, 0x2A)
            fields = ("I", 0, "I", 28)
        out = []
        for i in range(phnum):
            base = phoff + i * phentsize
            ptype, = struct.unpack_from(e + fields[0], data, base + fields[1])
            if ptype == 1:  # PT_LOAD
                out.append(struct.unpack_from(e + fields[2], data, base + fields[3])[0])
    except struct.error:
        raise ValueError("truncated ELF program headers") from None
    if not out:
        raise ValueError("ELF has no PT_LOAD segment")
    return out


def check_elf_alignment(apk: Path) -> list:
    """Problems for every lib/*/*.so whose PT_LOAD alignment is below 16 KB (or that is not parseable)."""
    problems = []
    with zipfile.ZipFile(apk) as z:
        for n in sorted(z.namelist()):
            if not re.match(r"^lib/[^/]+/[^/]+\.so$", n):
                continue
            try:
                aligns = elf_load_alignments(z.read(n))
            except ValueError as exc:
                problems.append(f"{n}: cannot read ELF program headers ({exc})")
                continue
            low = [a for a in aligns if a < MIN_LOAD_ALIGN]
            if low:
                problems.append(f"{n}: PT_LOAD alignment {hex(min(low))} < 0x4000: not 16 KB page compatible")
    return problems


def is_debug_cert(dn: str) -> bool:
    return "CN=Android Debug" in dn


def verify(apk: Path, *, expected_package: str | None, expected_version: str | None,
           expected_code: int | None, expected_abis: list | None, expected_cert: str | None,
           build_tools: str | None, require_16k: bool = True, min_libs: int = 1,
           allow_debug_cert: bool = False, expected_min_sdk: int | None = None,
           expected_target_sdk: int | None = None) -> tuple[dict, list]:
    problems: list = []
    facts: dict = {}
    sign = subprocess.run([find_tool("apksigner", build_tools), "verify", "--verbose", "--print-certs", str(apk)],
                          capture_output=True, text=True)
    if sign.returncode != 0:
        return facts, [f"apksigner verify failed: {(sign.stderr or sign.stdout).strip()[:300]}"]
    s = parse_signer_output(sign.stdout)
    if s["signers"] != 1 or len(s["certs"]) != 1:
        problems.append(f"expected exactly 1 signer, found {s['signers']}")
    if not (s["v2"] or s["v3"]):
        problems.append("APK is not verified with signature scheme v2 or v3")
    cert = s["certs"][0] if s["certs"] else ""
    facts["certSha256"] = cert
    if not allow_debug_cert and any(is_debug_cert(dn) for dn in s["dns"]):
        problems.append("APK is signed with the Android DEBUG certificate")
    if expected_cert and cert != expected_cert.lower().replace(":", ""):
        problems.append(f"signer certificate {cert[:16]}... does not match the expected pinned fingerprint")

    badging = subprocess.run([find_tool("aapt2", build_tools), "dump", "badging", str(apk)],
                             capture_output=True, text=True)
    if badging.returncode != 0:
        problems.append(f"aapt2 dump badging failed: {badging.stderr.strip()[:200]}")
        b = {"package": None, "version_code": None, "version_name": None, "abis": [], "min_sdk": None, "target_sdk": None}
    else:
        b = parse_badging(badging.stdout)
    facts.update(applicationId=b["package"], versionName=b["version_name"], versionCode=b["version_code"],
                 minSdk=b["min_sdk"], targetSdk=b["target_sdk"])
    if expected_min_sdk is not None and str(b["min_sdk"]) != str(expected_min_sdk):
        problems.append(f"minSdkVersion {b['min_sdk']!r} != expected {expected_min_sdk}")
    if expected_target_sdk is not None and str(b["target_sdk"]) != str(expected_target_sdk):
        problems.append(f"targetSdkVersion {b['target_sdk']!r} != expected {expected_target_sdk}")
    if expected_package and b["package"] != expected_package:
        problems.append(f"package {b['package']!r} != expected {expected_package!r}")
    if expected_version and b["version_name"] != expected_version:
        problems.append(f"versionName {b['version_name']!r} != expected {expected_version!r}")
    if expected_code is not None and str(b["version_code"]) != str(expected_code):
        problems.append(f"versionCode {b['version_code']!r} != expected {expected_code}")

    libs = apk_native_libs(apk)
    abis = sorted(libs)
    facts["abis"] = abis
    if expected_abis is not None and abis != sorted(expected_abis):
        problems.append(f"ABIs {abis} != expected {sorted(expected_abis)}")
    for abi, files in libs.items():
        if len(files) < min_libs:
            problems.append(f"ABI {abi} has no native .so")
    if expected_abis:
        for abi in expected_abis:
            if abi not in libs:
                problems.append(f"expected ABI {abi} has no native libraries")

    if require_16k:
        za = subprocess.run([find_tool("zipalign", build_tools), "-c", "-P", "16", "4", str(apk)],
                            capture_output=True, text=True)
        if za.returncode != 0:
            problems.append("zipalign -c -P 16 4 failed: native libs are not 16 KB aligned")
        problems.extend(check_elf_alignment(apk))
    return facts, problems


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("--build-tools", help="build-tools directory (default: ANDROID_HOME latest)")
    ap.add_argument("--package")
    ap.add_argument("--version-name")
    ap.add_argument("--version-code", type=int)
    ap.add_argument("--min-sdk", type=int, help="expected minSdkVersion")
    ap.add_argument("--target-sdk", type=int, help="expected targetSdkVersion")
    ap.add_argument("--abis", help="comma separated exact ABI set")
    ap.add_argument("--cert-sha256", help="expected signer certificate SHA-256")
    ap.add_argument("--no-16k", action="store_true")
    ap.add_argument("--allow-debug-cert", action="store_true",
                    help="CI-only unsigned/debug-signed verification builds; never for release")
    ap.add_argument("--json-out")
    ns = ap.parse_args(argv)
    try:
        facts, problems = verify(Path(ns.apk), expected_package=ns.package, expected_version=ns.version_name,
                                 expected_code=ns.version_code, expected_abis=ns.abis.split(",") if ns.abis else None,
                                 expected_cert=ns.cert_sha256, build_tools=ns.build_tools, require_16k=not ns.no_16k,
                                 allow_debug_cert=ns.allow_debug_cert, expected_min_sdk=ns.min_sdk,
                                 expected_target_sdk=ns.target_sdk)
    except FileNotFoundError as exc:
        die(f"BLOCKED: {exc}", 2)
    for p in problems:
        print(f"error: {p}", file=sys.stderr)
    if ns.json_out:
        Path(ns.json_out).write_text(json.dumps(facts, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(facts))
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
