#!/usr/bin/env python3
"""Store screenshots (Google Play style, also used by Orion Store, GitHub Releases and the README).

Seven 1080x1920 compositions, one layout system:

- a badge (a Material 3 Expressive shape with one Fluent filled icon) at the top centre;
- a headline and a one- or two-line subtitle, centred in a fixed header band;
- the real app capture inside a drawn phone (bezel, side buttons), anchored at the same place on
  every slide and cut off by the bottom edge;
- behind the phone, the slide's badge shape enlarged and turned, in one flat tonal colour;
- optionally a callout: a crop of a capture, enlarged, over the lower part of the phone;
- the last slide is split down the middle: the same screen captured in the light theme and in the
  dark theme with AMOLED on, in one phone.

Slides alternate light, dark and AMOLED surfaces, and the capture uses the same theme as its slide.
All text is outlined from Plus Jakarta Sans (the brand typeface) and the icons are path data, so
nothing depends on installed fonts. The captures come from the review build browsing the live
provider APIs (see design/marketing/store/README.md); a credit line names the source.

Inputs:  design/marketing/store/source/screens/<name>.png (1080x2400 device captures, unchanged)
         design/tools/store_icons.json (Fluent System Icons path data, MIT)
Outputs: design/marketing/store/source/<nn>-<name>.svg     editable masters (captures linked)
         design/marketing/store/1080x1920/<nn>-<name>.png    sRGB, opaque (README, stores)
         build/design/store/svg/<nn>-<name>.svg               self-contained (captures embedded)
         build/design/store/webp/<nn>-<name>.webp             1080x1920 WebP (quality 92)
         build/design/store/resvg/<nn>-<name>.png             second-renderer check
         build/design/store/contact-sheet.png

Usage:   .tools/venv/bin/python design/tools/marketing_store.py
Needs Chromium (reference renderer), resvg (check renderer), cwebp and ImageMagick 7.
"""
import base64
import json
import math
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from marketing_lib import REPO, f, text_path  # noqa: E402

STORE = REPO / "design" / "marketing" / "store"
SCREENS = STORE / "source" / "screens"
BUILD = REPO / "build" / "design" / "store"
ICONS = json.loads((Path(__file__).with_name("store_icons.json")).read_text())["icons"]

W, H = 1080, 1920
MARGIN = 80

# ---------------------------------------------------------------------------- grid
BADGE_TOP, BADGE = 96, 120
GLYPH = 0.44                     # glyph size / badge size
HEAD_TOP, HEAD_BOTTOM = 232, 568
HEAD_W, SUB_W = 920, 880
TITLE, TITLE_LH, TITLE_W, TITLE_MIN = 72, 80, 600, 56
SUB, SUB_LH, SUB_W8, SUB_MIN = 40, 54, 450, 30
SUB_GAP = 20

# The phone: the capture (1080x2400) at 562 px wide inside a 12 px bezel.
SCREEN_W, SCREEN_H = 562, 1249
BEZEL = 12
PHONE_W, PHONE_H = SCREEN_W + 2 * BEZEL, SCREEN_H + 2 * BEZEL
PHONE_X, PHONE_Y = (W - PHONE_W) / 2, 584
SCREEN_R, PHONE_R = 44, 56

BACKDROP = 1700                  # enlarged badge shape behind the phone
BACKDROP_TOP = PHONE_Y + 420
BACKDROP_SHIFT = 90              # towards the side given by the slide
BACKDROP_TURN = 12               # degrees

CALLOUT_W, CALLOUT_X, CALLOUT_TOP, CALLOUT_R = 840, 120, 1224, 40

# ---------------------------------------------------------------------------- palette
# From the brand guidelines (design/brand/guidelines): Night ink, Violet/Lavender accents, and the
# app's own surfaces (light background, dark surface, AMOLED black).
THEMES = {
    "light": dict(bg="#F9F9FF", backdrop="#E8DDFF", title="#0E1A2B", body="#3A4A66", credit="#6B7892",
                  edge="#4A4F5A", shadow=(0.10, 0.22)),
    "dark": dict(bg="#111318", backdrop="#262B37", title="#EEF0F8", body="#C2C8D8", credit="#8C95A8",
                 edge="#5A606C", shadow=(0.35, 0.55)),
    "amoled": dict(bg="#000000", backdrop="#1D212B", title="#EEF0F8", body="#C2C8D8", credit="#8C95A8",
                   edge="#6A707C", shadow=(0.40, 0.60)),
}
ACCENT, ON_ACCENT = "#B8A1FF", "#1F1147"   # Lavender badge, deep violet glyph
FRAME = "#23262D"
INK = "14,26,43"                           # Night, for shadows


