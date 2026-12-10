#!/usr/bin/env python3
"""Render design/brand/exports/wallhub-logo-misuse-sheet.png (correct and incorrect uses).

Needs rsvg-convert. The intermediate SVG sheet uses <text> labels and a filter for the shadow
example, so it is rendered to PNG and discarded; it is never a delivered logo file.
"""
import pathlib
import subprocess
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import brand_symbols as b  # noqa: E402

OUT = b.wm.ROOT / "design/brand/exports/wallhub-logo-misuse-sheet.png"
W, H, LAB = 360, 300, 44
N, NIGHT = b.NIGHT, b.NIGHT
mf = b.master_fills()


def sym(fills, hub, size=150):
    k = size / b.CROP
    return (f'<g transform="scale({k:.4f}) translate({-(b.CX - 30):.2f} {-(b.CY - 30):.2f})">'
            f'{b.mark(fills, hub, "")}</g>')


def lockup_h(wf, hub, fills=None, scale=0.034):
    # horizontal lockup artwork drawn inline: mark + outlined wordmark
    s = 1.7 * b.CAP / b.INK_H
    gap = 1.5 * b.HUB_D * s
    wx = b.INK_W * s + gap - b.WX0
    tx = -(b.CX - b.INK_W / 2) * s
    ty = -b.CAP / 2 - b.INK_H * s / 2 - (b.CY - b.INK_H / 2) * s
    g = (f'<g transform="scale({scale}) translate(0 {b.CAP * 1.0})">'
         f'<g transform="translate({tx:.1f} {ty:.1f}) scale({s:.3f})">{b.mark(fills or mf, hub, "")}</g>'
         f'<path transform="translate({wx:.1f} 0)" fill="{wf}" d="{b.WD}"/></g>')
    return g


tiles = []  # (label, ok, bg, inner svg, extra)


def add(label, ok, bg, inner):
    tiles.append((label, ok, bg, inner))


cx = lambda g, w=150, h=150: f'<g transform="translate({(W - w) / 2} {(H - LAB - h) / 2})">{g}</g>'
cl = lambda g, w=300, h=70: f'<g transform="translate({(W - w) / 2} {(H - LAB - h) / 2})">{g}</g>'

add("Light surface: symbol-light", True, "#FFFFFF", cx(sym(mf, N)))
add("Dark surface: symbol-transparent", True, N, cx(sym(mf, "#FFFFFF")))
add("One colour: mono-black", True, "#FFFFFF", cx(sym([b.BLACK] * 4, b.BLACK)))
add("Reversed on violet: mono-white", True, "#6F4DD1", cx(sym([b.WHITE] * 4, b.WHITE)))
add("stretch or squash", False, "#FFFFFF",
    f'<g transform="translate(20 20) scale(1.7 1)">{sym(mf, N)}</g>')
add("rotate or tilt", False, "#FFFFFF",
    f'<g transform="rotate(22 180 128)">{cx(sym(mf, N))}</g>')
add("reorder or recolour", False, "#FFFFFF",
    cx(sym(["#B8A1FF", "#6F4DD1", "#4F8BF0", "#3DDBB5"], "#E5484D")))
add("add shadows or outlines", False, "#FFFFFF",
    '<defs><filter id="sh"><feDropShadow dx="4" dy="6" stdDeviation="5" flood-color="#000" flood-opacity=".6"/></filter></defs>'
    f'<g filter="url(#sh)">{cx(sym(mf, N))}</g>')
add("dark version on light", False, "#FFFFFF", cx(sym(mf, "#FFFFFF")))
add("place on a similar colour", False, "#B8A1FF", cx(sym(mf, N)))
add("retype the wordmark", False, "#FFFFFF",
    cx(sym(mf, N, 90), 90, 90).replace("<g transform", '<g transform', 1)
    + f'<text x="{W / 2}" y="{(H - LAB) / 2 + 85}" text-anchor="middle" font-family="Georgia, serif" font-style="italic" '
      f'font-size="46" fill="{N}">wallhub</text>')
add("crowd it at the edge", False, "#FFFFFF",
    f'<g transform="translate(10 {(H - LAB) / 2 - 12})">{lockup_h(N, N, scale=0.056)}</g>'
    f'<rect x="0" y="12" width="{W}" height="{H - LAB - 26}" fill="none" stroke="#E5484D" stroke-width="3" stroke-dasharray="6 4"/>')

COLS = 4
rows = (len(tiles) + COLS - 1) // COLS
parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{COLS * W}" height="{rows * H}" viewBox="0 0 {COLS * W} {rows * H}">',
         '<rect width="100%" height="100%" fill="#E9ECF2"/>']
for i, (label, ok, bg, inner) in enumerate(tiles):
    x, y = (i % COLS) * W, (i // COLS) * H
    col = "#1E8E5A" if ok else "#C23A3A"
    parts.append(f'<g transform="translate({x} {y})"><rect x="6" y="6" width="{W - 12}" height="{H - 12}" rx="14" fill="{bg}"/>'
                 f'<clipPath id="c{i}"><rect x="6" y="6" width="{W - 12}" height="{H - LAB - 6}" rx="14"/></clipPath>'
                 f'<g clip-path="url(#c{i})">{inner}</g>'
                 f'<rect x="6" y="{H - LAB}" width="{W - 12}" height="{LAB - 6}" rx="14" fill="#FFFFFF"/>'
                 f'<circle cx="26" cy="{H - LAB / 2 - 3 + 3}" r="8" fill="{col}"/>'
                 f'<text x="44" y="{H - LAB / 2 + 2}" font-family="DejaVu Sans, sans-serif" font-size="13" fill="#0E1A2B">'
                 f'{"DO" if ok else "DON\'T"}: {label}</text></g>')
parts.append("</svg>")
with tempfile.TemporaryDirectory() as t:
    p = pathlib.Path(t) / "sheet.svg"
    p.write_text("\n".join(parts))
    subprocess.run(["rsvg-convert", "-z", "1", str(p), "-o", str(OUT)], check=True)
print("wrote", OUT)
