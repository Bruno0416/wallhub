"""Official WallHub wallpapers (SVG masters, 9:20 portrait, viewBox 900x2000).

Built from the swatch kit of graphics_lib. feTurbulence grain is used in these wallpaper
masters only (never in logos); it is generated in-SVG, no rasters.
"""
import math
from graphics_lib import (NIGHT, MINT, AZURE, VIOLET, LAVENDER, SPARK, STEP, RING_R, END_R,
                          HUB_R, mix, ramp)
import graphics_lib as g

W, H = 900, 2000

GRAIN = '''    <filter id="grain" x="0" y="0" width="100%" height="100%" color-interpolation-filters="sRGB">
      <feTurbulence type="fractalNoise" baseFrequency="0.7" numOctaves="2" seed="11" result="n"/>
      <feColorMatrix in="n" type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0.9 0.9 0 0 -0.62"/>
    </filter>'''


def doc(title, defs, body):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}">\n  <title>{title}</title>\n'
            f'  <defs>\n{defs}\n  </defs>\n{body}\n</svg>\n')


SW = f'    <path id="sw" d="{g.d_of(g.SWATCH)}"/>'


def use(i, x, y, rot, s, fill, extra=""):
    return (f'  <use href="#sw" transform="translate({x:g} {y:g}) rotate({rot:g}) scale({s:g})" '
            f'fill="{fill}"{extra}/>')


def hub(x, y, r, fill):
    return f'  <circle cx="{x:g}" cy="{y:g}" r="{r:.2f}" fill="{fill}"/>'


def grain(opacity):
    return f'  <rect width="{W}" height="{H}" filter="url(#grain)" opacity="{opacity}"/>'


# 1 ------------------------------------------------------------ bloom
def bloom():
    cx, cy = 450, 1380
    defs = SW + f'''
    <radialGradient id="glow" cx="{cx}" cy="{cy}" r="1300" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#1C2F55"/><stop offset="0.55" stop-color="#132340"/>
      <stop offset="1" stop-color="{NIGHT}"/>
    </radialGradient>
''' + GRAIN
    body = [f'  <rect width="{W}" height="{H}" fill="url(#glow)"/>']
    pal = [MINT, AZURE, VIOLET, LAVENDER]
    for i in range(15):
        body.append(use(i, cx, cy, i * STEP, 9.2, ramp(pal, i / 15, loop=True)))
    body.append(hub(cx, cy, HUB_R * 9.2 * 0.8, SPARK))
    body.append(grain(0.07))
    return doc("WallHub wallpaper: Fan Bloom", defs, "\n".join(body))


# 2 ------------------------------------------------------------ quiet fan (dark minimal)
def quiet_fan():
    px, py = 250, 1850
    defs = SW + "\n" + GRAIN
    body = [f'  <rect width="{W}" height="{H}" fill="{NIGHT}"/>']
    tones = ["#152840", "#1A3050", "#213B63", "#2A4A7B", "#35599A"]
    for i in range(5):
        body.append(use(i, px, py, i * STEP - 14, 21, tones[i]))
    body.append(use(5, px, py, 5 * STEP - 14, 21, LAVENDER))
    body.append(hub(px, py, 12, SPARK))
    body.append(grain(0.06))
    return doc("WallHub wallpaper: Quiet Fan", defs, "\n".join(body))


# 3 ------------------------------------------------------------ chromatic burst (vibrant)
def chroma():
    cx, cy = 330, 1380
    defs = SW + "\n" + GRAIN
    bg = "#241552"
    body = [f'  <rect width="{W}" height="{H}" fill="{bg}"/>']
    stops = [MINT, AZURE, VIOLET, LAVENDER, "#F2EEFF"]
    for i in range(15):
        body.append(use(i, cx, cy, i * STEP, 30, ramp(stops, i / 15, loop=True)))
    for i in range(15):   # a second, small bloom in the eye of the first, half a step off
        body.append(use(i, cx, cy, i * STEP + STEP / 2, 8.6, ramp(stops[::-1], i / 15, loop=True)))
    body.append(hub(cx, cy, 40, SPARK))
    body.append(grain(0.04))
    return doc("WallHub wallpaper: Chromatic Burst", defs, "\n".join(body))


# 4 ------------------------------------------------------------ amoled halo
def amoled():
    cx, cy = 450, 1380
    defs = ""
    body = [f'  <rect width="{W}" height="{H}" fill="#000000"/>']
    dim = lambda c, k: mix("#000000", c, k)
    rings = [  # (radius, half-width, from, to, colour, brightness)
        (150, 22, -200, 20, MINT, 0.62),
        (230, 22, -150, 95, AZURE, 0.58),
        (310, 22, -60, 175, VIOLET, 0.72),
        (390, 22, -250, -40, LAVENDER, 0.52),
        (470, 22, -110, 40, AZURE, 0.34),
    ]
    for r, w, a1, a2, c, k in rings:
        d = g.arc_capsule_d(a1, a2, r=r, w=w)
        d = g.arc_capsule_d(a1, a2, r=r, w=w, tx=cx, ty=cy)
        body.append(f'  <path d="{d}" fill="{dim(c, k)}"/>')
    body.append(hub(cx, cy, 30, SPARK))
    return doc("WallHub wallpaper: AMOLED Orbits", defs, "\n".join(body))


# 5 ------------------------------------------------------------ organic tide
def tide():
    cx, cy = 560, 1900
    defs = GRAIN
    body = [f'  <rect width="{W}" height="{H}" fill="#101F36"/>']
    w = 30
    gap = 14
    spans = [(-100, -45), (-150, 10), (-80, 40), (-170, -30), (-60, 62), (-135, 20),
             (-95, 5), (-175, -55), (-70, 30), (-120, -20), (-90, 50), (-160, -75)]
    cols = [LAVENDER, VIOLET, AZURE, MINT]
    r = 300
    for n, (a1, a2) in enumerate(spans):
        # slow drift of the start angle makes the stack read as a tide line
        c = ramp([MINT, AZURE, VIOLET, LAVENDER], n / (len(spans) - 1))
        d = g.arc_capsule_d(a1, a2, r=r, w=w, tx=cx, ty=cy)
        body.append(f'  <path d="{d}" fill="{c}"/>')
        r += 2 * w + gap
    body.append(hub(cx + 40, cy - 40, 0, SPARK))
    body.append(grain(0.05))
    return doc("WallHub wallpaper: Tide", defs, "\n".join(body))


WALLPAPERS = {
    "fan-bloom": bloom,
    "quiet-fan": quiet_fan,
    "chromatic-burst": chroma,
    "amoled-orbits": amoled,
    "tide": tide,
}


def build(out):
    d = out / "wallpapers"
    d.mkdir(parents=True, exist_ok=True)
    for name, fn in WALLPAPERS.items():
        (d / f"{name}.svg").write_text(fn())
