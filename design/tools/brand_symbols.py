#!/usr/bin/env python3
"""Generate the symbol family and the lockups from the master symbol.svg.

The master (design/brand/logos/symbol.svg) is read, never written: swatch path data and colours
are parsed from it. Run with the repo venv Python (needs fontTools through brand_wordmark).

Outputs (design/brand/logos/): symbol-transparent, symbol-light, symbol-mono-black,
symbol-mono-white, symbol-grayscale, lockup-horizontal-{light,dark}, lockup-vertical-{light,dark},
lockup-compact, lockup-mono-{black,white}.
"""
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import brand_wordmark as wm  # noqa: E402

LOGOS = wm.ROOT / "design/brand/logos"
NS = "{http://www.w3.org/2000/svg}"

# Tight square crop around the foreground ink (raster-measured on the master at 20 px/unit):
# ink bbox x 28.20..83.70, y 29.55..80.35 (centre 55.95, 54.95). Crop = 60 x 60 about the centre.
INK_W, INK_H = 55.5, 50.8
CX, CY = 55.95, 54.95
CROP = 60.0
CROP_VB = f"{CX - CROP / 2:.2f} {CY - CROP / 2:.2f} {CROP:g} {CROP:g}"
SWATCH_W = 17.48  # 2 x end radius 8.74
BLACK, WHITE = "#000000", "#FFFFFF"


def read_master():
    root = ET.parse(LOGOS / "symbol.svg").getroot()
    fg = [g for g in root.iter(NS + "g") if g.get("id") == "foreground"][0]
    sw = []
    for e in fg:
        tag = e.tag.replace(NS, "")
        if tag == "path":
            sw.append((e.get("id"), e.get("d"), e.get("fill")))
        elif tag == "circle":
            hub = dict(e.attrib)
    bg = [g for g in root.iter(NS + "g") if g.get("id") == "background"][0][0].get("fill")
    return sw, hub, bg


SW, HUB, NIGHT = read_master()
assert NIGHT.upper() == wm.NIGHT


def luma_gray(hexc):
    r, g, b = (int(hexc[i:i + 2], 16) for i in (1, 3, 5))
    v = round(0.2126 * r + 0.7152 * g + 0.0722 * b)
    return "#%02X%02X%02X" % (v, v, v)


def mark(fills, hub_fill, indent="  "):
    """Foreground group markup. fills: list of 4 colours."""
    out = [f'{indent}<g id="symbol">']
    for (i, d, _), f in zip(SW, fills):
        out.append(f'{indent}  <path id="{i}" fill="{f}" d="{d}"/>')
    out.append(f'{indent}  <circle id="hub" cx="{HUB["cx"]}" cy="{HUB["cy"]}" r="{HUB["r"]}" fill="{hub_fill}"/>')
    out.append(f"{indent}</g>")
    return "\n".join(out)


def master_fills():
    return [s[2] for s in SW]


VARIANTS = {
    "transparent": (master_fills(), WHITE, "WallHub symbol, for dark surfaces"),
    "light": (master_fills(), NIGHT, "WallHub symbol, for light surfaces"),
    "mono-black": ([BLACK] * 4, BLACK, "WallHub symbol, one colour black"),
    "mono-white": ([WHITE] * 4, WHITE, "WallHub symbol, one colour white"),
    "grayscale": ([luma_gray(f) for f in master_fills()], NIGHT, "WallHub symbol, greyscale for light surfaces"),
}


def symbol_svg(name):
    fills, hub, title = VARIANTS[name]
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{CROP_VB}" role="img" aria-label="WallHub">\n'
            f"  <title>{title}</title>\n{mark(fills, hub)}\n</svg>\n")


WD, WBB = wm.build()
WX0, WY0, WX1, WY1 = WBB
WW = WX1 - WX0
CAP = 745.0


