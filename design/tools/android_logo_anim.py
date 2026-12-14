#!/usr/bin/env python3
"""Build the logo-animation preview from the master symbol (single source for SMIL, frame strip and GIF).

Input : design/brand/logos/symbol.svg  (read-only master; paths are copied verbatim)
Output: design/system/motion/logo-animation.svg          SMIL preview (this file only may use SMIL)
        design/system/motion/logo-animation-frames.png   frame strip (static frames, light and dark surface)
        design/system/motion/logo-animation.gif          GIF of the same timeline
        design/system/motion/logo-animation-final-check.txt  pixel comparison of the last frame with the master

The timeline lives in TRACKS below; the SMIL file samples the very same functions every 20 ms, so the SVG, the frame
strip and the GIF cannot drift apart. The curves are copies of MorphMotion (morph_expressive 1.0.0) cubic tokens.
Needs: rsvg-convert and ImageMagick 7 (`magick`) for the PNG/GIF steps.
Usage: python3 design/tools/android_logo_anim.py
"""
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MASTER = ROOT / "design/brand/logos/symbol.svg"
OUT = ROOT / "design/system/motion"
OUT.mkdir(parents=True, exist_ok=True)

src = MASTER.read_text(encoding="utf-8")
sys.path.insert(0, str(Path(__file__).resolve().parent))
from system_lib import COLORS  # noqa: E402  (surface colours of the previews come from the tokens)
SURF_LIGHT, SURF_DARK = COLORS["light"]["surface"], COLORS["dark"]["surfaceContainerLowest"]
NIGHT = re.search(r'<g id="background">\s*<rect[^>]*fill="(#[0-9A-Fa-f]{6})"', src).group(1)
swatches = re.findall(r'<path id="(swatch-\d)" fill="(#[0-9A-Fa-f]{6})" d="([^"]+)"/>', src)
hub = re.search(r'<circle id="hub" cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)" fill="(#[0-9A-Fa-f]{6})"/>', src).groups()
PX, PY = float(hub[0]), float(hub[1])   # the common pivot of the fan is the hub centre (verified: 24 deg steps)
STEP = 24.0                              # angle between neighbouring swatches in the master

# ---- curves: MorphMotion tokens (lib/foundations/interaction/morph_motion.dart) -------------------------------
CURVES = {
    "spatial": (0.18, 0.0, 0.20, 1.085),   # MorphMotion.spatial = subtleOvershoot: geometry only
    "enter": (0.12, 0.75, 0.12, 1.0),      # MorphMotion.enter: opacity, no overshoot
    "standard": (0.72, 0.0, 0.17, 1.0),    # MorphMotion.standard: bounded effects
}


def bezier(name, x):
    x1, y1, x2, y2 = CURVES[name]
    lo, hi = 0.0, 1.0
    for _ in range(40):
        t = (lo + hi) / 2
        bx = 3 * (1 - t) ** 2 * t * x1 + 3 * (1 - t) * t ** 2 * x2 + t ** 3
        lo, hi = (t, hi) if bx < x else (lo, t)
    t = (lo + hi) / 2
    return 3 * (1 - t) ** 2 * t * y1 + 3 * (1 - t) * t ** 2 * y2 + t ** 3


# (element, property, start ms, duration ms, from, to, curve). Durations map to MorphMotion tokens:
# 250 = medium1, 450 = long1, 150 = short3.
TRACKS = [
    ("hub", "scale", 0, 250, 0.0, 1.0, "spatial"),
    ("hub", "opacity", 0, 150, 0.0, 1.0, "enter"),
    ("swatch-4", "scale", 60, 450, 0.55, 1.0, "spatial"),
    ("swatch-4", "opacity", 60, 150, 0.0, 1.0, "enter"),
    ("swatch-3", "rotate", 140, 450, STEP * 1, 0.0, "spatial"),
    ("swatch-3", "opacity", 140, 150, 0.0, 1.0, "enter"),
    ("swatch-2", "rotate", 200, 450, STEP * 2, 0.0, "spatial"),
    ("swatch-2", "opacity", 200, 150, 0.0, 1.0, "enter"),
    ("swatch-1", "rotate", 260, 450, STEP * 3, 0.0, "spatial"),
    ("swatch-1", "opacity", 260, 150, 0.0, 1.0, "enter"),
]
END_MS = max(s + d for _, _, s, d, *_ in TRACKS)       # 710 ms
LOOP_MS = 2400                                         # preview only: hold, fade out, restart
FADE_START = 2200


def value(el, prop, t):
    for e, p, s, d, a, b, c in TRACKS:
        if e == el and p == prop:
            if t <= s:
                return a
            if t >= s + d:
                return b
            return a + (b - a) * bezier(c, (t - s) / d)
    return 1.0 if prop in ("scale", "opacity") else 0.0