# ---------------------------------------------------------------------------- shapes
# Outlines in the spirit of androidx.graphics.shapes MaterialShapes, as unit polar functions or
# smoothed polygons, normalised to fill a 2x2 box centred on the origin.
def _polar(fn, n=480):
    return [(fn(t) * math.cos(t), fn(t) * math.sin(t)) for t in (2 * math.pi * i / n for i in range(n))]


def _cookie(n, depth, start=-math.pi / 2):
    return _polar(lambda t: 1 - depth * (1 - math.cos(n * (t - start))) / 2)


def _clover(n, depth, sharp, start=-math.pi / 2):
    def r(t):
        c = (1 + math.cos(n * (t - start))) / 2
        return 1 - depth * (1 - c ** sharp)
    return _polar(r)


def _chaikin(points, rounds=4):
    for _ in range(rounds):
        out = []
        for i, (x0, y0) in enumerate(points):
            x1, y1 = points[(i + 1) % len(points)]
            out += [(0.75 * x0 + 0.25 * x1, 0.75 * y0 + 0.25 * y1), (0.25 * x0 + 0.75 * x1, 0.25 * y0 + 0.75 * y1)]
        points = out
    return points


def _star(points, inner, start=-math.pi / 2):
    pts = []
    for i in range(points * 2):
        t = start + math.pi * i / points
        r = 1 if i % 2 == 0 else inner
        pts.append((r * math.cos(t), r * math.sin(t)))
    return _chaikin(pts, 5)


def _polygon(sides, start=-math.pi / 2):
    pts = [(math.cos(start + 2 * math.pi * i / sides), math.sin(start + 2 * math.pi * i / sides)) for i in range(sides)]
    # densify each side so the corner rounding stays local
    dense = []
    for i, (x0, y0) in enumerate(pts):
        x1, y1 = pts[(i + 1) % sides]
        dense += [(x0 + (x1 - x0) * k / 6, y0 + (y1 - y0) * k / 6) for k in range(6)]
    return _chaikin(dense, 4)


def _squircle():
    return _polar(lambda t: (abs(math.cos(t)) ** 4 + abs(math.sin(t)) ** 4) ** -0.25)


def _arch():
    pts = [(0.86 * math.cos(t), -0.86 * math.sin(t)) for t in (math.pi * i / 120 for i in range(121))]
    pts = [(x, y + 0.14) for x, y in pts]
    pts += [(0.86, 0.72), (0.86, 1.0), (-0.86, 1.0), (-0.86, 0.72)]
    return _chaikin(pts, 3)


SHAPES = {
    "cookie9": lambda: _cookie(9, 0.12),
    "cookie6": lambda: _cookie(6, 0.16),
    "clover4": lambda: _clover(4, 0.36, 0.5, -math.pi / 4),
    "clover8": lambda: _clover(8, 0.2, 0.6),
    "sunny": lambda: _star(8, 0.82),
    "pentagon": lambda: _polygon(5),
    "squircle": _squircle,
    "arch": _arch,
}


def shape_path(name, cx, cy, size, turn=0.0):
    pts = SHAPES[name]()
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    ox, oy = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
    k = size / max(max(xs) - min(xs), max(ys) - min(ys))
    a = math.radians(turn)
    out = []
    for x, y in pts:
        x, y = (x - ox) * k, (y - oy) * k
        out.append((cx + x * math.cos(a) - y * math.sin(a), cy + x * math.sin(a) + y * math.cos(a)))
    return "M" + " L".join(f"{f(x)} {f(y)}" for x, y in out) + " Z"


