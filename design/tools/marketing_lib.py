"""Shared helpers for the WallHub marketing graphics (banners, social preview, release, og-image).

- Text is converted to outlines with fontTools from Plus Jakarta Sans (design/system/typography/fonts/),
  so finished SVGs never need the font. Run with the repo venv: .tools/venv/bin/python.
- Logo artwork is embedded as-is from design/brand/logos/*.svg (nested <svg>, never re-typeset).
- Fan geometry comes from graphics_lib (derived from the master symbol).
"""
import math
import re
import sys
from functools import lru_cache
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import graphics_lib as g
from graphics_lib import NIGHT, MINT, AZURE, VIOLET, LAVENDER, SPARK, STEP, RING_R, END_R, HUB_R, mix, ramp

from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

REPO = g.ROOT.parent
LOGOS = g.ROOT / "brand" / "logos"
FONT = g.ROOT / "system" / "typography" / "fonts" / "PlusJakartaSans[wght].ttf"
PAL = [MINT, AZURE, VIOLET, LAVENDER]


def f(v):
    return ("%.2f" % v).rstrip("0").rstrip(".")


# ----------------------------------------------------------------- text as outlines
@lru_cache(maxsize=None)
def _font(weight):
    return instantiateVariableFont(TTFont(str(FONT)), {"wght": weight})


def text_path(s, size, weight=500, tracking=0.0):
    """Return (path_d, width) for `s`, baseline at y=0, x from 0, size = font size in px.
    tracking in em (e.g. -0.01)."""
    font = _font(weight)
    gs = font.getGlyphSet()
    cmap = font.getBestCmap()
    upm = font["head"].unitsPerEm
    k = size / upm
    pen = SVGPathPen(gs, ntos=lambda v: f(v))
    x = 0.0
    for ch in s:
        gn = cmap.get(ord(ch))
        if gn is None:
            raise ValueError("glyph missing: %r" % ch)
        glyph = gs[gn]
        tp = TransformPen(pen, (k, 0, 0, -k, x, 0))
        glyph.draw(tp)
        x += glyph.width * k + tracking * size + (0.07 * size if ch == ' ' else 0)
    return pen.getCommands(), x - tracking * size


def text_el(s, x, y, size, fill, weight=500, anchor="start", tracking=0.0, opacity=None):
    d, w = text_path(s, size, weight, tracking)
    if anchor == "middle":
        x -= w / 2
    elif anchor == "end":
        x -= w
    op = f' fill-opacity="{opacity}"' if opacity is not None else ""
    return f'  <path transform="translate({f(x)} {f(y)})" d="{d}" fill="{fill}"{op}/>', w


# ----------------------------------------------------------------- embedded logos
def embed(name, x, y, height=None, width=None):
    """Nest a logo SVG from design/brand/logos/ at (x, y). Returns (markup, w, h)."""
    t = (LOGOS / name).read_text()
    vb = [float(v) for v in re.search(r'viewBox="([^"]+)"', t).group(1).split()]
    inner = t.split(">", 1)[1].rsplit("</svg>", 1)[0]
    inner = re.sub(r"\s*<title>.*?</title>", "", inner, flags=re.S)
    if height:
        h = height; w = height * vb[2] / vb[3]
    else:
        w = width; h = width * vb[3] / vb[2]
    return (f'  <svg x="{f(x)}" y="{f(y)}" width="{f(w)}" height="{f(h)}" viewBox="{" ".join(f(v) for v in vb)}">'
            f'{inner}</svg>'), w, h


# ----------------------------------------------------------------- fan geometry
def bloom(cx, cy, scale, hubfill, colfn=None, n=15, rot=0.0, hub=True, opacity=None):
    colfn = colfn or (lambda i: ramp(PAL, i / n, loop=True))
    op = f' fill-opacity="{opacity}"' if opacity is not None else ""
    out = []
    for i in range(n):
        d = g.d_of(g.transform_local(g.SWATCH, rot + i * STEP, scale, cx, cy))
        out.append(f'  <path d="{d}" fill="{colfn(i)}"{op}/>')
    if hub:
        out.append(f'  <circle cx="{f(cx)}" cy="{f(cy)}" r="{f(HUB_R * scale * 0.9)}" fill="{hubfill}"/>')
    return "\n".join(out)


def arcs(cx, cy, rings, fill, opacity=1.0):
    """rings: list of (radius_px, half_width_px, a1, a2). Constant-grammar curved capsules."""
    out = []
    for r, w, a1, a2 in rings:
        d = g.arc_capsule_d(a1, a2, r=r, w=w, tx=cx, ty=cy)
        out.append(f'  <path d="{d}" fill="{fill}" fill-opacity="{opacity}"/>')
    return "\n".join(out)


def svg_doc(W, H, defs, body, title, rx=0):
    clip = ""
    if rx:
        defs += f'\n    <clipPath id="frame"><rect width="{W}" height="{H}" rx="{rx}"/></clipPath>'
        body = f'  <g clip-path="url(#frame)">\n{body}\n  </g>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" '
            f'role="img" aria-label="{title}">\n  <title>{title}</title>\n  <defs>\n{defs}\n  </defs>\n{body}\n</svg>\n')


def lin(id_, stops, x1=0, y1=0, x2=1, y2=0):
    s = "".join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in stops)
    return f'    <linearGradient id="{id_}" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">{s}</linearGradient>'


def rad(id_, cx, cy, r, stops):
    s = "".join(f'<stop offset="{o}" stop-color="{c}" stop-opacity="{a}"/>' for o, c, a in stops)
    return (f'    <radialGradient id="{id_}" cx="{cx}" cy="{cy}" r="{r}" gradientUnits="userSpaceOnUse">{s}'
            f'</radialGradient>')