def loop_fade(t):
    return 1.0 if t < FADE_START else 1.0 - bezier("standard", (t - FADE_START) / (LOOP_MS - FADE_START))


def shape_xml(el, t, final_exact=False):
    """One shape wrapped for time t (ms) as static SVG."""
    op = value(el, "opacity", t)
    sc = value(el, "scale", t)
    rot = value(el, "rotate", t)
    tf = ""
    if rot:
        tf = f' transform="rotate({rot:.4f} {PX:g} {PY:g})"'
    elif sc != 1.0:
        tf = (f' transform="translate({PX * (1 - sc):.4f} {PY * (1 - sc):.4f}) scale({sc:.4f})"')
    oa = f' opacity="{op:.4f}"' if op != 1.0 else ""
    if el == "hub":
        return f'<circle id="hub" cx="{hub[0]}" cy="{hub[1]}" r="{hub[2]}" fill="{hub[3]}"{tf}{oa}/>'
    sid, fill, d = next(s for s in swatches if s[0] == el)
    return f'<path id="{sid}" fill="{fill}" d="{d}"{tf}{oa}/>'


ORDER = ["swatch-1", "swatch-2", "swatch-3", "swatch-4", "hub"]   # master paint order, front card last


def frame_svg(t, panel=None):
    """The 108 x 108 symbol tile at time t. panel: None (bare tile) or 'light'/'dark' surface (216 x 216)."""
    inner = "".join(shape_xml(e, t) for e in ORDER)
    tile = f'<rect width="108" height="108" fill="{NIGHT}"/>{inner}'
    if panel is None:
        return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">{tile}</svg>'
    bg = SURF_LIGHT if panel == "light" else SURF_DARK
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 156 156"><rect width="156" height="156" fill="{bg}"/>'
            f'<g transform="translate(24 24)"><clipPath id="c"><rect width="108" height="108" rx="26"/></clipPath>'
            f'<g clip-path="url(#c)">{tile}</g></g></svg>')


def _fc():
    """Temporary fontconfig so rsvg finds Plus Jakarta Sans in the repository (frame-strip labels)."""
    import os
    d = Path(tempfile.mkdtemp(prefix="wallhub-fc-"))
    (d / "fonts.conf").write_text('<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig>'
        f'<dir>{ROOT / "design/system/typography/fonts"}</dir><cachedir>{d / "cache"}</cachedir></fontconfig>')
    os.environ["FONTCONFIG_FILE"] = str(d / "fonts.conf")


def render(svg, px, out):
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write(svg)
    subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), f.name, "-o", str(out)], check=True)
    Path(f.name).unlink()


# ------------------------------------------------------------------------------------------------ SMIL preview
def smil(el_id, el_kind):
    """animate/animateTransform children for one shape, sampled every 20 ms over the loop."""
    times = list(range(0, LOOP_MS + 1, 20))
    kt = ";".join(f"{t / LOOP_MS:.5f}" for t in times)
    out = []
    ops = ";".join(f"{value(el_id, 'opacity', t) * loop_fade(t):.4f}" for t in times)
    out.append(f'<animate attributeName="opacity" dur="{LOOP_MS}ms" repeatCount="indefinite" keyTimes="{kt}" values="{ops}"/>')
    if any(p == "rotate" and e == el_id for e, p, *_ in TRACKS):
        vals = ";".join(f"{value(el_id, 'rotate', t):.4f} {PX:g} {PY:g}" for t in times)
        out.append(f'<animateTransform attributeName="transform" type="rotate" dur="{LOOP_MS}ms" repeatCount="indefinite" '
                   f'keyTimes="{kt}" values="{vals}"/>')
    if any(p == "scale" and e == el_id for e, p, *_ in TRACKS):
        # scale about the pivot = translate(P*(1-s)) scale(s); two additive-free tracks collapse into one matrix track
        vals = ";".join(f"{(s := value(el_id, 'scale', t)):.4f} 0 0 {s:.4f} {PX * (1 - s):.4f} {PY * (1 - s):.4f}"
                        for t in times)
        out.append(f'<animateTransform attributeName="transform" type="matrix" dur="{LOOP_MS}ms" repeatCount="indefinite" '
                   f'keyTimes="{kt}" values="{vals}"/>')
    return "".join(out)


def smil_shape(el):
    if el == "hub":
        return f'<circle id="hub" cx="{hub[0]}" cy="{hub[1]}" r="{hub[2]}" fill="{hub[3]}" opacity="0">{smil(el, "c")}</circle>'
    sid, fill, d = next(s for s in swatches if s[0] == el)
    return f'<path id="{sid}" fill="{fill}" d="{d}" opacity="0">{smil(el, "p")}</path>'


