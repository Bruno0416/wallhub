#!/usr/bin/env python3
"""Generate the WallHub graphic language (shapes, patterns, wallpapers) as SVG.

Every shape is computed from the path data of design/brand/logos/symbol.svg via
graphics_lib.py. Output goes to design/brand/graphics/. Run graphics_render.sh to
rasterise the PNG masters afterwards.
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import graphics_lib as g
from graphics_lib import (NIGHT, MINT, AZURE, VIOLET, LAVENDER, SPARK, STEP,
                          RING_R, END_R, HUB_R, mix, ramp)

OUT = g.ROOT / "brand" / "graphics"


def svg(vb, body, defs="", bg=None, title=None, w=None, h=None):
    x, y, ww, hh = vb
    size = f' width="{w}" height="{h}"' if w else ""
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x:g} {y:g} {ww:g} {hh:g}"{size}>']
    if title:
        out.append(f"  <title>{title}</title>")
    if defs:
        out.append(f"  <defs>\n{defs}\n  </defs>")
    if bg:
        out.append(f'  <rect x="{x:g}" y="{y:g}" width="{ww:g}" height="{hh:g}" fill="{bg}"/>')
    out.append(body)
    out.append("</svg>\n")
    return "\n".join(out)


def write(path, text):
    path = OUT / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text)


def P(d, fill, extra=""):
    return f'  <path d="{d}" fill="{fill}"{extra}/>'


def centred(segs, cx, cy, rot=0.0, scale=1.0):
    """Rotate/scale pivot-relative segments and centre their bounding box on (cx, cy)."""
    r = g.transform_local(segs, rot, scale)
    x0, y0, x1, y1 = g.bbox(r)
    return g.transform_local(segs, rot, scale, cx - (x0 + x1) / 2, cy - (y0 + y1) / 2)


def arc_bbox(a1, a2, scale=1.0):
    """Bounding box (centred on the pivot) of an arc capsule, by sampling."""
    xs, ys = [], []
    for i in range(0, 121):
        a = math.radians(a1 + (a2 - a1) * i / 120)
        for rr in (RING_R - END_R, RING_R + END_R):
            xs.append(scale * rr * math.cos(a)); ys.append(scale * rr * math.sin(a))
    for a in (a1, a2):
        c = (RING_R * math.cos(math.radians(a)), RING_R * math.sin(math.radians(a)))
        xs += [scale * (c[0] - END_R), scale * (c[0] + END_R)]
        ys += [scale * (c[1] - END_R), scale * (c[1] + END_R)]
    return min(xs), min(ys), max(xs), max(ys)


def dot(cx, cy, r, fill):
    return f'  <circle cx="{cx:.2f}" cy="{cy:.2f}" r="{r:.2f}" fill="{fill}"/>'


# ---------------------------------------------------------------- shapes
def build_shapes():
    # 1 swatch: the tapered swatch, tight canvas
    vb = (-28, -68, 42, 60)
    write("shapes/swatch.svg", svg(vb, P(g.swatch_d(0), MINT), title="WallHub swatch"))

    # 2 swatch pair: two neighbours, 24 deg apart, constant gap
    vb = (-28, -68, 80, 66)
    body = P(g.swatch_d(0), MINT) + "\n" + P(g.swatch_d(1), AZURE)
    write("shapes/swatch-pair.svg", svg(vb, body, title="WallHub swatch pair"))

    # 3 capsule: the front card (swatch 4)
    segs = g.CAPSULE
    x0, y0, x1, y1 = g.bbox(segs)
    pad = 6
    write("shapes/swatch-capsule.svg",
          svg((x0 - pad, y0 - pad, x1 - x0 + 2 * pad, y1 - y0 + 2 * pad),
              P(g.capsule_d(), LAVENDER), title="WallHub capsule swatch"))

    # 4 arc segment: curved capsule along the circle of the big ends
    d = g.arc_capsule_d(-96, -24)
    r = RING_R + END_R
    write("shapes/arc-segment.svg",
          svg((-12, -r - 6, r + 24, r * 0.9 + 12), P(d, VIOLET), title="WallHub arc segment"))

    # 5 hub dot
    write("shapes/hub-dot.svg",
          svg((-10, -10, 20, 20), dot(0, 0, HUB_R, SPARK), bg=NIGHT, title="WallHub hub dot"))

    # 6 gap strip: negative space between neighbouring swatches
    a = (42.47 - g.PIVOT[0], 33.23 - g.PIVOT[1])
    b = (34.19 - g.PIVOT[0], 58.74 - g.PIVOT[1])
    L = math.hypot(b[0] - a[0], b[1] - a[1])
    ang = math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))
    gap = 2.77
    mid = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
    body = (f'  <rect x="{-gap / 2:.2f}" y="{-L / 2:.2f}" width="{gap:.2f}" height="{L:.2f}" '
            f'rx="{gap / 2:.2f}" fill="{SPARK}"/>')
    write("shapes/gap-strip.svg", svg((-10, -L / 2 - 6, 20, L + 12), body, bg=NIGHT,
                                      title="WallHub gap strip"))

    # 7 fan rays: five swatches, one tonal family, steps of 24 deg
    cols = [ramp([VIOLET, LAVENDER], i / 4) for i in range(5)]
    body = "\n".join(P(g.swatch_d(i), cols[i]) for i in range(5))
    write("shapes/fan-rays.svg", svg((-30, -68, 118, 90), body, title="WallHub fan rays"))

    # 8 fan bloom: the full rosette, 15 swatches x 24 deg = 360 deg
    body = "\n".join(P(g.swatch_d(i), ramp([MINT, AZURE, VIOLET, LAVENDER], i / 15, loop=True))
                     for i in range(15))
    body += "\n" + dot(0, 0, HUB_R, SPARK)
    write("shapes/fan-bloom.svg", svg((-70, -70, 140, 140), body, bg=NIGHT, title="WallHub fan bloom"))

    # overview sheet (documentation image, same palette)
    cells = [("swatch", (-28, -68, 42, 60)), ("swatch-pair", (-28, -68, 80, 66)),
             ("swatch-capsule", None), ("arc-segment", None), ("fan-rays", (-30, -68, 118, 90)),
             ("fan-bloom", (-70, -70, 140, 140)), ("gap-strip", None), ("hub-dot", None)]
    # built with nested <svg> elements so it stays free of references
    import re
    items, W, Hh, cw, ch = [], 4, 2, 200, 220
    for n, (name, _) in enumerate(cells):
        t = (OUT / "shapes" / f"{name}.svg").read_text()
        vbm = re.search(r'viewBox="([^"]+)"', t).group(1)
        inner = t.split(">", 1)[1].rsplit("</svg>", 1)[0]
        inner = re.sub(r"<title>.*?</title>", "", inner)
        col, row = n % W, n // W
        items.append(f'  <svg x="{col * cw + 20}" y="{row * ch + 20}" width="{cw - 40}" '
                     f'height="{ch - 60}" viewBox="{vbm}">{inner}</svg>')
        items.append(f'  <rect x="{col * cw + 8}" y="{row * ch + 8}" width="{cw - 16}" '
                     f'height="{ch - 16}" rx="14" fill="none" stroke="#1B2D45" stroke-width="1"/>')
    write("shapes/shapes-overview.svg",
          svg((0, 0, W * cw, Hh * ch), "\n".join(items), bg=NIGHT, title="WallHub shape kit overview"))


# ---------------------------------------------------------------- patterns
def fan_els(n, cx, cy, scale, cols, rot=0.0, hub=None):
    """n swatches 24 deg apart (rotated as a group by `rot`), bbox centred on (cx, cy)."""
    segs = [g.transform_local(g.SWATCH, rot + i * STEP, scale) for i in range(n)]
    x0, y0, x1, y1 = g.bbox([s for sg in segs for s in sg])
    tx, ty = cx - (x0 + x1) / 2, cy - (y0 + y1) / 2
    out = [P(g.d_of(g.transform_local(g.SWATCH, rot + i * STEP, scale, tx, ty)), cols[i % len(cols)])
           for i in range(n)]
    if hub:
        out.append(dot(tx, ty, HUB_R * scale, hub))
    return out


def arc_els(a1, a2, cx, cy, scale, fill):
    bx0, by0, bx1, by1 = arc_bbox(a1, a2, scale)
    return [P(g.arc_capsule_d(a1, a2, scale=scale, tx=cx - (bx0 + bx1) / 2, ty=cy - (by0 + by1) / 2), fill)]


def bloom_els(cx, cy, scale, colfn, rot=0.0, hub=None, n=15):
    """Full rosette: n swatches x 24 deg, pivot at (cx, cy) (the pivot is the visual centre)."""
    out = [P(g.d_of(g.transform_local(g.SWATCH, rot + i * STEP, scale, cx, cy)), colfn(i)) for i in range(n)]
    if hub:
        out.append(dot(cx, cy, HUB_R * scale, hub))
    return out


def pattern_subtle(bg, tone, tone2, name):
    T = 144
    two = lambda i: tone if i % 2 == 0 else tone2
    els = bloom_els(36, 36, 0.74, two, hub=tone2)
    els += bloom_els(108, 108, 0.74, lambda i: two(i + 1), rot=STEP / 2, hub=tone2)
    els += [dot(108, 36, 3.2, tone), dot(36, 108, 3.2, tone)]
    write(f"patterns/{name}.svg", svg((0, 0, T, T), "\n".join(els), bg=bg,
                                      title=f"WallHub pattern {name}", w=T, h=T))


def pattern_expressive(bg, cols, hub, name, T=192):
    pal = lambda i: ramp(cols, i / 15, loop=True)
    pal2 = lambda i: ramp(cols[::-1], i / 15, loop=True)
    els = bloom_els(48, 48, 0.98, pal, hub=hub)
    els += bloom_els(144, 144, 0.98, pal2, rot=STEP / 2, hub=hub)
    els += [dot(144, 48, 7, cols[0]), dot(48, 144, 7, cols[3]),
            dot(144, 48 - 20, 3.5, cols[1]), dot(48, 144 + 20, 3.5, cols[2])]
    write(f"patterns/{name}.svg", svg((0, 0, T, T), "\n".join(els), bg=bg,
                                      title=f"WallHub pattern {name}", w=T, h=T))


def build_patterns():
    pattern_subtle("#F4F1FF", "#E7E0FB", "#DAD1F5", "subtle-light")
    pattern_subtle(NIGHT, "#142439", "#1B2F4A", "subtle-dark")
    pattern_expressive("#F4F1FF", [MINT, AZURE, VIOLET, LAVENDER], NIGHT, "expressive-light")
    pattern_expressive(NIGHT, [MINT, AZURE, VIOLET, LAVENDER], SPARK, "expressive-dark")


if __name__ == "__main__":
    which = sys.argv[1:] or ["shapes", "patterns", "wallpapers"]
    if "shapes" in which:
        build_shapes()
    if "patterns" in which:
        build_patterns()
    if "wallpapers" in which:
        try:
            import graphics_wallpapers
            graphics_wallpapers.build(OUT)
        except ImportError:
            pass