# ---------------------------------------------------------------------------- text
def outlined(s, x, baseline, size, fill, weight, anchor="middle", tracking=-0.018):
    d, w = text_path(s, size, weight, tracking)
    if anchor == "middle":
        x -= w / 2
    elif anchor == "end":
        x -= w
    return f'<path transform="translate({f(x)} {f(baseline)})" d="{d}" fill="{fill}"/>'


def fit(lines, size, minimum, max_w, weight, tracking):
    widest = max(text_path(s, size, weight, tracking)[1] for s in lines)
    fitted = min(size, size * max_w / widest)
    if fitted < minimum:
        raise SystemExit(f"text too long for {max_w}px at {minimum}px: {lines}")
    return fitted


def baseline(top, line_height, size):
    # centre the cap height (0.72 em for Plus Jakarta Sans) in the line box
    return top + (line_height + 0.72 * size) / 2


def header(title, subtitle, colours, cx=W / 2, width=HEAD_W, sub_width=SUB_W, anchor="middle",
           top=HEAD_TOP, bottom=HEAD_BOTTOM, title_min=TITLE_MIN, sub_min=SUB_MIN):
    ts = fit(title, TITLE, title_min, width, TITLE_W, -0.018)
    ss = fit(subtitle, SUB, sub_min, sub_width, SUB_W8, -0.005)
    tlh, slh = TITLE_LH * ts / TITLE, SUB_LH * ss / SUB
    height = len(title) * tlh + SUB_GAP + len(subtitle) * slh
    y = top + (bottom - top - height) / 2
    out = []
    for line in title:
        out.append(outlined(line, cx, baseline(y, tlh, ts), ts, colours["title"], TITLE_W, anchor))
        y += tlh
    y += SUB_GAP
    for line in subtitle:
        out.append(outlined(line, cx, baseline(y, slh, ss), ss, colours["body"], SUB_W8, anchor, -0.005))
        y += slh
    return "\n".join(out)


def badge(shape, icon):
    cx, cy = W / 2, BADGE_TOP + BADGE / 2
    g = BADGE * GLYPH
    s = g / 24
    return (f'<path d="{shape_path(shape, cx, cy, BADGE)}" fill="{ACCENT}"/>\n'
            f'<path transform="translate({f(cx - 12 * s)} {f(cy - 12 * s)}) scale({f(s)})" d="{ICONS[icon]}" '
            f'fill="{ON_ACCENT}"/>')


# ---------------------------------------------------------------------------- phone
def shadow_filter(name, a, b):
    return (f'<filter id="{name}" x="-20%" y="-20%" width="140%" height="140%" color-interpolation-filters="sRGB">'
            f'<feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="rgb({INK})" flood-opacity="{a}"/>'
            f'<feDropShadow dx="0" dy="28" stdDeviation="26" flood-color="rgb({INK})" flood-opacity="{b}"/>'
            f'</filter>')


def phone(images, edge, shadow="phone-shadow"):
    """images: [(href, clip)] where clip is None, "left" or "right" (split slide)."""
    x, y = PHONE_X, PHONE_Y
    sx, sy = x + BEZEL, y + BEZEL
    out = []
    bx = x + PHONE_W - 2
    for top, h in ((0.205, 0.07), (0.31, 0.12)):
        out.append(f'<rect x="{f(bx)}" y="{f(y + top * PHONE_H)}" width="5" height="{f(h * PHONE_H)}" rx="2" '
                   f'fill="{FRAME}"/>')
    out.append(f'<rect x="{f(x)}" y="{f(y)}" width="{PHONE_W}" height="{PHONE_H}" rx="{PHONE_R}" fill="{FRAME}" '
               f'filter="url(#{shadow})"/>')
    out.append(f'<rect x="{f(x + 0.5)}" y="{f(y + 0.5)}" width="{PHONE_W - 1}" height="{PHONE_H - 1}" '
               f'rx="{PHONE_R - 0.5}" fill="none" stroke="{edge}" stroke-width="1"/>')
    out.append(f'<clipPath id="screen"><rect x="{f(sx)}" y="{f(sy)}" width="{SCREEN_W}" height="{SCREEN_H}" '
               f'rx="{SCREEN_R}"/></clipPath>')
    half = {"left": (sx, SCREEN_W / 2), "right": (sx + SCREEN_W / 2, SCREEN_W / 2)}
    for i, (href, clip) in enumerate(images):
        img = (f'<image href="{href}" x="{f(sx)}" y="{f(sy)}" width="{SCREEN_W}" height="{SCREEN_H}" '
               f'preserveAspectRatio="xMidYMin slice"/>')
        if clip:
            hx, hw = half[clip]
            out.append(f'<clipPath id="half{i}"><rect x="{f(hx)}" y="{f(sy)}" width="{f(hw)}" height="{SCREEN_H}"/>'
                       f'</clipPath>')
            img = f'<g clip-path="url(#half{i})">{img}</g>'
        out.append(f'<g clip-path="url(#screen)">{img}</g>')
    return "\n".join(out)


