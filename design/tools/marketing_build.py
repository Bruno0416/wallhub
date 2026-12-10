#!/usr/bin/env python3
"""Build the WallHub marketing SVG masters (README banners, social preview, og-image, release template).

Run with the repo venv (fontTools): .tools/venv/bin/python design/tools/marketing_build.py
PNG exports: design/tools/marketing_render.sh
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from marketing_lib import *  # noqa

MK = g.ROOT / "marketing"
TAGLINE = "Find your next favorite wallpaper."

THEMES = {
    "dark": dict(
        grad=[(0, "#0E1A2B"), (0.55, "#10203A"), (1, "#18305A")],
        lockup="lockup-horizontal-dark.svg", hub=SPARK, tag="#B5C3D9",
        ring=LAVENDER, ring_op=0.20, disc="#FFFFFF", disc_op=0.045),
    "light": dict(
        grad=[(0, "#F8F6FF"), (0.55, "#F0ECFF"), (1, "#E2DAFF")],
        lockup="lockup-horizontal-light.svg", hub=NIGHT, tag="#4A5A74",
        ring=VIOLET, ring_op=0.16, disc="#6F4DD1", disc_op=0.06),
}


def hero(W, H, theme, bl, lockup, tag, rx=0, title="WallHub", tag_size=32):
    """bl=(cx, cy, scale); lockup=(x, y, height); tag=(x, baseline)."""
    t = THEMES[theme]
    cx, cy, sc = bl
    r = 46 * sc                      # outer reach of the swatches
    defs = lin("bg", t["grad"], 0, 0, 1, 0.35)
    body = [f'  <rect width="{W}" height="{H}" fill="url(#bg)"/>']
    # layer 1: a quiet surface disc behind the bloom (layered surfaces)
    body.append(f'  <circle cx="{f(cx)}" cy="{f(cy)}" r="{f(r * 1.22)}" fill="{t["disc"]}" fill-opacity="{t["disc_op"]}"/>')
    # layer 2: staggered arc segments, same grammar as the swatch ends
    w = END_R * sc * 0.28
    gapr = w * 2 + sc * 2.8
    rr = r + sc * 6.5
    rings = [(rr, w, -200, 15), (rr + gapr, w, -150, 70), (rr + 2 * gapr, w, -250, -60),
             (rr + 3 * gapr, w, -110, 30)]
    body.append(arcs(cx, cy, rings, t["ring"], t["ring_op"]))
    # layer 3: the bloom
    body.append(bloom(cx, cy, sc, t["hub"]))
    # lockup + tagline
    lx, ly, lh = lockup
    mk, lw, _ = embed(t["lockup"], lx, ly, height=lh)
    body.append(mk)
    if tag:
        el, _ = text_el(TAGLINE, tag[0], tag[1], tag_size, t["tag"], weight=500)
        body.append(el)
    return svg_doc(W, H, defs, "\n".join(body), title, rx=rx)


def write(rel, text):
    p = MK / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text)


def build():
    # README banners (about 3.5:1), rounded so they sit on both GitHub page colours
    for th in ("dark", "light"):
        write(f"github/banner-{th}.svg",
              hero(1600, 460, th, (1250, 232, 5.0), (104, 122, 112), (108, 318), rx=28,
                   title="WallHub: find your next favorite wallpaper"))
    # social preview (1280x640), safe area 1120x520
    write("github/social-preview.svg",
          hero(1280, 640, "dark", (1095, 330, 6.5), (110, 190, 118), (116, 392), rx=0,
               title="WallHub social preview", tag_size=36))
    # og-image (1200x630)
    write("web/og-image.svg",
          hero(1200, 630, "dark", (935, 315, 5.6), (86, 200, 104), (92, 384), rx=0,
               title="WallHub", tag_size=34))


if __name__ == "__main__":
    build()
    import marketing_release
    marketing_release.build_template()
