#!/usr/bin/env python3
"""Build the store-screenshot QA gallery (fixture server FIXTURE_GALLERY) from the curated artworks.

Usage: python3 -I design/tools/store_gallery.py ART_DIR OUT_DIR
ART_DIR holds open-collections/ and revoy-blender/, each with the original files (downloaded from
the file_url of each work in design/marketing/store/image-credits.json, named as in SELECTION) and
a candidates.json with their provenance records.
Writes OUT_DIR/{full,large,small}/<id>.jpg (1080x1920, 540x960, 270x480 portrait crops) and
OUT_DIR/gallery.json (items in feed order, with tags, palette, author, licence and provenance).
"""
import json
import subprocess
import sys
from pathlib import Path

# (candidate file, id, horizontal focus 0..1 for the 9:16 crop, tags). Order = feed order.
SELECTION = [
    ("rb-10.jpg", "a01", 0.5, ["fantasy", "illustration", "sky"]),
    ("oc-12.jxl", "a02", 0.5, ["abstract", "3d"]),
    ("rb-21.jpg", "a03", 0.5, ["scifi", "cyberpunk", "city", "illustration"]),
    ("oc-21.jpg", "a04", 0.5, ["space", "nebula"]),
    ("rb-15.jpg", "a05", 0.5, ["fantasy", "landscape", "castle"]),
    ("oc-14.jxl", "a06", 0.5, ["abstract", "3d"]),
    ("rb-04.jpg", "a07", 0.5, ["fantasy", "dragon", "night", "illustration"]),
    ("oc-01.jxl", "a08", 0.5, ["landscape", "illustration", "night"]),
    ("rb-13.jpg", "a09", 0.5, ["illustration", "anime", "rain"]),
    ("oc-23.jpg", "a10", 0.5, ["space", "nebula", "landscape"]),
    ("rb-26.png", "a11", 0.5, ["fantasy", "dragon"]),
    ("oc-05.jxl", "a12", 0.5, ["abstract", "3d"]),
    ("rb-03.jpg", "a13", 0.42, ["fantasy", "city", "rain", "illustration"]),
    ("oc-09.jxl", "a14", 0.5, ["landscape", "mountain", "abstract"]),
    ("rb-06.jpg", "a15", 0.5, ["fantasy", "dragon", "illustration"]),
    ("oc-13.jxl", "a16", 0.5, ["abstract", "3d"]),
    ("rb-23.jpg", "a17", 0.5, ["fantasy", "scifi", "landscape"]),
    ("oc-22.jpg", "a18", 0.5, ["space", "nebula"]),
    ("rb-01.jpg", "a19", 0.5, ["fantasy", "illustration", "lake"]),
    ("oc-16.jxl", "a20", 0.5, ["abstract", "3d"]),
    ("rb-27.png", "a21", 0.5, ["fantasy", "city", "landscape"]),
    ("rb-02.jpg", "a22", 0.5, ["fantasy", "illustration", "fire"]),
    ("oc-04.jxl", "a23", 0.5, ["abstract", "3d"]),
    ("rb-07.jpg", "a24", 0.62, ["fantasy", "landscape", "winter", "forest"]),
    ("oc-31.jpg", "a25", 0.5, ["scifi", "city", "illustration"]),
    ("rb-09.jpg", "a26", 0.5, ["fantasy", "landscape", "mountain"]),
    ("oc-19.jxl", "a27", 0.5, ["abstract", "3d"]),
    ("rb-14.jpg", "a28", 0.36, ["fantasy", "landscape", "forest", "nature"]),
    ("oc-33.jpg", "a29", 0.5, ["scifi", "space"]),
    ("rb-16.jpg", "a30", 0.5, ["fantasy", "landscape", "castle"]),
    ("oc-08.jxl", "a31", 0.5, ["abstract", "3d"]),
    ("rb-19.jpg", "a32", 0.5, ["fantasy", "forest", "illustration"]),
    ("rb-22.jpg", "a33", 0.5, ["surreal", "illustration"]),
    ("oc-02.jxl", "a34", 0.6, ["landscape", "illustration", "mountain"]),
    ("rb-20.jpg", "a35", 0.5, ["fantasy", "forest", "illustration"]),
    ("rb-18.jpg", "a36", 0.5, ["abstract", "illustration"]),
    ("rb-25.jpg", "a37", 0.5, ["landscape", "autumn", "forest", "illustration"]),
    ("rb-05.jpg", "a38", 0.5, ["fantasy", "night", "illustration"]),
]
SIZES = {"full": (1080, 1920), "large": (540, 960), "small": (270, 480)}
DIRS = {"oc": "open-collections", "rb": "revoy-blender"}


def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


def palette(path):
    out = run("magick", str(path), "-resize", "96x", "-colors", "6", "-format", "%c", "histogram:info:-")
    rows = []
    for line in out.splitlines():
        count, _, rest = line.strip().partition(":")
        hexes = [w for w in rest.split() if w.startswith("#")]
        if hexes:
            rows.append((int(count), hexes[0][:7].lower()))
    return [h for _, h in sorted(rows, reverse=True)[:5]]


def main(art, out):
    art, out = Path(art), Path(out)
    meta = {}
    for d in DIRS.values():
        for c in json.loads((art / d / "candidates.json").read_text()):
            meta[c["file"]] = c
    for size in SIZES:
        (out / size).mkdir(parents=True, exist_ok=True)
    items = []
    for src, ident, focus, tags in SELECTION:
        c = meta[src]
        path = art / DIRS[src[:2]] / src
        w, h = (int(v) for v in run("magick", "identify", "-format", "%w %h", f"{path}[0]").split())
        cw, ch = (w, round(w * 16 / 9)) if w / h < 9 / 16 else (round(h * 9 / 16), h)
        x = min(max(round(focus * w - cw / 2), 0), w - cw)
        y = (h - ch) // 2
        name = f"{ident}.jpg"
        for size, (tw, th) in SIZES.items():
            run("magick", f"{path}[0]", "-crop", f"{cw}x{ch}+{x}+{y}", "+repage", "-colorspace", "sRGB",
                "-resize", f"{tw}x{th}!", "-strip", "-quality", "90", str(out / size / name))
        items.append({
            "id": ident, "file": name, "tags": tags, "colors": palette(out / "small" / name),
            "title": c["title"], "author": c["author"], "licence": c["licence"],
            "licence_url": c["licence_url"], "source_page": c["source_page"], "file_url": c["file_url"],
            "evidence": c.get("evidence"), "attribution_required": c.get("attribution_required"),
            "checked": c.get("checked"), "wallhaven_match": c.get("wallhaven_match"),
            "original_size": [w, h], "crop": [cw, ch, x, y], "width": 1080, "height": 1920,
            "modification": f"cropped to 9:16 ({cw}x{ch} at {x},{y} of {w}x{h}) and resized to 1080x1920",
            "candidate": src,
        })
        print(ident, src, w, h, "->", cw, ch, x, y)
    (out / "gallery.json").write_text(json.dumps({
        "note": "Store-screenshot QA gallery: openly licensed artworks (CC BY, CC BY-SA), each with its "
                "author, licence and source. Not provider content.",
        "items": items}, indent=1, ensure_ascii=False))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