def lockup(kind, fills, hub, word_fill, title):
    """Compose in wordmark font units (1000/em, y down, baseline 0)."""
    if kind == "horizontal":
        s = 1.7 * CAP / INK_H  # symbol ink height = 1.7 x cap height
        gap = 1.5 * HUB_D * s
        sw, sh = INK_W * s, INK_H * s
        x0, y0 = 0.0, -CAP / 2 - sh / 2  # symbol centred on the cap-height middle
        wx = x0 + sw + gap - WX0
        top = min(y0, WY0)
        bot = max(y0 + sh, WY1)
        w = wx + WX1
        body = (f'  <g transform="translate({x0 - (CX - INK_W / 2) * s:.2f} {y0 - (CY - INK_H / 2) * s:.2f}) scale({s:.4f})">\n'
                f"{mark(fills, hub, '    ')}\n  </g>\n"
                f'  <path id="wordmark" transform="translate({wx:.2f} 0)" fill="{word_fill}" d="{WD}"/>\n')
        vb = (0, top, w, bot - top)
    elif kind == "vertical":
        s = 0.62 * WW / INK_W
        gap = 1.0 * SWATCH_W * s
        sw, sh = INK_W * s, INK_H * s
        w = WW
        x0 = (w - sw) / 2
        y0 = -CAP - gap - sh
        body = (f'  <g transform="translate({x0 - (CX - INK_W / 2) * s:.2f} {y0 - (CY - INK_H / 2) * s:.2f}) scale({s:.4f})">\n'
                f"{mark(fills, hub, '    ')}\n  </g>\n"
                f'  <path id="wordmark" transform="translate({-WX0:.2f} 0)" fill="{word_fill}" d="{WD}"/>\n')
        vb = (0, y0, w, WY1 - y0)
    else:  # compact: rounded night tile carrying the mark + wordmark
        th = 1.7 * CAP  # tile height
        gap = 0.5 * CAP
        k = th / 108.0  # tile is the master 108 canvas scaled
        s = k * 1.25  # mark enlarged 1.25x inside the tile
        tile = (f'  <rect id="tile" width="{th:.2f}" height="{th:.2f}" rx="{24 * k:.2f}" fill="{NIGHT}" '
                f'x="0" y="{-CAP / 2 - th / 2:.2f}"/>\n')
        mx = th / 2 - CX * s
        my = -CAP / 2 - CY * s
        body = (tile + f'  <g transform="translate({mx:.2f} {my:.2f}) scale({s:.4f})">\n'
                f"{mark(fills, hub, '    ')}\n  </g>\n"
                f'  <path id="wordmark" transform="translate({th + gap - WX0:.2f} 0)" fill="{word_fill}" d="{WD}"/>\n')
        top = -CAP / 2 - th / 2
        vb = (0, top, th + gap + WW, max(th / 2 - CAP / 2, WY1) - top)
    x, y, w_, h_ = vb
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x:.0f} {y:.0f} {w_:.0f} {h_:.0f}" role="img" '
            f'aria-label="WallHub">\n  <title>{title}</title>\n{body}</svg>\n')


HUB_D = 2 * float(HUB["r"])


def tile_svg(scale=1.45):
    """Rounded night tile (108 canvas, rx 24) carrying the mark; used for favicons only."""
    k = scale
    tx, ty = 54 - CX * k, 54 - CY * k
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">\n'
            f'  <rect width="108" height="108" rx="24" fill="{NIGHT}"/>\n'
            f'  <g transform="translate({tx:.2f} {ty:.2f}) scale({k})">\n{mark(master_fills(), WHITE, "    ")}\n  </g>\n</svg>\n')


def main():
    if len(sys.argv) > 2 and sys.argv[1] == "--tile":
        pathlib.Path(sys.argv[2]).write_text(tile_svg())
        return
    for n in VARIANTS:
        (LOGOS / f"symbol-{n}.svg").write_text(symbol_svg(n))
    mf = master_fills()
    L = {
        "lockup-horizontal-light": ("horizontal", mf, NIGHT, wm.NIGHT),
        "lockup-horizontal-dark": ("horizontal", mf, WHITE, WHITE),
        "lockup-vertical-light": ("vertical", mf, NIGHT, wm.NIGHT),
        "lockup-vertical-dark": ("vertical", mf, WHITE, WHITE),
        "lockup-compact": ("compact", mf, WHITE, wm.NIGHT),
        "lockup-mono-black": ("horizontal", [BLACK] * 4, BLACK, BLACK),
        "lockup-mono-white": ("horizontal", [WHITE] * 4, WHITE, WHITE),
    }
    for name, (kind, fills, hub, wf) in L.items():
        (LOGOS / f"{name}.svg").write_text(lockup(kind, fills, hub, wf, f"WallHub logo ({name.replace('lockup-', '')})"))


if __name__ == "__main__":
    main()
