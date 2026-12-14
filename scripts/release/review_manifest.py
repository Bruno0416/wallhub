#!/usr/bin/env python3
"""build-manifest.json and SHA256SUMS for the owner review build (`build_apk.sh --review`).

The review APK is signed with the local debug key: it is for installing on the owner's own devices and is
NEVER distributable, which the manifest states in `signing`. It is not the release manifest (that one is
scripts/release/manifest.py and only exists for production-signed builds). Contains no secrets.

    review_manifest.py write --dir DIR --apk app-review.apk --facts verify-facts.json --version 0.1.0-review \\
        --version-code 2 --application-id id.review --commit SHA [--toolchain k=v ...]
"""
from __future__ import annotations

import argparse
import datetime
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import die, sha256_file  # noqa: E402

MANIFEST_NAME = "build-manifest.json"
SUMS_NAME = "SHA256SUMS"
SIGNING = "debug-key review (not distributable)"
HEX40 = re.compile(r"^[0-9a-f]{40}$")


def build_manifest(*, apk: Path, facts: dict, version: str, version_code: int, application_id: str,
                   commit: str, toolchain: dict, built_at: str | None = None,
                   tree_state: str = "clean") -> dict:
    if not HEX40.match(commit):
        raise ValueError("commit must be a full 40-hex SHA")
    if facts.get("applicationId") != application_id:
        raise ValueError(f"verified applicationId {facts.get('applicationId')!r} != {application_id!r}")
    if facts.get("versionName") != version or str(facts.get("versionCode")) != str(version_code):
        raise ValueError("verified version does not match the requested version/versionCode")
    if not apk.is_file():
        raise ValueError(f"APK not found: {apk}")
    return {
        "schema": 1,
        "kind": "review",
        "version": version,
        "versionCode": int(version_code),
        "applicationId": application_id,
        "signing": SIGNING,
        "signingCertSha256": facts.get("certSha256", ""),
        "abis": sorted(facts.get("abis", [])),
        "commit": commit,
        "workingTree": tree_state,
        "builtAt": built_at or datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
        "toolchain": dict(sorted(toolchain.items())),
        "apk": {"name": apk.name, "size": apk.stat().st_size, "sha256": sha256_file(apk)},
    }


def write(out_dir: Path, manifest: dict) -> None:
    (out_dir / MANIFEST_NAME).write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    apk = manifest["apk"]
    (out_dir / SUMS_NAME).write_text(f"{apk['sha256']}  {apk['name']}\n", encoding="utf-8")


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    sub = ap.add_subparsers(dest="cmd", required=True)
    w = sub.add_parser("write")
    w.add_argument("--dir", required=True)
    w.add_argument("--apk", required=True, help="APK file name inside --dir")
    w.add_argument("--facts", required=True, help="JSON printed by scripts/release/verify_apk.py")
    w.add_argument("--version", required=True)
    w.add_argument("--version-code", type=int, required=True)
    w.add_argument("--application-id", required=True)
    w.add_argument("--commit", required=True)
    w.add_argument("--tree-state", choices=["clean", "dirty"], default="clean",
                   help="dirty = built from a working tree with uncommitted changes")
    w.add_argument("--toolchain", action="append", default=[], metavar="NAME=VERSION")
    ns = ap.parse_args(argv)
    out = Path(ns.dir)
    toolchain = {}
    for item in ns.toolchain:
        name, sep, value = item.partition("=")
        if not sep or not name:
            die(f"--toolchain expects NAME=VERSION, got {item!r}")
        toolchain[name] = value
    try:
        facts = json.loads(Path(ns.facts).read_text(encoding="utf-8"))
        manifest = build_manifest(apk=out / ns.apk, facts=facts, version=ns.version, version_code=ns.version_code,
                                  application_id=ns.application_id, commit=ns.commit, toolchain=toolchain,
                                  tree_state=ns.tree_state)
    except (ValueError, OSError, json.JSONDecodeError) as exc:
        die(str(exc))
    write(out, manifest)
    print(f"wrote {out / MANIFEST_NAME} and {out / SUMS_NAME}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
