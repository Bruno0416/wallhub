#!/usr/bin/env python3
"""Validate agent governance files: every .agents file is reachable from .agents/README.md,
AGENTS.md / .agents links resolve, CLAUDE.md @imports exist and CLAUDE.md does not duplicate
rules (only the 'Claude Code specifics' section is allowed besides the title)."""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib import mdlinks  # noqa: E402
from lib.common import Findings, repo_root  # noqa: E402

ALLOWED_CLAUDE_SECTIONS = {"claude code specifics"}
MAX_CLAUDE_LINES = 60


def check_links(root: Path, p: Path, f: Findings) -> set[Path]:
    reached: set[Path] = set()
    text = p.read_text(encoding="utf-8")
    for target in mdlinks.links(text):
        if mdlinks.is_external(target):
            continue
        tpath, anchor = mdlinks.resolve_target(p, target, root)
        if tpath is None:
            if anchor and anchor not in mdlinks.anchors(text):
                f.error(f"{p.relative_to(root)}: anchor '#{anchor}' not found")
            continue
        if not tpath.exists():
            f.error(f"{p.relative_to(root)}: broken link -> {target}")
            continue
        reached.add(tpath)
        if anchor and tpath.suffix == ".md" and anchor not in mdlinks.anchors(tpath.read_text(encoding="utf-8")):
            f.error(f"{p.relative_to(root)}: anchor '#{anchor}' not found in {tpath.relative_to(root)}")
    return reached


def check(root: Path, f: Findings) -> None:
    agents_dir = root / ".agents"
    readme = agents_dir / "README.md"
    agents_md = root / "AGENTS.md"
    claude_md = root / "CLAUDE.md"
    for required in (agents_md, claude_md, readme):
        if not required.is_file():
            f.error(f"{required.relative_to(root)} is missing")
    if not readme.is_file():
        return

    files = sorted(p.resolve() for p in agents_dir.rglob("*.md"))
    direct: dict[Path, set[Path]] = {p: check_links(root, p, f) for p in files}
    seen, stack = {readme.resolve()}, [readme.resolve()]
    while stack:
        for n in direct.get(stack.pop(), ()):
            if n in direct and n not in seen:
                seen.add(n)
                stack.append(n)
    for p in files:
        if p not in seen:
            f.error(f"{p.relative_to(root)}: not reachable from .agents/README.md")

    if agents_md.is_file():
        check_links(root, agents_md, f)
    if claude_md.is_file():
        text = claude_md.read_text(encoding="utf-8")
        lines = text.splitlines()
        if len(lines) > MAX_CLAUDE_LINES:
            f.error(f"CLAUDE.md has {len(lines)} lines (> {MAX_CLAUDE_LINES}); it must stay a pointer")
        body, _ = mdlinks.strip_fences(text)
        for line in body.splitlines():
            m = re.match(r"^@(\S+)\s*$", line)
            if m and not (root / m.group(1)).exists():
                f.error(f"CLAUDE.md: @import target not found: {m.group(1)}")
            h = re.match(r"^##\s+(.*?)\s*$", line)
            if h and h.group(1).lower() not in ALLOWED_CLAUDE_SECTIONS:
                f.error(f"CLAUDE.md: section '## {h.group(1)}' duplicates rules; keep rules in AGENTS.md/.agents")
        if "@AGENTS.md" not in text:
            f.error("CLAUDE.md must import @AGENTS.md")


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ns = ap.parse_args(argv)
    f = Findings("agents (.agents reachability, AGENTS.md/CLAUDE.md)")
    check(Path(ns.root).resolve(), f)
    return f.finish()


if __name__ == "__main__":
    raise SystemExit(main())