def callout(href, crop):
    cx, cy, cw, ch = crop
    k = CALLOUT_W / cw
    h = ch * k
    x, y = CALLOUT_X, CALLOUT_TOP
    return (f'<clipPath id="callout"><rect x="{x}" y="{y}" width="{CALLOUT_W}" height="{f(h)}" rx="{CALLOUT_R}"/>'
            f'</clipPath>\n'
            f'<rect x="{x}" y="{y}" width="{CALLOUT_W}" height="{f(h)}" rx="{CALLOUT_R}" fill="#FFFFFF" '
            f'filter="url(#callout-shadow)"/>\n'
            f'<g clip-path="url(#callout)"><image href="{href}" x="{f(x - cx * k)}" y="{f(y - cy * k)}" '
            f'width="{f(1080 * k)}" height="{f(2400 * k)}"/></g>\n'
            f'<rect x="{x + 0.5}" y="{f(y + 0.5)}" width="{CALLOUT_W - 1}" height="{f(h - 1)}" rx="{CALLOUT_R}" '
            f'fill="none" stroke="rgb({INK})" stroke-opacity="0.08"/>')


def backdrop(shape, side, fill):
    cx = W / 2 + (-BACKDROP_SHIFT if side == "left" else BACKDROP_SHIFT)
    return f'<path d="{shape_path(shape, cx, BACKDROP_TOP + BACKDROP / 2, BACKDROP, BACKDROP_TURN)}" fill="{fill}"/>'


def credit(lines, fill):
    """One or two centred credit lines under the phone, each scaled down to fit the slide width."""
    out = []
    for n, line in enumerate(lines):
        size = 18 * min(1.0, (W - 64) / text_path(line, 18, 450, 0)[1])
        out.append(outlined(line, W / 2, H - 22 - 24 * (len(lines) - 1 - n), size, fill, 450, tracking=0))
    return "\n".join(out)


def document(body, defs=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">\n'
            f'<defs>{defs}</defs>\n{body}\n</svg>\n')


