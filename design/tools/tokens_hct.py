#!/usr/bin/env python3
"""Minimal HCT (CAM16 hue/chroma + CIE L* tone) implementation, dependency-free.

Follows the Material Color Utilities definitions (CAM16 with the default viewing
conditions: D65 white point, adapting luminance ~11.72 cd/m2, background L*=50,
average surround). It is used only to derive tonal ramps from the brand colours.

The solver is a numeric bisection (hue and tone held fixed, chroma reduced until the
colour is inside sRGB), not the closed-form HctSolver of material-color-utilities, so
results can differ by one or two sRGB steps from the Dart implementation. The exact
Dart values come from running MorphColorScheme at build time; this tool is the
documented derivation of the canonical JSON, which is the single source of truth.
"""
from __future__ import annotations

import math

_M16 = [[0.401288, 0.650173, -0.051461],
        [-0.250268, 1.204414, 0.045854],
        [-0.002079, 0.048952, 0.953127]]
_M16_INV = [[1.86206786, -1.01125463, 0.14918677],
            [0.38752654, 0.62144744, -0.00897398],
            [-0.01584150, -0.03412294, 1.04996444]]
_SRGB_TO_XYZ = [[0.41233895, 0.35762064, 0.18051042],
                [0.2126, 0.7152, 0.0722],
                [0.01932141, 0.11916382, 0.95034478]]
_XYZ_TO_SRGB = [[3.2413774792388685, -1.5376652402851851, -0.49885366846268053],
                [-0.9691452513005321, 1.8758853451067872, 0.04156585616912061],
                [0.05562093689691305, -0.20395524564742123, 1.0571799111220335]]
_WHITE = (95.047, 100.0, 108.883)


def _mul(m, v):
    return [sum(m[i][j] * v[j] for j in range(3)) for i in range(3)]


def lstar_to_y(l: float) -> float:
    fy = (l + 16.0) / 116.0
    return 100.0 * (fy ** 3 if fy ** 3 > 216 / 24389 else (116 * fy - 16) / (24389 / 27))


def y_to_lstar(y: float) -> float:
    y /= 100.0
    return 116.0 * y ** (1 / 3) - 16.0 if y > 216 / 24389 else y * 24389 / 27


def _delin(c: float) -> float:
    c = max(0.0, min(1.0, c))
    return 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055


def _lin(v: int) -> float:
    c = v / 255.0
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


# viewing conditions
_LA = 200.0 / math.pi * lstar_to_y(50.0) / 100.0
_BG = 50.0
_SURROUND = 2.0
_RGB_W = _mul(_M16, _WHITE)
_F = 0.8 + _SURROUND / 10.0
_C = (0.59 + (0.69 - 0.59) * (_F - 0.9) * 10.0) if _F >= 0.9 else (0.525 + (0.59 - 0.525) * (_F - 0.8) * 10.0)
_NC = _F
_D = max(0.0, min(1.0, _F * (1.0 - (1.0 / 3.6) * math.exp((-_LA - 42.0) / 92.0))))
_RGB_D = [_D * (100.0 / w) + 1.0 - _D for w in _RGB_W]
_K = 1.0 / (5.0 * _LA + 1.0)
_K4 = _K ** 4
_FL = _K4 * _LA + 0.1 * (1 - _K4) ** 2 * (5.0 * _LA) ** (1 / 3)
_N = lstar_to_y(_BG) / _WHITE[1]
_Z = 1.48 + math.sqrt(_N)
_NBB = 0.725 / _N ** 0.2
_NCB = _NBB


def _adapt(x: float) -> float:
    af = (_FL * abs(x) / 100.0) ** 0.42
    return math.copysign(400.0 * af / (af + 27.13), x)


_AW = (40 * _adapt(_RGB_W[0] * _RGB_D[0]) + 20 * _adapt(_RGB_W[1] * _RGB_D[1]) + _adapt(_RGB_W[2] * _RGB_D[2])) / 20.0 * _NBB


def hex_to_rgb(h: str):
    h = h.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)


def rgb_to_hex(r, g, b) -> str:
    return "#%02X%02X%02X" % (r, g, b)


def hex_to_hct(h: str):
    r, g, b = hex_to_rgb(h)
    xyz = _mul(_SRGB_TO_XYZ, [_lin(r) * 100, _lin(g) * 100, _lin(b) * 100])
    rc = _mul(_M16, xyz)
    ra, ga, ba = (_adapt(rc[i] * _RGB_D[i]) for i in range(3))
    a = (11 * ra - 12 * ga + ba) / 11.0
    bb = (ra + ga - 2 * ba) / 9.0
    u = (20 * ra + 20 * ga + 21 * ba) / 20.0
    p2 = (40 * ra + 20 * ga + ba) / 20.0
    hue = math.degrees(math.atan2(bb, a)) % 360.0
    ac = p2 * _NBB
    j = 100.0 * (ac / _AW) ** (_C * _Z)
    et = 0.25 * (math.cos(math.radians(hue) + 2.0) + 3.8)
    t = (50000.0 / 13.0 * _NC * _NCB * et) * math.hypot(a, bb) / (u + 0.305)
    alpha = t ** 0.9 * (1.64 - 0.29 ** _N) ** 0.73
    chroma = alpha * math.sqrt(j / 100.0)
    return hue, chroma, y_to_lstar(xyz[1])


