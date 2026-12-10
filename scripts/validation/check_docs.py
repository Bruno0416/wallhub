#!/usr/bin/env python3
"""Validate repository Markdown: internal links and anchors resolve, every docs/**/*.md is
reachable from docs/README.md, no empty docs, Mermaid fences are non-empty (and rendered with
mmdc when available; otherwise reported NOT APPLICABLE)."""
from __future__ import annotations

import argparse
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib import mdlinks  # noqa: E402
from lib.common import Findings, NA, repo_root  # noqa: E402

SKIP_DIRS = {".git", ".tools", "node_modules", "target", "build", ".dart_tool", "graphify-out"}


def md_files(root: Path) -> list[Path]:
    out = []
    for p in root.rglob("*.md"):
        rel = p.relative_to(root)
        if any(part in SKIP_DIRS for part in rel.parts):
            continue
        out.append(p.resolve())
    return sorted(out)


def has_content(text: str) -> bool:
    body, blocks = mdlinks.strip_fences(text)
    for line in body.splitlines():
        s = line.strip()
        if s and not s.startswith("#") and not s.startswith("<!--"):
            return True
    return bool(blocks)


def find_mmdc(root: Path) -> str | None:
    return shutil.which("mmdc") or (str(root / ".tools/bin/mmdc") if (root / ".tools/bin/mmdc").exists() else None)


def check(root: Path, f: Findings, run_mmdc: bool = True) -> str:
    """Returns mermaid render status text."""
    files = md_files(root)
    anchors_cache: dict[Path, set[str]] = {}
    texts = {p: p.read_text(encoding="utf-8") for p in files}

    def anchors_of(p: Path) -> set[str]:
        if p not in anchors_cache:
            anchors_cache[p] = mdlinks.anchors(texts[p]) if p in texts else set()
        return anchors_cache[p]

    graph: dict[Path, set[Path]] = {p: set() for p in files}
    mermaid_blocks: list[tuple[Path, str]] = []
    for p, text in texts.items():
        rel = p.relative_to(root)
        if p.is_relative_to(root / "docs") and not has_content(text):
            f.error(f"{rel}: document is empty (headings only)")
        _, blocks = mdlinks.strip_fences(text)
        for info, body in blocks:
            if info.split()[:1] == ["mermaid"]:
                if not body.strip():
                    f.error(f"{rel}: empty mermaid block")
                else:
                    mermaid_blocks.append((p, body))
        for target in mdlinks.links(text):
            if mdlinks.is_external(target):
                continue
            tpath, anchor = mdlinks.resolve_target(p, target, root)
            if tpath is None:
                if anchor and anchor not in anchors_of(p):
                    f.error(f"{rel}: anchor '#{anchor}' not found in the same file")
                continue
            if not tpath.exists():
                f.error(f"{rel}: broken link -> {target}")
                continue
            if tpath.suffix == ".md" and tpath in graph:
                graph[p].add(tpath)
                if anchor and anchor not in anchors_of(tpath):
                    f.error(f"{rel}: anchor '#{anchor}' not found in {tpath.relative_to(root)}")

    docs = root / "docs"
    index = (docs / "README.md").resolve()
    docs_files = [p for p in files if p.is_relative_to(docs)]
    if docs_files:
        if index not in texts:
            f.error("docs/README.md is missing (documentation index required)")
        else:
            seen, stack = {index}, [index]
            while stack:
                for n in graph.get(stack.pop(), ()):
                    if n not in seen:
                        seen.add(n)
                        stack.append(n)
            for p in docs_files:
                if p not in seen:
                    f.error(f"{p.relative_to(root)}: not reachable from docs/README.md")

    if not mermaid_blocks:
        return "no mermaid blocks"
    mmdc = find_mmdc(root) if run_mmdc else None
    if not mmdc:
        return f"{NA}: mmdc not installed; {len(mermaid_blocks)} mermaid block(s) checked for non-empty only"
    bad = 0
    with tempfile.TemporaryDirectory() as td:
        for i, (p, body) in enumerate(mermaid_blocks):
            src, out = Path(td) / f"{i}.mmd", Path(td) / f"{i}.svg"
            src.write_text(body, encoding="utf-8")
            res = subprocess.run([mmdc, "-i", str(src), "-o", str(out)], capture_output=True, text=True)
            if res.returncode != 0:
                bad += 1
                f.error(f"{p.relative_to(root)}: mermaid block {i} failed to render: {res.stderr.strip()[:200]}")
    return f"mmdc rendered {len(mermaid_blocks) - bad}/{len(mermaid_blocks)} block(s)"


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ap.add_argument("--no-mmdc", action="store_true")
    ns = ap.parse_args(argv)
    f = Findings("docs (links, anchors, reachability, mermaid)")
    status = check(Path(ns.root).resolve(), f, not ns.no_mmdc)
    print(f"mermaid: {status}")
    return f.finish()


if __name__ == "__main__":
    raise SystemExit(main())
