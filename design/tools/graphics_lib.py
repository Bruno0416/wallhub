"""Geometry helpers for the WallHub graphic language.

Everything here is derived from the path data of the master symbol
(design/brand/logos/symbol.svg). The master is only ever read.

Coordinates are returned relative to the pivot (the hub centre), y pointing down,
angles in degrees measured clockwise from the +x axis (SVG convention).
"""
import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SYMBOL = ROOT / "brand" / "logos" / "symbol.svg"

NIGHT, MINT, AZURE, VIOLET, LAVENDER, SPARK = (
    "#0E1A2B", "#3DDBB5", "#4F8BF0", "#6F4DD1", "#B8A1FF", "#FFFFFF")
PALETTE = [MINT, AZURE, VIOLET, LAVENDER]

_NUM = r"-?\d+\.?\d*"


def _read_master():
    svg = SYMBOL.read_text()
    paths = {}
    for m in re.finditer(r'id="(swatch-\d)"[^>]* d="([^"]+)"', svg):
        paths[m.group(1)] = m.group(2)
    hub = re.search(r'id="hub" cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)"', svg)
    return paths, (float(hub.group(1)), float(hub.group(2))), float(hub.group(3))


_PATHS, PIVOT, HUB_R = _read_master()
END_R = 8.74          # swatch end radius (read from the arcs below, asserted)
FILLET = 2.0
STEP = 24.0           # angular step between swatches (measured from the master)


def parse(d):
    """Absolute M/L/A/Z path -> list of (cmd, [numbers])."""
    segs = []
    for c, a in re.findall(r"([MLAZ])([^MLAZ]*)", d):
        segs.append((c, [float(x) for x in re.findall(_NUM, a)]))
    return segs


def _rot(x, y, deg):
    t = math.radians(deg)
    return x * math.cos(t) - y * math.sin(t), x * math.sin(t) + y * math.cos(t)


def transform(segs, rot=0.0, scale=1.0, tx=0.0, ty=0.0, about=None):
    """Rotate (about `about`, default the pivot), scale and translate segments.

    Master coordinates are first shifted so the pivot is the origin."""
    px, py = PIVOT if about is None else about
    out = []
    for c, v in segs:
        if c in "ML":
            x, y = _rot(v[0] - px, v[1] - py, rot)
            out.append((c, [x * scale + tx, y * scale + ty]))
        elif c == "A":
            x, y = _rot(v[5] - px, v[6] - py, rot)
            out.append((c, [v[0] * scale, v[1] * scale, v[2], v[3], v[4],
                            x * scale + tx, y * scale + ty]))
        else:
            out.append((c, []))
    return out


def d_of(segs, nd=2):
    f = lambda n: ("%.*f" % (nd, n)).rstrip("0").rstrip(".") or "0"
    parts = []
    for c, v in segs:
        parts.append(c + " ".join(f(n) for n in v))
    return "".join(parts)


def _first_arc_check():
    s1 = parse(_PATHS["swatch-1"])
    assert abs(s1[1][1][0] - END_R) < 1e-6


_first_arc_check()

# Pivot-relative base shapes.
SWATCH = transform(parse(_PATHS["swatch-1"]))   # tapered swatch (swatches 1-3 are this, rotated)
CAPSULE = transform(parse(_PATHS["swatch-4"]))  # front card, a full capsule
RING_R = None


def _ring_radius():
    # centre of the swatch-1 big-end circle, found from its two arc endpoints
    s = parse(_PATHS["swatch-1"])
    p = (s[0][1][0], s[0][1][1])           # M point = arc start
    q = (s[1][1][5], s[1][1][6])           # arc end
    mx, my = (p[0] + q[0]) / 2, (p[1] + q[1]) / 2
    dx, dy = q[0] - p[0], q[1] - p[1]
    L = math.hypot(dx, dy)
    h = math.sqrt(END_R ** 2 - L * L / 4)
    nx, ny = -dy / L, dx / L
    cands = [(mx + h * nx, my + h * ny), (mx - h * nx, my - h * ny)]
    # the right centre is the one at ~37.26 from the pivot
    return min((math.hypot(c[0] - PIVOT[0], c[1] - PIVOT[1]) for c in cands),
               key=lambda r: abs(r - 37.26))


