#!/usr/bin/env python3
"""Validate brand/design assets under design/ (NOT APPLICABLE when design/ has no assets).

SVG: parses as XML, root <svg> with viewBox, no <image>, no external href/xlink:href
(http, https, file), no <script>/<foreignObject>, no <text> in symbol/mark/icon files (fonts).
PNG: valid 8-byte signature and IHDR chunk.
Tree: no exploration leftovers (rounds/, candidates/, archive/ folders) and no absolute
local paths (/home/, /Users/, C:\\Users) in text files.
Manifest (design/asset-manifest.json, when present): every entry exists, its sha256 matches,
paths are repository-relative, and every final asset under design/ (outside design/tools/)
is listed. Regenerate it with `python3 design/tools/manifest_build.py`.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import Findings, repo_root  # noqa: E402

PNG_SIG = b"\x89PNG\r\n\x1a\n"
SYMBOL_NAME = re.compile(r"(symbol|mark|icon|glyph|monogram)", re.I)
TEXT_OK_NAME = re.compile(r"(wordmark|lockup|logotype|specimen|sheet|preview)", re.I)
EXTERNAL = re.compile(r"^\s*(?:https?:|file:|//)", re.I)
LEFTOVER_DIR = re.compile(r"^(?:rounds?|round-\d+|candidates?|archive|explorations?)$", re.I)
ABS_PATH = re.compile(r"(?:/home/[^\s/]+/|/Users/[^\s/]+/|[A-Za-z]:\\Users\\)")
TEXT_EXT = {".svg", ".md", ".json", ".py", ".sh", ".xml", ".html", ".css", ".txt", ".webmanifest"}
ASSET_EXT = {".svg", ".png", ".ico", ".gif", ".ttf", ".otf", ".xml", ".css", ".json",
             ".webmanifest", ".html"}
MANIFEST = "design/asset-manifest.json"


def local(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def check_svg(p: Path, rel: str, f: Findings) -> None:
    try:
        root = ET.parse(p).getroot()
    except ET.ParseError as exc:
        f.error(f"{rel}: invalid XML: {exc}")
        return
    if local(root.tag) != "svg":
        f.error(f"{rel}: root element is not <svg>")
        return
    if not root.get("viewBox"):
        f.error(f"{rel}: missing viewBox")
    symbol_file = SYMBOL_NAME.search(p.stem) and not TEXT_OK_NAME.search(p.stem)
    for el in root.iter():
        name = local(el.tag)
        if name == "image":
            f.error(f"{rel}: <image> is forbidden (vector only)")
        if name in ("script", "foreignObject"):
            f.error(f"{rel}: <{name}> is forbidden")
        if name == "text" and symbol_file:
            f.error(f"{rel}: <text> in a symbol file depends on fonts (convert to paths)")
        for attr, val in el.attrib.items():
            if local(attr) == "href" and EXTERNAL.match(val):
                f.error(f"{rel}: external reference {val[:60]}")


def check_png(p: Path, rel: str, f: Findings) -> None:
    head = p.read_bytes()[:33]
    if not head.startswith(PNG_SIG):
        f.error(f"{rel}: invalid PNG signature")
    elif head[12:16] != b"IHDR":
        f.error(f"{rel}: PNG missing IHDR chunk")


def is_listed_asset(rel: str) -> bool:
    """Final assets the manifest must list: design/ files outside tools/, minus docs and itself."""
    if rel == MANIFEST or rel.startswith("design/tools/"):
        return False
    return Path(rel).suffix.lower() in ASSET_EXT


def check_manifest(root: Path, files: list[str], f: Findings) -> None:
    path = root / MANIFEST
    if not path.is_file():
        return
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        entries = data["assets"]
        assert isinstance(entries, list)
    except (ValueError, KeyError, AssertionError) as exc:
        f.error(f"{MANIFEST}: invalid manifest ({exc.__class__.__name__})")
        return
    listed = set()
    for e in entries:
        rel = e.get("path", "") if isinstance(e, dict) else ""
        if not rel.startswith("design/") or rel.startswith("/") or ".." in Path(rel).parts:
            f.error(f"{MANIFEST}: path must be repository-relative under design/: {rel!r}")
            continue
        listed.add(rel)
        target = root / rel
        if not target.is_file():
            f.error(f"{MANIFEST}: listed asset does not exist: {rel}")
            continue
        digest = hashlib.sha256(target.read_bytes()).hexdigest()
        if e.get("sha256") != digest:
            f.error(f"{MANIFEST}: sha256 mismatch for {rel} (regenerate the manifest)")
    for rel in files:
        if is_listed_asset(rel) and rel not in listed:
            f.error(f"{MANIFEST}: asset not listed: {rel}")


def check(root: Path, f: Findings) -> int:
    design = root / "design"
    if not design.is_dir():
        return 0
    n = 0
    files: list[str] = []
    for p in sorted(design.rglob("*")):
        rel = p.relative_to(root).as_posix()
        if p.is_dir():
            if LEFTOVER_DIR.match(p.name):
                f.error(f"{rel}: exploration folder in the active tree (keep history in Git only)")
            continue
        files.append(rel)
        if p.suffix.lower() in TEXT_EXT:
            try:
                if ABS_PATH.search(p.read_text(encoding="utf-8")):
                    f.error(f"{rel}: contains an absolute local path")
            except UnicodeDecodeError:
                f.error(f"{rel}: text file is not UTF-8")
        if p.suffix.lower() == ".svg":
            check_svg(p, rel, f)
            n += 1
        elif p.suffix.lower() == ".png":
            check_png(p, rel, f)
            n += 1
    check_manifest(root, files, f)
    return n


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ns = ap.parse_args(argv)
    f = Findings("design assets")
    n = check(Path(ns.root).resolve(), f)
    return f.finish(status_na="no SVG/PNG assets under design/" if n == 0 else None)


if __name__ == "__main__":
    raise SystemExit(main())