def tile(i):
    return (f'<clipPath id="c{i}"><rect width="108" height="108" rx="26"/></clipPath>'
            f'<g clip-path="url(#c{i})"><rect width="108" height="108" fill="{NIGHT}"/>'
            + "".join(smil_shape(e) for e in ORDER) + "</g>")


svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 312 156" width="624" height="312">\n'
       '  <title>WallHub logo animation preview (SMIL; preview file only, never shipped)</title>\n'
       '  <!-- Generated by design/tools/android_logo_anim.py. Timeline: design/system/motion/logo-animation.md -->\n'
       f'  <rect width="156" height="156" fill="{SURF_LIGHT}"/><rect x="156" width="156" height="156" fill="{SURF_DARK}"/>\n'
       f'  <g transform="translate(24 24)">{tile(0)}</g>\n'
       f'  <g transform="translate(180 24)">{tile(1)}</g>\n</svg>\n')
(OUT / "logo-animation.svg").write_text(svg, encoding="utf-8")
print("wrote design/system/motion/logo-animation.svg")

# ------------------------------------------------------------------------------------------------ frames
with tempfile.TemporaryDirectory() as td:
    td = Path(td)
    strip_times = [0, 60, 120, 180, 240, 300, 360, 420, 500, 600, END_MS]
    rows = []
    for panel in ("light", "dark"):
        files = []
        for i, t in enumerate(strip_times):
            p = td / f"{panel}_{i}.png"
            render(frame_svg(t, panel), 200, p)
            lp = td / f"lbl_{panel}_{i}.png"
            subprocess.run([sys.executable, str(ROOT / "design/tools/system_label.py"), str(lp), f"{t} ms", "15",
                            COLORS["dark"]["onSurfaceVariant"] if panel == "dark" else COLORS["light"]["onSurfaceVariant"]], check=True)
            subprocess.run(["magick", str(p), str(lp), "-gravity", "south", "-geometry", "+0+6", "-composite", str(p)], check=True)
            files.append(str(p))
        row = td / f"row_{panel}.png"
        subprocess.run(["magick", *files[:6], "+append", str(td / f"{panel}_a.png")], check=True)
        subprocess.run(["magick", *files[6:], "+append", str(td / f"{panel}_b.png")], check=True)
        subprocess.run(["magick", str(td / f"{panel}_a.png"), str(td / f"{panel}_b.png"), "-background",
                        SURF_LIGHT if panel == "light" else SURF_DARK, "-append", str(row)], check=True)
        rows.append(str(row))
    subprocess.run(["magick", rows[0], rows[1], "-append", str(OUT / "logo-animation-frames.png")], check=True)
    print("wrote design/system/motion/logo-animation-frames.png")

    # GIF: 40 ms per frame to END_MS + hold, loops
    gif = []
    for i, t in enumerate(list(range(0, END_MS, 40)) + [END_MS]):
        p = td / f"g_{i:03d}.png"
        render(frame_svg(t, "dark"), 240, p)
        gif.append(str(p))
    delays = ["-delay", "4"]
    cmd = ["magick", *delays, *gif[:-1], "-delay", "120", gif[-1], "-loop", "0", "-layers", "optimize",
           str(OUT / "logo-animation.gif")]
    subprocess.run(cmd, check=True)
    print("wrote design/system/motion/logo-animation.gif")

    # Final frame must equal the master composite exactly (the master's background rect has no size, so fix that
    # in a scratch copy only; the master file is never modified).
    fixed = td / "master.svg"
    fixed.write_text(src.replace('<rect fill="%s"/>' % NIGHT, '<rect width="108" height="108" fill="%s"/>' % NIGHT),
                     encoding="utf-8")
    a, b = td / "a.png", td / "b.png"
    subprocess.run(["rsvg-convert", "-w", "1080", "-h", "1080", str(fixed), "-o", str(a)], check=True)
    subprocess.run(["rsvg-convert", "-w", "1080", "-h", "1080", "-"], input=frame_svg(END_MS).encode(),
                   stdout=open(b, "wb"), check=True)
    r = subprocess.run(["magick", "compare", "-metric", "AE", str(a), str(b), "null:"], capture_output=True, text=True)
    ae = r.stderr.strip().split()[0]
    msg = (f"final frame (t = {END_MS} ms) vs master composite at 1080 px: differing pixels (AE) = {ae}\n"
           f"loop-end fade only exists in the SMIL preview; the shipped sequence ends at the master pose.\n")
    (OUT / "logo-animation-final-check.txt").write_text(msg, encoding="utf-8")
    print(msg.strip())
    if ae != "0":
        sys.exit("final frame differs from master")
