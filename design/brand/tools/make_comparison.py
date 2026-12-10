#!/usr/bin/env python3
"""Build the side-by-side comparison sheet for a logo round.

Usage: make_comparison.py <round-dir> [CANDIDATE ...]

Reads <round-dir>/<X>/symbol.svg and symbol-mono.svg for each candidate and writes
<round-dir>/comparison.svg (self-contained: inline vector content only, no <image>, no
external references) and comparison.png (rendered with rsvg-convert).

Every candidate is shown at the same scale and on the same neutral backgrounds:
full-colour icon in circle, rounded-square and squircle masks, the bare foreground on light
and dark surfaces, the monochrome layer as a themed icon (light and dark), and actual-size
renders at 48, 32 and 24 px.
"""

from __future__ import annotations

import math
import re
import subprocess
import sys
from pathlib import Path

CELL = 300  # column width per candidate
LABEL_W = 220  # left label column
ICON = 160  # large icon size in px
THEMED = {"light": ("#DCE3F5", "#1F3A6B"), "dark": ("#1F2A3D", "#C9D7F2")}
SURFACE_LIGHT = "#F4F3EF"
SURFACE_DARK = "#121218"
TEXT = "#2A2A2E"
FONT = "font-family='DejaVu Sans, sans-serif'"


def inner(svg_text: str) -> str:
    """Return the children of the root <svg> element."""
    body = re.sub(r"<\?xml[^>]*>", "", svg_text)
    body = re.sub(r"<!--.*?-->", "", body, flags=re.S)
    start = body.index(">", body.index("<svg")) + 1
    end = body.rindex("</svg>")
    return body[start:end].strip()


def prefix_ids(fragment: str, prefix: str) -> str:
    """Make ids unique inside the combined document."""
    ids = set(re.findall(r'id="([^"]+)"', fragment))
    for old in sorted(ids, key=len, reverse=True):
        new = f"{prefix}-{old}"
        fragment = fragment.replace(f'id="{old}"', f'id="{new}"')
        fragment = fragment.replace(f"url(#{old})", f"url(#{new})")
        fragment = fragment.replace(f'href="#{old}"', f'href="#{new}"')
    return fragment


def strip_group(fragment: str, group_id: str) -> str:
    """Remove a <g id=...>...</g> group (non-nested content assumed, as produced by the brief)."""
    return re.sub(rf'<g id="{group_id}"[^>]*>.*?</g>', "", fragment, count=1, flags=re.S)


def recolour_mono(fragment: str) -> str:
    return re.sub(r'fill="#0{3}(?:0{3})?"', 'fill="currentColor"', fragment)


def squircle_path(x: float, y: float, size: float, n: float = 4.0, steps: int = 96) -> str:
    cx, cy, r = x + size / 2, y + size / 2, size / 2
    pts = []
    for i in range(steps):
        t = 2 * math.pi * i / steps
        c, s = math.cos(t), math.sin(t)
        px = cx + r * math.copysign(abs(c) ** (2 / n), c)
        py = cy + r * math.copysign(abs(s) ** (2 / n), s)
        pts.append(f"{px:.2f} {py:.2f}")
    return "M" + " L".join(pts) + " Z"


class Sheet:
    def __init__(self, names: list[str]):
        self.names = names
        self.parts: list[str] = []
        self.defs: list[str] = []
        self.clip_n = 0

    def clip(self, shape: str) -> str:
        self.clip_n += 1
        cid = f"clip{self.clip_n}"
        self.defs.append(f'<clipPath id="{cid}">{shape}</clipPath>')
        return cid

    def nested(self, content: str, x: float, y: float, size: float, extra: str = "") -> str:
        return (
            f'<svg x="{x:.1f}" y="{y:.1f}" width="{size:.1f}" height="{size:.1f}" '
            f'viewBox="0 0 108 108" {extra}>{content}</svg>'
        )