# ---------------------------------------------------------------------------- slides
# The captures show openly licensed artworks (design/marketing/store/image-credits.json) served to
# the real app by the QA fixture server, never provider content (no rights to publish it). Each slide
# credits the works it shows as their licences ask (author, licence, changes; ESA/Webb's exact
# credit line); the full list is in design/marketing/store/CREDITS.md.
REVOY = "David Revoy, CC BY 4.0"
WEBB_PILLARS = "NASA, ESA, CSA, STScI; J. DePasquale, A. Koekemoer, A. Pagan (STScI), CC BY 4.0"
WEBB_CLIFFS = "NASA, ESA, CSA, and STScI, CC BY 4.0"
FIXTURE = "Cropped; shown through a test server, not provider content · full credits in the source repository"
CREDITS = {
    "01-intro": [f"Art: {REVOY} · \u201cFold\u201d by Jakub Steiner / GNOME, CC BY-SA 3.0 · cropped · Webb image:",
                 WEBB_PILLARS],
    "02-discover": [f"Art: {REVOY}", FIXTURE],
    "03-colour": [f"Art: {REVOY}", FIXTURE],
    "04-viewer": ["Art: Sintel concept art \u201cIshtar dragons\u201d by David Revoy / Blender Foundation, CC BY 3.0",
                  FIXTURE],
    "05-save": ["Art: \u201cTalk To Me\u201d by Stephane Wootha Richard, CC BY-SA 4.0", FIXTURE],
    "06-library": [f"Art: \u201cTalk To Me\u201d by Stephane Wootha Richard, CC BY-SA 4.0 · {REVOY} · cropped · "
                   f"Webb: {WEBB_CLIFFS}", WEBB_PILLARS],
    "07-appearance": ["Art: \u201cFold\u201d, \u201cProgressive Trout\u201d by Jakub Steiner / GNOME, CC BY-SA 3.0 · cropped",
                      "\u201cAltai\u201d by Alesya Khoteeva, \u201cSub-Arctic\u201d by Krystian Zajdel / KDE, CC BY-SA 4.0"],
}
# (stem, theme, shape, side, icon, title lines, subtitle lines, screen, callout, credit)
SLIDES = [
    ("01-intro", "light", "cookie9", "right", "compass_northwest",
     ["Find your next", "wallpaper."], ["Browse independent wallpaper sources."],
     "01-explore-light", None, CREDITS["01-intro"]),
    ("02-discover", "dark", "squircle", "left", "search",
     ["One source at a time."], ["Wallhaven or Alpha Coders,", "each with its own filters."],
     "02-alpha-dark", None, CREDITS["02-discover"]),
    ("03-colour", "light", "clover4", "right", "color",
     ["Search by colour."], ["Pick one colour, or up to five", "for a whole palette."],
     "03-colour-light", ("03-colour-form-light", (0, 500, 1080, 330)), CREDITS["03-colour"]),
    ("04-viewer", "dark", "arch", "left", "image",
     ["Every detail, up close."], ["A full-screen viewer with size,", "source and colours."],
     "04-viewer-dark", None, CREDITS["04-viewer"]),
    ("05-save", "light", "sunny", "right", "arrow_download",
     ["Save the full", "resolution."], ["Straight to Pictures, with no", "storage permission."],
     "05-save-light", None, CREDITS["05-save"]),
    ("06-library", "amoled", "pentagon", "left", "heart",
     ["Keep your favourites", "close."], ["Favourites, collections and", "downloads, on your device."],
     "06-library-amoled", None, CREDITS["06-library"]),
]
# The split slide: light left, dark with AMOLED right.
SPLIT = ("07-appearance", "clover8", "weather_moon",
         (["Bright by day,"], ["A light theme while", "the sun is up."]),
         (["black at night."], ["Dark, or pure black", "on AMOLED screens."]),
         ("07-explore-light", "07-explore-amoled"), CREDITS["07-appearance"])


def compose(slide, href):
    _, theme, shape, side, icon, title, subtitle, screen, extra, source = slide
    c = THEMES[theme]
    defs = shadow_filter("phone-shadow", *c["shadow"]) + shadow_filter("callout-shadow", 0.10, 0.22)
    body = [f'<rect width="{W}" height="{H}" fill="{c["bg"]}"/>',
            backdrop(shape, side, c["backdrop"]),
            badge(shape, icon),
            header(title, subtitle, c),
            phone([(href(screen), None)], c["edge"])]
    if extra:
        body.append(callout(href(extra[0]), extra[1]))
    body.append(credit(source, c["credit"]))
    return document("\n".join(body), defs)


def compose_split(href):
    _, shape, icon, left, right, (light_screen, dark_screen), source = SPLIT
    lc, dc = THEMES["light"], THEMES["amoled"]
    defs = (shadow_filter("phone-shadow", *dc["shadow"]) +
            f'<clipPath id="left-half"><rect width="{W // 2}" height="{H}"/></clipPath>'
            f'<clipPath id="right-half"><rect x="{W // 2}" width="{W // 2}" height="{H}"/></clipPath>')
    col, gap = 432, 56
    lx, rx = MARGIN + col, MARGIN + col + gap
    body = [
        f'<rect width="{W // 2}" height="{H}" fill="{lc["bg"]}"/>',
        f'<rect x="{W // 2}" width="{W // 2}" height="{H}" fill="{dc["bg"]}"/>',
        f'<g clip-path="url(#left-half)">{backdrop(shape, "left", lc["backdrop"])}</g>',
        f'<g clip-path="url(#right-half)">{backdrop(shape, "left", dc["backdrop"])}</g>',
        badge(shape, icon),
        header(left[0], left[1], lc, cx=lx, width=col, sub_width=col, anchor="end", title_min=48, sub_min=28),
        header(right[0], right[1], dc, cx=rx, width=col, sub_width=col, anchor="start", title_min=48, sub_min=28),
        phone([(href(light_screen), "left"), (href(dark_screen), "right")], dc["edge"]),
        f'<g clip-path="url(#left-half)">{credit(source, lc["credit"])}</g>',
        f'<g clip-path="url(#right-half)">{credit(source, dc["credit"])}</g>',
    ]
    return document("\n".join(body), defs)


