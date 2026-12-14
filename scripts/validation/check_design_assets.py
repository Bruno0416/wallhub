#!/usr/bin/env python3
"""Validate brand/design assets under design/ (NOT APPLICABLE when design/ has no assets).

SVG: parses as XML, root <svg> with viewBox, no <image> (except store compositions, below), no
external href/xlink:href
(http, https, file), no <script>/<foreignObject>, no <text> in symbol/mark/icon files (fonts).
Store compositions (design/marketing/store/source/*.svg) frame real app screenshots, so they may
link <image> elements, but only to an existing PNG under source/screens/ next to them.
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
STORE_SOURCE = "design/marketing/store/source/"
SCREEN_HREF = re.compile(r"^screens/[a-z0-9][a-z0-9-]*\.png$")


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
            href = next((v for a, v in el.attrib.items() if local(a) == "href"), "")
            screenshot = (rel.startswith(STORE_SOURCE) and "/" not in rel[len(STORE_SOURCE):]
                          and SCREEN_HREF.match(href) and (p.parent / href).is_file())
            if not screenshot:
                f.error(f"{rel}: <image> is forbidden (vector only; store compositions may link "
                        f"source/screens/*.png)")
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


ANDROID = "http://schemas.android.com/apk/res/android"
APP_RES = "android/app/src/main/res"
LAUNCH_STILL = f"{APP_RES}/drawable/launch_fan.xml"
LAUNCH_ANIMATED = f"{APP_RES}/drawable-v31/launch_fan.xml"
LAUNCH_SWATCHES = ("mint", "azure", "violet", "lavender")  # brand tokens, paint order of the symbol
REST = {"rotation": 0.0, "scaleX": 1.0, "scaleY": 1.0}


def _attr(el: ET.Element, name: str) -> str | None:
    return el.get(f"{{{ANDROID}}}{name}")


def check_launch_fan(root: Path, f: Findings) -> None:
    """The splash launch fan: the still and animated drawables share the symbol's shapes and the animation rests
    on the still pose, swatches keep the brand colours, the length matches the 710 ms resource, and no splash
    theme paints an icon background (the mark sits straight on the window)."""
    still, animated = root / LAUNCH_STILL, root / LAUNCH_ANIMATED
    if not still.is_file() and not animated.is_file():
        return
    if not (still.is_file() and animated.is_file()):
        f.error(f"launch fan: {LAUNCH_STILL} and {LAUNCH_ANIMATED} must exist together")
        return
    try:
        still_doc, anim_doc = ET.parse(still).getroot(), ET.parse(animated).getroot()
    except ET.ParseError as exc:
        f.error(f"launch fan: invalid XML ({exc})")
        return
    shapes = lambda doc: [(_attr(p, "fillColor"), _attr(p, "pathData")) for p in doc.iter("path")]  # noqa: E731
    still_shapes, anim_shapes = shapes(still_doc), shapes(anim_doc)
    if still_shapes != anim_shapes:
        f.error("launch fan: still and animated drawables differ in paths or fills")
    tokens = root / "design/system/tokens/wallhub.tokens.json"
    if tokens.is_file() and len(still_shapes) == 5:
        brand = json.loads(tokens.read_text(encoding="utf-8")).get("brand", {})
        expected = [brand.get(k, {}).get("$value", "").upper() for k in LAUNCH_SWATCHES]
        fills = [(c or "").upper() for c, _ in still_shapes[:4]]
        if fills != expected:
            f.error(f"launch fan: swatch fills {fills} are not the brand colours {expected}")
        if still_shapes[4][0] != "@color/splash_pivot":
            f.error("launch fan: the hub must use @color/splash_pivot")
    elif len(still_shapes) != 5:
        f.error(f"launch fan: expected the 5 shapes of the symbol, found {len(still_shapes)}")
    groups = {_attr(g, "name"): g for g in anim_doc.iter("group") if _attr(g, "name")}
    end = 0
    for target in anim_doc.iter("target"):
        group = groups.get(_attr(target, "name"))
        for anim in target.iter("objectAnimator"):
            prop = _attr(anim, "propertyName")
            end = max(end, int(_attr(anim, "startOffset") or 0) + int(_attr(anim, "duration") or 0))
            if prop not in REST:
                f.error(f"launch fan: unexpected animated property {prop!r}")
                continue
            if float(_attr(anim, "valueTo") or "nan") != REST[prop]:
                f.error(f"launch fan: {_attr(target, 'name')}.{prop} does not end on the still pose")
            start = _attr(group, prop) if group is not None else None
            if start is None or float(start) != float(_attr(anim, "valueFrom") or "nan"):
                f.error(f"launch fan: {_attr(target, 'name')}.{prop} does not start from its group value")
    duration = root / f"{APP_RES}/values-v31/launch_fan.xml"
    declared = None
    if duration.is_file():
        declared = next((int(i.text or 0) for i in ET.parse(duration).getroot().iter("integer")
                         if i.get("name") == "launch_fan_duration"), None)
    if declared != end:
        f.error(f"launch fan: animation ends at {end} ms but launch_fan_duration (values-v31) is {declared}")
    for values in sorted((root / APP_RES).glob("values*/*.xml")):
        text = values.read_text(encoding="utf-8")
        if "windowSplashScreenIconBackgroundColor" in text or "Theme.SplashScreen.IconBackground" in text:
            f.error(f"launch fan: {values.relative_to(root).as_posix()} adds a splash icon background")


def check(root: Path, f: Findings) -> int:
    check_launch_fan(root, f)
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
