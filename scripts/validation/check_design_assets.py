#!/usr/bin/env python3
"""Validate brand/design assets under design/ (NOT APPLICABLE when design/ has no assets).

SVG: parses as XML, root <svg> with viewBox, no <image>, no external href/xlink:href
(http, https, file), no <script>/<foreignObject>, no <text> in symbol/mark/icon files (fonts).
PNG: valid 8-byte signature and IHDR chunk.
"""
from __future__ import annotations

import argparse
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


def check(root: Path, f: Findings) -> int:
    design = root / "design"
    if not design.is_dir():
        return 0
    n = 0
    for p in sorted(design.rglob("*")):
        rel = str(p.relative_to(root))
        if p.suffix.lower() == ".svg":
            check_svg(p, rel, f)
            n += 1
        elif p.suffix.lower() == ".png":
            check_png(p, rel, f)
            n += 1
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