# ---------------------------------------------------------------------------- build
def linked(name):
    return f"screens/{name}.png"


def embedded(name):
    return "data:image/png;base64," + base64.b64encode((SCREENS / f"{name}.png").read_bytes()).decode()


def flatten(src: Path, dst: Path):
    """Opaque sRGB, no metadata: stores reject alpha and the bytes stay reproducible."""
    dst.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["magick", str(src), "-background", "#FFFFFF", "-alpha", "remove", "-alpha", "off",
                    "-colorspace", "sRGB", "-strip", "-define", "png:exclude-chunks=date,time", str(dst)], check=True)


def chromium(svg: Path, png: Path):
    exe = shutil.which("chromium") or shutil.which("google-chrome-stable")
    if not exe:
        raise SystemExit("Chromium not found (reference renderer)")
    with tempfile.TemporaryDirectory() as tmp:
        raw = Path(tmp) / "raw.png"
        subprocess.run([exe, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-sandbox",
                        "--force-color-profile=srgb", "--force-device-scale-factor=1", "--default-background-color=FFFFFFFF",
                        f"--user-data-dir={tmp}/profile", f"--window-size={W},{H}", f"--screenshot={raw}",
                        svg.resolve().as_uri()], check=True, capture_output=True)
        flatten(raw, png)


def resvg(svg: Path, png: Path):
    png.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["resvg", "-w", str(W), "-h", str(H), str(svg), str(png)], check=True)


def difference(a: Path, b: Path) -> float:
    """Share of pixels that differ by more than 8 % between two renders."""
    r = subprocess.run(["magick", "compare", "-metric", "AE", "-fuzz", "8%", str(a), str(b), "null:"],
                       capture_output=True, text=True)
    return float(r.stderr.split()[0]) / (W * H)


def build():
    docs = {s[0]: (compose(s, linked), compose(s, embedded), [s[7]] + ([s[8][0]] if s[8] else []))
            for s in SLIDES}
    docs[SPLIT[0]] = (compose_split(linked), compose_split(embedded), list(SPLIT[5]))
    for stem, (master, portable, screens) in docs.items():
        for n in screens:
            if not (SCREENS / f"{n}.png").is_file():
                raise SystemExit(f"missing screen {n}.png in {SCREENS}")
        (STORE / "source" / f"{stem}.svg").write_text(master)
        out = BUILD / "svg" / f"{stem}.svg"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(portable)
    report = []
    for stem in docs:
        svg = BUILD / "svg" / f"{stem}.svg"
        png = STORE / "1080x1920" / f"{stem}.png"
        chromium(svg, png)
        check = BUILD / "resvg" / f"{stem}.png"
        resvg(svg, check)
        flatten(check, check)
        webp = BUILD / "webp" / f"{stem}.webp"
        webp.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["cwebp", "-quiet", "-q", "92", "-sharp_yuv", "-m", "6", str(png), "-o", str(webp)], check=True)
        report.append((stem, difference(png, check)))
    pngs = [STORE / "1080x1920" / f"{s}.png" for s in docs]
    subprocess.run(["magick", "montage", *map(str, pngs), "-tile", f"{len(pngs)}x1", "-geometry", "360x640+16+16",
                    "-background", "#E6E8EE", str(BUILD / "contact-sheet.png")], check=True)
    for stem, share in report:
        print(f"{stem}: Chromium vs resvg differ on {share:.2%} of pixels")
    print(f"{len(docs)} compositions; exports in {(STORE / '1080x1920').relative_to(REPO)}, "
          f"{BUILD.relative_to(REPO)}")


if __name__ == "__main__":
    build()