RING_R = _ring_radius()          # 37.26: radius of the circle through the big-end centres
BASE_ANGLE = -96.0               # direction of swatch 1 from the pivot


def swatch_d(k=0, scale=1.0, tx=0.0, ty=0.0):
    """Tapered swatch rotated k steps (24 deg) clockwise from swatch 1."""
    return d_of(transform_local(SWATCH, k * STEP, scale, tx, ty))


def transform_local(segs, rot=0.0, scale=1.0, tx=0.0, ty=0.0):
    """Transform already pivot-relative segments."""
    out = []
    for c, v in segs:
        if c in "ML":
            x, y = _rot(v[0], v[1], rot)
            out.append((c, [x * scale + tx, y * scale + ty]))
        elif c == "A":
            x, y = _rot(v[5], v[6], rot)
            out.append((c, [v[0] * scale, v[1] * scale, v[2], v[3], v[4],
                            x * scale + tx, y * scale + ty]))
        else:
            out.append((c, []))
    return out


def capsule_d(rot=0.0, scale=1.0, tx=0.0, ty=0.0):
    return d_of(transform_local(CAPSULE, rot, scale, tx, ty))


def arc_capsule_d(a1, a2, r=RING_R, w=END_R, scale=1.0, tx=0.0, ty=0.0):
    """Curved capsule: a band of half-width w around radius r from angle a1 to a2
    (centres of the round end caps), cap radius = w. Same grammar as the swatch ends."""
    def pt(rad, a):
        t = math.radians(a)
        return (tx + scale * rad * math.cos(t), ty + scale * rad * math.sin(t))
    ro, ri, wr = (r + w) * scale, (r - w) * scale, w * scale
    large = 1 if (a2 - a1) > 180 else 0
    p1, p2 = pt(r + w, a1), pt(r + w, a2)
    p3, p4 = pt(r - w, a2), pt(r - w, a1)
    f = lambda p: "%.2f %.2f" % p
    return ("M%s A%.2f %.2f 0 %d 1 %s A%.2f %.2f 0 0 1 %s "
            "A%.2f %.2f 0 %d 0 %s A%.2f %.2f 0 0 1 %s Z") % (
        f(p1), ro, ro, large, f(p2), wr, wr, f(p3), ri, ri, large, f(p4), wr, wr, f(p1))


def hex_to_rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    ra, rb = hex_to_rgb(a), hex_to_rgb(b)
    return "#%02X%02X%02X" % tuple(round(x + (y - x) * t) for x, y in zip(ra, rb))


def ramp(stops, t, loop=False):
    """Piecewise-linear colour ramp over `stops`, t in [0,1]."""
    n = len(stops) if loop else len(stops) - 1
    s = stops + [stops[0]] if loop else stops
    t = min(max(t, 0), 0.999999) * n
    i = int(t)
    return mix(s[i], s[i + 1], t - i)


def bbox(segs):
    """Loose bounding box from end points plus arc extremes (dense sampling)."""
    xs, ys = [], []
    cur = (0, 0)
    for c, v in segs:
        if c in "ML":
            cur = (v[0], v[1]); xs.append(cur[0]); ys.append(cur[1])
        elif c == "A":
            end = (v[5], v[6])
            # sample the arc: centre from endpoints
            r = v[0]
            mx, my = (cur[0] + end[0]) / 2, (cur[1] + end[1]) / 2
            dx, dy = end[0] - cur[0], end[1] - cur[1]
            L = math.hypot(dx, dy)
            h2 = r * r - L * L / 4
            h = math.sqrt(max(h2, 0))
            nx, ny = -dy / L, dx / L
            sign = 1 if (v[3] == v[4]) else -1
            cx, cy = mx + sign * h * nx, my + sign * h * ny
            a0 = math.atan2(cur[1] - cy, cur[0] - cx)
            a1 = math.atan2(end[1] - cy, end[0] - cx)
            sweep = v[4]
            da = a1 - a0
            if sweep and da < 0: da += 2 * math.pi
            if not sweep and da > 0: da -= 2 * math.pi
            for i in range(0, 41):
                a = a0 + da * i / 40
                xs.append(cx + r * math.cos(a)); ys.append(cy + r * math.sin(a))
            cur = end
    return min(xs), min(ys), max(xs), max(ys)
