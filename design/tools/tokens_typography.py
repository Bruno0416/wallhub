#!/usr/bin/env python3
"""Render design/system/typography/type-scale.png from the type tokens, using the bundled font."""
from __future__ import annotations

import json
import os
import subprocess
import tempfile
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[2]
TOK = json.loads((ROOT / "design/system/tokens/wallhub.tokens.json").read_text())
COL = json.loads((ROOT / "design/system/tokens/colors-data.json").read_text())["light"]
FONT_DIR = ROOT / "design/system/typography/fonts"
OUT_SVG = ROOT / "design/system/typography/type-scale.svg"
OUT_PNG = ROOT / "design/system/typography/type-scale.png"

W = 1700
SAMPLES = {
    "displayLarge": "Wallpapers",
    "displayMedium": "Fondos de pantalla",
    "displaySmall": "Explora sin mezclar",
    "headlineLarge": "Elige un proveedor",
    "headlineMedium": "Your wallpapers, your library",
    "headlineSmall": "Descargas recientes",
    "titleLarge": "Mountain lake at dawn",
    "titleMedium": "Wallhaven · 3840 × 2160",
    "titleSmall": "Resolución y relación de aspecto",
    "bodyLarge": "Guarda tus favoritos en carpetas y descárgalos cuando quieras.",
    "bodyMedium": "Search by colour, sort by views and keep everything on your device.",
    "bodySmall": "Foto de Ana López · Licencia CC0 · 4,2 MB · PNG",
    "labelLarge": "Descargar  ·  Download",
    "labelMedium": "Favoritos  ·  Library",
    "labelSmall": "WALLHAVEN  ·  1 MIN ATRÁS",
}


