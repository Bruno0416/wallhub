#!/usr/bin/env python3
"""Roadmap consistency: every version listed in docs/roadmap/overview.md has docs/roadmap/vX.Y.Z.md,
and every requirement id referenced by roadmap/traceability documents is defined in
docs/product/requirements.md or docs/product/non-functional-requirements.md. Missing prerequisite files are a FAIL (never silently skipped)."""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib import mdlinks  # noqa: E402
from lib.common import Findings, repo_root  # noqa: E402

REQ_ID = re.compile(r"\b(N?FR-[A-Z]+-\d{3})\b")
VERSION = re.compile(r"\bv(\d+\.\d+\.\d+)(?:\.md)?\b")


def check(root: Path, f: Findings) -> None:
    rm = root / "docs/roadmap"
    overview = rm / "overview.md"
    reqs = root / "docs/product/requirements.md"
    req_files = sorted((root / "docs/product").glob("*requirements*.md"))  # FR in requirements.md, NFR in non-functional-requirements.md
    if not overview.is_file():
        f.error("docs/roadmap/overview.md is missing")
        return
    body, _ = mdlinks.strip_fences(overview.read_text(encoding="utf-8"))
    versions = sorted(set(VERSION.findall(body)))
    if not versions:
        f.error("docs/roadmap/overview.md lists no versions (expected vX.Y.Z entries)")
    for v in versions:
        if not (rm / f"v{v}.md").is_file():
            f.error(f"docs/roadmap/v{v}.md is listed in overview.md but missing")

    if not reqs.is_file():
        f.error("docs/product/requirements.md is missing (requirement ids cannot be verified)")
        return
    defined: set = set()
    for rf in req_files:
        defined |= set(REQ_ID.findall(rf.read_text(encoding="utf-8")))
    if not defined:
        f.error("docs/product/*requirements*.md define no requirement ids")
    sources = list(rm.glob("*.md")) + list((root / "docs").rglob("*traceab*.md"))
    for p in sorted(set(sources)):
        for rid in sorted(set(REQ_ID.findall(p.read_text(encoding="utf-8")))):
            if rid not in defined:
                f.error(f"{p.relative_to(root)}: references undefined requirement id {rid}")


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ns = ap.parse_args(argv)
    f = Findings("roadmap and requirement traceability")
    check(Path(ns.root).resolve(), f)
    return f.finish()


if __name__ == "__main__":
    raise SystemExit(main())