def build(round_dir: Path, names: list[str], title: str = "logo comparison") -> str:
    full, fg, mono = {}, {}, {}
    for n in names:
        sym = inner((round_dir / n / "symbol.svg").read_text())
        mon = inner((round_dir / n / "symbol-mono.svg").read_text())
        full[n] = sym
        fg[n] = strip_group(sym, "background")
        mono[n] = recolour_mono(mon)

    sheet = Sheet(names)
    rows = [
        ("Circle mask", "mask", "circle"),
        ("Rounded square", "mask", "rounded"),
        ("Squircle", "mask", "squircle"),
        ("Foreground · light", "bare", SURFACE_LIGHT),
        ("Foreground · dark", "bare", SURFACE_DARK),
        ("Themed · light", "themed", "light"),
        ("Themed · dark", "themed", "dark"),
        ("Actual size 48/32/24", "small", None),
    ]
    row_h = {"mask": 200, "bare": 200, "themed": 200, "small": 90}
    header_h = 90
    width = LABEL_W + CELL * len(names)
    height = header_h + sum(row_h[r[1]] for r in rows) + 30

    p = sheet.parts
    p.append(f'<rect width="{width}" height="{height}" fill="#FFFFFF"/>')
    p.append(
        f'<text x="24" y="40" {FONT} font-size="26" font-weight="bold" fill="{TEXT}">'
        f"WallHub · {title}</text>"
    )
    for i, n in enumerate(names):
        cx = LABEL_W + CELL * i + CELL / 2
        p.append(
            f'<text x="{cx}" y="76" {FONT} font-size="30" font-weight="bold" '
            f'text-anchor="middle" fill="{TEXT}">{n}</text>'
        )

    y = header_h
    for label, kind, arg in rows:
        h = row_h[kind]
        band = SURFACE_DARK if (kind == "bare" and arg == SURFACE_DARK) else "#EDEDED"
        if kind == "bare":
            band = arg
        p.append(f'<rect x="{LABEL_W}" y="{y}" width="{CELL * len(names)}" height="{h}" fill="{band}"/>')
        p.append(f'<line x1="0" y1="{y}" x2="{width}" y2="{y}" stroke="#D0D0D0"/>')
        p.append(
            f'<text x="24" y="{y + h / 2 + 6}" {FONT} font-size="18" fill="{TEXT}">{label}</text>'
        )
        for i, n in enumerate(names):
            pre = re.sub(r"[^A-Za-z0-9]", "", f"{n}{kind}{arg}")
            cx = LABEL_W + CELL * i + CELL / 2
            if kind == "small":
                xs = cx - 70
                for s in (48, 32, 24):
                    ix, iy = xs, y + (h - s) / 2
                    cid = sheet.clip(f'<circle cx="{ix + s / 2}" cy="{iy + s / 2}" r="{s / 2}"/>')
                    p.append(f'<g clip-path="url(#{cid})">'
                             + sheet.nested(prefix_ids(full[n], f"{pre}{s}"), ix, iy, s) + "</g>")
                    xs += s + 24
                continue
            ix, iy = cx - ICON / 2, y + (h - ICON) / 2
            if kind == "mask":
                if arg == "circle":
                    shape = f'<circle cx="{cx}" cy="{iy + ICON / 2}" r="{ICON / 2}"/>'
                elif arg == "rounded":
                    shape = f'<rect x="{ix}" y="{iy}" width="{ICON}" height="{ICON}" rx="{ICON * 0.18}"/>'
                else:
                    shape = f'<path d="{squircle_path(ix, iy, ICON)}"/>'
                cid = sheet.clip(shape)
                # Adaptive icons render the 108 dp canvas; masks cut the central 72 dp.
                over = ICON * 108 / 72
                ox, oy = cx - over / 2, iy + ICON / 2 - over / 2
                p.append(f'<g clip-path="url(#{cid})">'
                         + sheet.nested(prefix_ids(full[n], pre), ox, oy, over) + "</g>")
            elif kind == "bare":
                p.append(sheet.nested(prefix_ids(fg[n], pre), ix, iy, ICON))
            elif kind == "themed":
                bg, ink = THEMED[arg]
                over = ICON * 108 / 72
                ox, oy = cx - over / 2, iy + ICON / 2 - over / 2
                p.append(f'<circle cx="{cx}" cy="{iy + ICON / 2}" r="{ICON / 2}" fill="{bg}"/>')
                p.append(sheet.nested(prefix_ids(mono[n], pre), ox, oy, over, f'color="{ink}"'))
        y += h
    p.append(f'<line x1="0" y1="{y}" x2="{width}" y2="{y}" stroke="#D0D0D0"/>')
    p.append(
        f'<text x="24" y="{y + 22}" {FONT} font-size="13" fill="#666">'
        "Same scale for every candidate. Masks show the central 72 of 108 dp, as Android does. "
        "Flat provisional colours; nothing here is approved.</text>"
    )

    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
        f'viewBox="0 0 {width} {height}">\n<defs>{"".join(sheet.defs)}</defs>\n'
        + "\n".join(p)
        + "\n</svg>\n"
    )


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__, file=sys.stderr)
        return 2
    round_dir = Path(sys.argv[1])
    names = sys.argv[2:] or sorted(
        d.name for d in round_dir.iterdir() if (d / "symbol.svg").is_file()
    )
    svg = build(round_dir, names, f"{round_dir.parent.name}/{round_dir.name}"
                if round_dir.parent.name.startswith("round-") else f"logo {round_dir.name}")
    out_svg = round_dir / "comparison.svg"
    out_svg.write_text(svg)
    out_png = round_dir / "comparison.png"
    subprocess.run(["rsvg-convert", "-o", str(out_png), str(out_svg)], check=True)
    print(f"wrote {out_svg} and {out_png}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
