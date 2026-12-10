#!/usr/bin/env python3
"""Render design/system/tokens/colors-overview.png (and .svg) from the resolved tokens.

    python3 design/tools/tokens_build.py      # produces colors-data.json first
    python3 design/tools/tokens_overview.py   # writes the SVG and rasterises it with rsvg-convert

The bundled Plus Jakarta Sans files are exposed to rsvg-convert through a temporary fontconfig file,
so the sheet is drawn with the real UI font without installing anything on the system.
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path
from xml.sax.saxutils import escape

sys.path.insert(0, str(Path(__file__).resolve().parent))
import tokens_hct as hct  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
DATA = json.loads((ROOT / "design/system/tokens/colors-data.json").read_text())
OUT_SVG = ROOT / "design/system/tokens/colors-overview.svg"
OUT_PNG = ROOT / "design/system/tokens/colors-overview.png"
FONT_DIR = ROOT / "design/system/typography/fonts"

W = 1800
FONT = "Plus Jakarta Sans"


def on(hexc: str) -> str:
    return "#0B0D12" if hct.contrast(hexc, "#0B0D12") >= hct.contrast(hexc, "#FFFFFF") else "#FFFFFF"


class S:
    def __init__(self):
        self.p = []

    def add(self, s):
        self.p.append(s)

    def rect(self, x, y, w, h, fill, rx=0, stroke=None, sw=1, extra=""):
        st = f' stroke="{stroke}" stroke-width="{sw}"' if stroke else ""
        self.add(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}"{st} {extra}/>')

    def text(self, x, y, t, size=14, fill="#1A1C1F", weight=400, anchor="start", extra=""):
        self.add(f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{fill}" '
                 f'text-anchor="{anchor}" {extra}>{escape(t)}</text>')


def main() -> int:
    s = S()
    brand, pal, light, dark = DATA["brand"], DATA["palette"], DATA["light"], DATA["dark"]
    y = 0
    # --- header
    s.rect(0, 0, W, 120, brand["night"])
    s.text(60, 62, "WallHub colour system", 38, "#FFFFFF", 800)
    s.text(60, 94, "Brand (immutable)  >  tonal ramps (HCT)  >  light and dark roles  >  usage", 17, "#B8A1FF", 500)
    for i, n in enumerate(["mint", "azure", "violet", "lavender", "spark"]):
        s.rect(W - 60 - (5 - i) * 56, 40, 44, 44, brand[n], 14)
    y = 160

    # --- brand
    s.text(60, y, "1  Brand colours (immutable, from symbol.svg)", 22, "#1A1C1F", 700)
    y += 24
    names = ["night", "mint", "azure", "violet", "lavender", "spark"]
    roles = {"night": "Icon tile / neutral tint", "mint": "Tertiary family", "azure": "Secondary family",
             "violet": "Primary family (light)", "lavender": "Primary family (dark)", "spark": "Hub dot"}
    cw = (W - 120 - 5 * 20) / 6
    for i, n in enumerate(names):
        x = 60 + i * (cw + 20)
        c = brand[n]
        h_, c_, t_ = hct.hex_to_hct(c)
        s.rect(x, y, cw, 150, c, 22, stroke="#C6C6CB" if n == "spark" else None)
        s.text(x + 20, y + 40, n, 22, on(c), 700)
        s.text(x + 20, y + 68, c, 17, on(c), 500)
        s.text(x + 20, y + 112, f"H{h_:.0f}  C{c_:.0f}  T{t_:.0f}", 14, on(c), 500)
        s.text(x + 20, y + 134, roles[n], 13, on(c), 500)
    y += 190

    # --- ramps
    s.text(60, y, "2  Tonal ramps (primary from violet/lavender, secondary from azure, tertiary from mint, neutrals from night)", 22, "#1A1C1F", 700)
    y += 20
    tones = ["0", "10", "20", "30", "40", "50", "60", "70", "80", "90", "95", "98", "100"]
    rows = [("primary", "Primary  H297"), ("secondary", "Secondary  H265"), ("tertiary", "Tertiary  H175"), ("neutral", "Neutral  H260 C8"),
            ("neutralVariant", "Neutral variant  C13"), ("error", "Error"), ("success", "Success"), ("warning", "Warning"), ("info", "Info")]
    lw = 190
    tw = (W - 120 - lw) / len(tones)
    for i, t in enumerate(tones):
        s.text(60 + lw + i * tw + tw / 2, y + 22, t, 13, "#5A5E67", 600, "middle")
    y += 32
    for key, label in rows:
        s.text(60, y + 28, label, 15, "#1A1C1F", 600)
        for i, t in enumerate(tones):
            c = pal[f"{key}.{t}"]
            s.rect(60 + lw + i * tw, y, tw - 4, 40, c, 8, stroke="#C6C6CB" if t in ("98", "100") else None, sw=0.7)
        y += 48
    y += 20

    # --- role panels
    def panel(x, y0, w, sc, title, scheme_name):
        bg = sc["surface"]
        s.rect(x, y0, w, 840, bg, 28, stroke=sc["outlineVariant"])
        s.text(x + 28, y0 + 44, title, 22, sc["onSurface"], 700)
        s.text(x + 28, y0 + 68, "Roles from color." + scheme_name + " (MorphColorScheme)", 13, sc["onSurfaceVariant"], 500)
        # accent pairs
        pairs = [("primary", "onPrimary"), ("primaryContainer", "onPrimaryContainer"), ("secondary", "onSecondary"),
                 ("secondaryContainer", "onSecondaryContainer"), ("tertiary", "onTertiary"), ("tertiaryContainer", "onTertiaryContainer"),
                 ("error", "onError"), ("errorContainer", "onErrorContainer")]
        pw = (w - 56 - 3 * 12) / 4
        for i, (a, b) in enumerate(pairs):
            px = x + 28 + (i % 4) * (pw + 12)
            py = y0 + 92 + (i // 4) * 76
            s.rect(px, py, pw, 64, sc[a], 14)
            s.text(px + 14, py + 26, a, 13, sc[b], 700)
            s.text(px + 14, py + 46, sc[a], 12, sc[b], 500)
        # surface ladder
        sy = y0 + 260
        s.text(x + 28, sy, "Surface ladder (neutral, tinted from Night)", 14, sc["onSurfaceVariant"], 600)
        ladder = ["surfaceDim", "surface", "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest"]
        lw2 = (w - 56 - 6 * 6) / 7
        for i, n in enumerate(ladder):
            s.rect(x + 28 + i * (lw2 + 6), sy + 12, lw2, 56, sc[n], 10, stroke=sc["outlineVariant"], sw=1)
            s.text(x + 28 + i * (lw2 + 6) + lw2 / 2, sy + 86, n.replace("surface", "").replace("Container", "C") or "base", 10, sc["onSurfaceVariant"], 500, "middle")
        # mini UI mock
        my = y0 + 380
        s.text(x + 28, my, "In context: colour only on actions and selection", 14, sc["onSurfaceVariant"], 600)
        mx, mw = x + 28, w - 56
        s.rect(mx, my + 14, mw, 330, sc["surface"], 18, stroke=sc["outlineVariant"])
        s.text(mx + 20, my + 50, "Wallhaven", 20, sc["onSurface"], 700)
        s.text(mx + 20, my + 70, "Explore · 1,248 results", 12, sc["onSurfaceVariant"], 500)
        # chips
        cx = mx + 20
        for i, (lbl, sel) in enumerate([("Latest", True), ("Top", False), ("Random", False), ("Resolution", False)]):
            cw_ = 20 + len(lbl) * 8 + (22 if sel else 0)
            if sel:
                s.rect(cx, my + 88, cw_, 32, sc["secondaryContainer"], 10)
                s.text(cx + 34, my + 109, lbl, 13, sc["onSecondaryContainer"], 600)
                s.add(f'<path d="M{cx + 12} {my + 104} l4 4 l8 -9" fill="none" stroke="{sc["onSecondaryContainer"]}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>')
            else:
                s.rect(cx, my + 88, cw_, 32, "none", 10, stroke=sc["outlineVariant"], sw=1.2)
                s.text(cx + 12, my + 109, lbl, 13, sc["onSurfaceVariant"], 600)
            cx += cw_ + 8
        # wallpaper tiles (stand-ins: gradients), the protagonists
        tiles = [("#1B2A52", "#6F4DD1"), ("#0F5E55", "#3DDBB5"), ("#2B3A67", "#F2A56B"), ("#3A1E5C", "#B8A1FF"), ("#10243D", "#4F8BF0"), ("#5A2A4A", "#F28BA8")]
        tw_ = (mw - 40 - 2 * 8) / 3
        for i, (c1, c2) in enumerate(tiles):
            gx = mx + 20 + (i % 3) * (tw_ + 8)
            gy = my + 134 + (i // 3) * 90
            gid = f"g{scheme_name}{i}"
            s.add(f'<defs><linearGradient id="{gid}" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{c1}"/><stop offset="1" stop-color="{c2}"/></linearGradient></defs>')
            s.rect(gx, gy, tw_, 82, f"url(#{gid})", 12)
            if i == 1:
                s.rect(gx + tw_ - 30, gy + 8, 22, 22, "#000000", 11, extra='fill-opacity="0.62"')
                s.add(f'<path d="M{gx + tw_ - 19} {gy + 24} l-5 -4.5 a3 3 0 0 1 5 -3.5 a3 3 0 0 1 5 3.5 z" fill="#F9F9FE"/>')
        # FAB
        s.rect(mx + mw - 74, my + 14 + 330 - 70, 56, 56, sc["primaryContainer"], 18)
        s.text(mx + mw - 46, my + 14 + 330 - 34, "+", 30, sc["onPrimaryContainer"], 600, "middle")
        # buttons
        by = my + 370
        s.rect(mx, by, 150, 44, sc["primary"], 22)
        s.text(mx + 75, by + 28, "Download", 15, sc["onPrimary"], 700, "middle")
        s.rect(mx + 162, by, 120, 44, "none", 22, stroke=sc["outline"], sw=1.4)
        s.text(mx + 222, by + 28, "Folder", 15, sc["primary"], 700, "middle")
        s.text(mx + 300, by + 28, "Disabled", 15, sc["onSurface"], 500, extra='fill-opacity="0.38"')

    half = (W - 120 - 40) / 2
    s.text(60, y, "3  Roles in context (light and dark)", 22, "#1A1C1F", 700)
    y += 24
    panel(60, y, half, light, "Light", "light")
    panel(60 + half + 40, y, half, dark, "Dark", "dark")
    y += 890

    # --- proportions
    s.text(60, y, "4  Usage proportions (guideline 70 / 20 / 10)", 22, "#1A1C1F", 700)
    y += 24
    bw = W - 120
    segs = [(0.70, light["surface"], "70%  Surfaces: wallpapers and tonal neutral surfaces", light["onSurface"]),
            (0.20, light["surfaceContainerHighest"], "20%  Neutral text and outlines", light["onSurface"]),
            (0.10, light["primary"], "10%  Accent", light["onPrimary"])]
    x = 60
    for f, c, lbl, tc in segs:
        s.rect(x, y, bw * f - 4, 76, c, 14, stroke="#C6C6CB", sw=0.8)
        s.text(x + 18, y + 44, lbl, 15 if f > 0.15 else 13, tc, 600)
        x += bw * f
    y += 100
    s.text(60, y, "Brand colours at full strength appear only in the symbol and promotional graphics. Wallpaper-extracted colours never restyle the UI.", 14, "#5A5E67", 500)
    y += 40
    s.add(f'<!-- height {y} -->')

    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{y}" viewBox="0 0 {W} {y}">'
           f'<rect width="{W}" height="{y}" fill="#FFFFFF"/>' + "".join(s.p) + "</svg>")
    OUT_SVG.write_text(svg)

    with tempfile.TemporaryDirectory() as td:
        conf = Path(td) / "fonts.conf"
        conf.write_text(f'<?xml version="1.0"?><fontconfig><dir>{FONT_DIR}</dir><cachedir>{td}/cache</cachedir></fontconfig>')
        env = dict(os.environ, FONTCONFIG_FILE=str(conf))
        subprocess.run(["rsvg-convert", "-o", str(OUT_PNG), str(OUT_SVG)], check=True, env=env)
    print("wrote", OUT_PNG.relative_to(ROOT), "height", y)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