def main() -> int:
    scale = {k: v for k, v in TOK["typography"]["scale"].items() if not k.startswith("$")}
    p = []
    y = 0
    p.append(f'<rect width="{W}" height="130" fill="{COL["surface"]}"/>')
    p.append(f'<text x="60" y="64" font-family="Plus Jakarta Sans" font-weight="800" font-size="40" fill="{COL["onSurface"]}">Plus Jakarta Sans — WallHub type scale</text>')
    p.append(f'<text x="60" y="98" font-family="Plus Jakarta Sans" font-weight="500" font-size="17" fill="{COL["onSurfaceVariant"]}">Variable wght 200–800, SIL OFL 1.1. Scale: Morph variableBaseline (M3 sizes and line heights, zero tracking). Weights used in the UI: 400, 500, 700.</text>')
    y = 150
    p.append(f'<text x="60" y="{y + 18}" font-family="Plus Jakarta Sans" font-weight="700" font-size="13" fill="{COL["onSurfaceVariant"]}">ROLE</text>')
    p.append(f'<text x="330" y="{y + 18}" font-family="Plus Jakarta Sans" font-weight="700" font-size="13" fill="{COL["onSurfaceVariant"]}">SPECIMEN (ES / EN)</text>')
    p.append(f'<text x="1400" y="{y + 18}" font-family="Plus Jakarta Sans" font-weight="700" font-size="13" fill="{COL["onSurfaceVariant"]}">SIZE / WEIGHT / LINE</text>')
    y += 34
    for role, node in scale.items():
        v = node["$value"]
        size = float(v["fontSize"][:-2])
        lh = node["$extensions"]["wallhub"]["lineHeightDp"]
        row_h = max(lh, 28) + 22
        base = y + 10 + (lh + size * 0.7) / 2 - 2
        p.append(f'<rect x="40" y="{y}" width="{W - 80}" height="{row_h}" rx="14" fill="{COL["surfaceContainerLow"]}"/>')
        p.append(f'<text x="60" y="{y + row_h / 2 + 5}" font-family="Plus Jakarta Sans" font-weight="600" font-size="15" fill="{COL["onSurface"]}">{role}</text>')
        p.append(f'<text x="330" y="{y + row_h / 2 + size * 0.35}" font-family="Plus Jakarta Sans" font-weight="{v["fontWeight"]}" font-size="{size:g}" fill="{COL["onSurface"]}">{escape(SAMPLES[role])}</text>')
        p.append(f'<text x="1400" y="{y + row_h / 2 + 5}" font-family="Plus Jakarta Sans" font-weight="500" font-size="15" fill="{COL["onSurfaceVariant"]}">{size:g} / {v["fontWeight"]} / {lh}</text>')
        y += row_h + 8
    y += 20
    # 200 % specimen
    p.append(f'<text x="60" y="{y + 20}" font-family="Plus Jakarta Sans" font-weight="700" font-size="22" fill="{COL["onSurface"]}">Text scale 200% (bodyMedium 14 → 28, labelLarge 14 → 28): layouts must wrap, not clip</text>')
    y += 40
    p.append(f'<rect x="60" y="{y}" width="520" height="150" rx="16" fill="{COL["surfaceContainerHigh"]}"/>')
    p.append(f'<text x="84" y="{y + 44}" font-family="Plus Jakarta Sans" font-weight="500" font-size="28" fill="{COL["onSurface"]}">Resolución mínima</text>')
    p.append(f'<text x="84" y="{y + 82}" font-family="Plus Jakarta Sans" font-weight="400" font-size="28" fill="{COL["onSurfaceVariant"]}">Solo se muestran las que</text>')
    p.append(f'<text x="84" y="{y + 116}" font-family="Plus Jakarta Sans" font-weight="400" font-size="28" fill="{COL["onSurfaceVariant"]}">el proveedor admite.</text>')
    p.append(f'<rect x="640" y="{y}" width="520" height="150" rx="16" fill="{COL["surfaceContainerHigh"]}"/>')
    p.append(f'<rect x="664" y="{y + 24}" width="210" height="48" rx="24" fill="{COL["primary"]}"/>')
    p.append(f'<text x="769" y="{y + 56}" text-anchor="middle" font-family="Plus Jakarta Sans" font-weight="500" font-size="28" fill="{COL["onPrimary"]}">Descargar</text>')
    p.append(f'<rect x="664" y="{y + 84}" width="260" height="48" rx="24" fill="{COL["secondaryContainer"]}"/>')
    p.append(f'<text x="794" y="{y + 116}" text-anchor="middle" font-family="Plus Jakarta Sans" font-weight="500" font-size="28" fill="{COL["onSecondaryContainer"]}">Añadir a carpeta</text>')
    p.append(f'<text x="1190" y="{y + 40}" font-family="Plus Jakarta Sans" font-weight="400" font-size="15" fill="{COL["onSurfaceVariant"]}">Spanish runs about 25-40% longer than English:</text>')
    p.append(f'<text x="1190" y="{y + 62}" font-family="Plus Jakarta Sans" font-weight="400" font-size="15" fill="{COL["onSurfaceVariant"]}">buttons grow in width, chips wrap, nothing has a fixed height.</text>')
    p.append(f'<text x="1190" y="{y + 92}" font-family="Plus Jakarta Sans" font-weight="400" font-size="15" fill="{COL["onSurfaceVariant"]}">Glyph test: áéíóúñü ¿¡ ÁÉÍÓÚÑÜ «»  × · … – —  0123456789</text>')
    y += 190
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{y}" viewBox="0 0 {W} {y}"><rect width="{W}" height="{y}" fill="{COL["surface"]}"/>'
           + "".join(p) + "</svg>")
    OUT_SVG.write_text(svg)
    with tempfile.TemporaryDirectory() as td:
        conf = Path(td) / "fonts.conf"
        conf.write_text(f'<?xml version="1.0"?><fontconfig><dir>{FONT_DIR}</dir><cachedir>{td}/cache</cachedir></fontconfig>')
        subprocess.run(["rsvg-convert", "-o", str(OUT_PNG), str(OUT_SVG)], check=True, env=dict(os.environ, FONTCONFIG_FILE=str(conf)))
    print("wrote", OUT_PNG.relative_to(ROOT))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