def _jch_to_linear_rgb(j: float, c: float, h: float):
    """CAM16 (J, C, h) -> unclamped linear sRGB in 0..100 scale."""
    if j <= 0:
        return [0.0, 0.0, 0.0]
    alpha = 0.0 if c == 0 else c / math.sqrt(j / 100.0)
    t = (alpha / (1.64 - 0.29 ** _N) ** 0.73) ** (1 / 0.9)
    hr = math.radians(h)
    et = 0.25 * (math.cos(hr + 2.0) + 3.8)
    ac = _AW * (j / 100.0) ** (1.0 / (_C * _Z))
    p1 = 50000.0 / 13.0 * _NC * _NCB * et
    p2 = ac / _NBB
    hs, hc = math.sin(hr), math.cos(hr)
    gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11.0 * t * hc + 108.0 * t * hs)
    a, b = gamma * hc, gamma * hs
    ra = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0
    ga = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0
    ba = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0

    def un(x):
        base = max(0.0, 27.13 * abs(x) / (400.0 - abs(x)))
        return math.copysign(100.0 / _FL * base ** (1 / 0.42), x)

    rc = [un(ra) / _RGB_D[0], un(ga) / _RGB_D[1], un(ba) / _RGB_D[2]]
    xyz = _mul(_M16_INV, rc)
    return _mul(_XYZ_TO_SRGB, xyz)


def _in_gamut(lin) -> bool:
    return all(-0.05 <= v <= 100.05 for v in lin)


def hct_to_hex(hue: float, chroma: float, tone: float) -> str:
    """Closest sRGB colour with the requested hue and tone, chroma reduced to fit."""
    if tone <= 0.0:
        return "#000000"
    if tone >= 100.0:
        return "#FFFFFF"
    if chroma < 0.5:
        v = round(_delin(lstar_to_y(tone) / 100.0) * 255)
        return rgb_to_hex(v, v, v)
    target_y = lstar_to_y(tone)

    def solve_j(c):
        lo, hi = 0.0, 100.0
        for _ in range(60):
            mid = (lo + hi) / 2
            y = _jch_to_linear_rgb(mid, c, hue)
            yy = 0.2126 * y[0] + 0.7152 * y[1] + 0.0722 * y[2]
            if yy < target_y:
                lo = mid
            else:
                hi = mid
        j = (lo + hi) / 2
        return j, _jch_to_linear_rgb(j, c, hue)

    j, lin = solve_j(chroma)
    if not _in_gamut(lin):
        lo, hi = 0.0, chroma
        best = None
        for _ in range(40):
            mid = (lo + hi) / 2
            jm, lm = solve_j(mid)
            if _in_gamut(lm):
                lo, best = mid, lm
            else:
                hi = mid
        lin = best if best is not None else solve_j(0.0)[1]
    rgb = [round(_delin(v / 100.0) * 255) for v in lin]
    return rgb_to_hex(*rgb)


def relative_luminance(hex_: str) -> float:
    r, g, b = hex_to_rgb(hex_)
    return 0.2126 * _lin(r) + 0.7152 * _lin(g) + 0.0722 * _lin(b)


def contrast(fg: str, bg: str) -> float:
    a, b = relative_luminance(fg), relative_luminance(bg)
    if a < b:
        a, b = b, a
    return (a + 0.05) / (b + 0.05)


if __name__ == "__main__":
    # Self-check against Material baseline: seed #6750A4 has primary tone 40 == #6750A4
    h, c, t = hex_to_hct("#6750A4")
    print("baseline #6750A4 -> HCT", round(h, 1), round(c, 1), round(t, 1))
    print("tone 40 @ (h, 36):", hct_to_hex(h, 36, 40), "(Material: #6750A4)")
    print("tone 90 @ (h, 36):", hct_to_hex(h, 36, 90), "(Material: #EADDFF)")
    print("tone 80 @ (h, 36):", hct_to_hex(h, 36, 80), "(Material: #CFBCFF)")
    for n, v in dict(night="#0E1A2B", mint="#3DDBB5", azure="#4F8BF0", violet="#6F4DD1", lavender="#B8A1FF").items():
        hh, cc, tt = hex_to_hct(v)
        print(f"{n:9s} {v} H{hh:6.1f} C{cc:5.1f} T{tt:5.1f}  roundtrip {hct_to_hex(hh, cc, tt)}")
