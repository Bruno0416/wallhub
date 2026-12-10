#!/usr/bin/env python3
"""release-manifest.json and SHA256SUMS: generate and verify. Contains no secrets (only the
public signing-certificate fingerprint)."""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import artifact_slug, die, sha256_file  # noqa: E402
import version as ver  # noqa: E402

PRODUCT = artifact_slug()
MANIFEST_NAME = "release-manifest.json"
SUMS_NAME = "SHA256SUMS"
SCHEMA = 1
HEX64 = re.compile(r"^[0-9a-f]{64}$")
HEX40 = re.compile(r"^[0-9a-f]{40}$")


def artifact_name(version: str, kind: str = "apk") -> str:
    ver.SemVer.parse(version)
    return f"{PRODUCT}-{version}.{kind}"


def build_manifest(*, version: str, version_code: int, commit: str, application_id: str,
                   artifacts: list, abis: list, cert_sha256: str, toolchain: dict,
                   run_url: str = "", build_type: str = "release", out_dir: Path) -> dict:
    sv = ver.SemVer.parse(version)
    if not HEX40.match(commit):
        raise ValueError("commit must be a full 40-hex SHA")
    cert = cert_sha256.lower().replace(":", "")
    if not HEX64.match(cert):
        raise ValueError("cert_sha256 must be 64 hex chars")
    entries = []
    for a in artifacts:
        p = Path(out_dir) / a
        if not p.is_file():
            raise ValueError(f"artifact not found: {p}")
        entries.append({"name": a, "size": p.stat().st_size, "sha256": sha256_file(p)})
    apk = artifact_name(sv.release_str())
    if apk not in [e["name"] for e in entries]:
        raise ValueError(f"artifact list must contain {apk}")
    return {
        "schema": SCHEMA, "product": PRODUCT, "version": sv.release_str(), "versionCode": int(version_code),
        "tag": ver.tag_for(sv), "commit": commit, "applicationId": application_id, "buildType": build_type,
        "abis": sorted(abis), "signingCertSha256": cert, "artifacts": entries,
        "toolchain": dict(sorted(toolchain.items())), "ciRunUrl": run_url,
    }


def write_sums(out_dir: Path, names: list) -> str:
    lines = [f"{sha256_file(Path(out_dir) / n)}  {n}" for n in sorted(names)]
    text = "\n".join(lines) + "\n"
    (Path(out_dir) / SUMS_NAME).write_text(text, encoding="utf-8")
    return text


def parse_sums(text: str) -> dict:
    out = {}
    for line in text.splitlines():
        if not line.strip():
            continue
        m = re.match(r"^([0-9a-f]{64})  (\S+)$", line)
        if not m:
            raise ValueError(f"malformed SHA256SUMS line: {line!r}")
        out[m.group(2)] = m.group(1)
    return out


def verify_sums(out_dir: Path) -> list:
    problems = []
    sums_path = Path(out_dir) / SUMS_NAME
    if not sums_path.is_file():
        return [f"{SUMS_NAME} missing"]
    try:
        sums = parse_sums(sums_path.read_text(encoding="utf-8"))
    except ValueError as exc:
        return [str(exc)]
    for name, digest in sums.items():
        p = Path(out_dir) / name
        if not p.is_file():
            problems.append(f"{name}: listed in {SUMS_NAME} but missing")
        elif sha256_file(p) != digest:
            problems.append(f"{name}: checksum mismatch")
    return problems


def verify_manifest(out_dir: Path, *, expect_version: str | None = None, expect_commit: str | None = None) -> list:
    out_dir = Path(out_dir)
    path = out_dir / MANIFEST_NAME
    if not path.is_file():
        return [f"{MANIFEST_NAME} missing"]
    m = json.loads(path.read_text(encoding="utf-8"))
    problems = []
    for key in ("product", "version", "versionCode", "tag", "commit", "applicationId", "buildType", "abis",
                "signingCertSha256", "artifacts", "toolchain"):
        if key not in m:
            problems.append(f"manifest lacks '{key}'")
    if problems:
        return problems
    if m["product"] != PRODUCT:
        problems.append(f"product is {m['product']!r}")
    if m["tag"] != f"v{m['version']}":
        problems.append("tag does not equal v<version>")
    if expect_version and m["version"] != expect_version:
        problems.append(f"version {m['version']} != expected {expect_version}")
    if expect_commit and m["commit"] != expect_commit:
        problems.append(f"commit {m['commit']} != expected {expect_commit}")
    if m["buildType"] != "release":
        problems.append("buildType must be release")
    if not HEX64.match(m["signingCertSha256"]):
        problems.append("signingCertSha256 malformed")
    apk = artifact_name(m["version"])
    names = [a["name"] for a in m["artifacts"]]
    if apk not in names:
        problems.append(f"artifact {apk} not listed")
    for a in m["artifacts"]:
        p = out_dir / a["name"]
        if not p.is_file():
            problems.append(f"{a['name']}: missing")
        elif p.stat().st_size != a["size"]:
            problems.append(f"{a['name']}: size mismatch")
        elif sha256_file(p) != a["sha256"]:
            problems.append(f"{a['name']}: sha256 mismatch")
    return problems + verify_sums(out_dir)


def generate(out_dir: Path, **kw) -> dict:
    out_dir = Path(out_dir)
    m = build_manifest(out_dir=out_dir, **kw)
    (out_dir / MANIFEST_NAME).write_text(json.dumps(m, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    write_sums(out_dir, [a["name"] for a in m["artifacts"]] + [MANIFEST_NAME])
    return m


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    g = sub.add_parser("generate")
    g.add_argument("--dir", required=True)
    g.add_argument("--version", required=True)
    g.add_argument("--version-code", type=int, required=True)
    g.add_argument("--commit", required=True)
    g.add_argument("--application-id", required=True)
    g.add_argument("--artifact", action="append", required=True)
    g.add_argument("--abis", required=True, help="comma separated")
    g.add_argument("--cert-sha256", required=True)
    g.add_argument("--toolchain", action="append", default=[], help="name=version (repeatable)")
    g.add_argument("--run-url", default="")
    n = sub.add_parser("artifact-name", help="print the distribution file name for a version")
    n.add_argument("version")
    n.add_argument("--kind", default="apk")
    v = sub.add_parser("verify")
    v.add_argument("--dir", required=True)
    v.add_argument("--version")
    v.add_argument("--commit")
    ns = ap.parse_args(argv)
    if ns.cmd == "artifact-name":
        print(artifact_name(ns.version, ns.kind))
        return 0
    try:
        if ns.cmd == "generate":
            tc = dict(t.split("=", 1) for t in ns.toolchain)
            generate(Path(ns.dir), version=ns.version, version_code=ns.version_code, commit=ns.commit,
                     application_id=ns.application_id, artifacts=ns.artifact, abis=ns.abis.split(","),
                     cert_sha256=ns.cert_sha256, toolchain=tc, run_url=ns.run_url)
            print("manifest and SHA256SUMS written")
            return 0
        problems = verify_manifest(Path(ns.dir), expect_version=ns.version, expect_commit=ns.commit)
        for p in problems:
            print(f"error: {p}", file=sys.stderr)
        print("manifest verified" if not problems else "manifest verification FAILED")
        return 1 if problems else 0
    except (ValueError, KeyError, OSError, json.JSONDecodeError) as exc:
        die(str(exc))


if __name__ == "__main__":
    raise SystemExit(main())
