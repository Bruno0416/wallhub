#!/usr/bin/env python3
"""Rebuild the WallHub wordmark (outlined) from Plus Jakarta Sans.

Usage: brand_wordmark.py [--out-dir DIR]
Needs fontTools (the repo venv: .tools/venv/bin/python). Also importable: build() returns
(path_d, (x0, y0, x1, y1)) in font units (1000 per em), y down, baseline at y = 0.

Decisions (mirrored in design/brand/logos/wordmark-construction.md):
- Plus Jakarta Sans variable font instanced at wght=700.
- Text "WallHub", exact capitalisation, optical kerning table below, tracking 0.
- Ownable detail: both "l" stems are replaced by capsules with a fully round top end
  (radius = half the stem), echoing the round-ended swatches of the symbol.
"""
import argparse
import pathlib
import sys

from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = pathlib.Path(__file__).resolve().parents[2]
FONT = ROOT / "design/system/typography/fonts/PlusJakartaSans[wght].ttf"
TEXT = "WallHub"
WEIGHT = 700
TRACKING = 0  # font units added after every glyph
# Optical kerning (font units, applied between the pair), tuned by eye on renders.
KERN = {("W", "a"): -34, ("a", "l"): 6, ("l", "l"): 14, ("l", "H"): 18, ("H", "u"): 4, ("u", "b"): 0}
NIGHT = "#0E1A2B"
WHITE = "#FFFFFF"


def fmt(v):
    return ("%.1f" % v).rstrip("0").rstrip(".")


def build():
    font = instantiateVariableFont(TTFont(str(FONT)), {"wght": WEIGHT})
    gs = font.getGlyphSet()
    cmap = font.getBestCmap()
    pen = SVGPathPen(gs, ntos=fmt)
    xmin = ymin = 1e9
    xmax = ymax = -1e9
    x = 0.0
    for i, ch in enumerate(TEXT):
        g = gs[cmap[ord(ch)]]
        tp = TransformPen(pen, (1, 0, 0, -1, x, 0))
        bp = BoundsPen(gs)
        g.draw(bp)
        b = bp.bounds
        if ch == "l":
            # capsule: flat foot on the baseline, round top (r = half stem)
            x0, x1, h = b[0], b[2], b[3]
            r = (x1 - x0) / 2
            tp.moveTo((x0, 0))
            tp.lineTo((x0, h - r))
            # two quarter arcs as cubic curves (k = 0.5523)
            k = 0.5523 * r
            tp.curveTo((x0, h - r + k), (x0 + r - k, h), (x0 + r, h))
            tp.curveTo((x0 + r + k, h), (x1, h - r + k), (x1, h - r))
            tp.lineTo((x1, 0))
            tp.closePath()
            bb = (x0, 0, x1, h)
        else:
            g.draw(tp)
            bb = b
        xmin = min(xmin, x + bb[0])
        xmax = max(xmax, x + bb[2])
        ymin = min(ymin, bb[1])
        ymax = max(ymax, bb[3])
        x += g.width + TRACKING
        if i + 1 < len(TEXT):
            x += KERN.get((ch, TEXT[i + 1]), 0)
    return pen.getCommands(), (xmin, -ymax, xmax, -ymin)


def svg(d, bb, fill, title="WallHub wordmark"):
    x0, y0, x1, y1 = [round(v) for v in bb]
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x0} {y0} {x1 - x0} {y1 - y0}" '
        f'role="img" aria-label="WallHub">\n  <title>{title}</title>\n'
        f'  <path id="wordmark" fill="{fill}" d="{d}"/>\n</svg>\n'
    )


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out-dir", default=str(ROOT / "design/brand/logos"))
    a = ap.parse_args()
    d, bb = build()
    out = pathlib.Path(a.out_dir)
    (out / "wordmark.svg").write_text(svg(d, bb, NIGHT))
    (out / "wordmark-white.svg").write_text(svg(d, bb, WHITE))
    print("bbox", [round(v, 1) for v in bb], file=sys.stderr)


if __name__ == "__main__":
    main()
