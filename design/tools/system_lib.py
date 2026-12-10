"""Shared drawing helpers for the WallHub component sheet and product studies (SVG, rendered with rsvg-convert).

Rules: colours are read ONLY from design/system/tokens/ (colors-data.json for resolved role colours,
wallhub.tokens.json for shapes, spacing, typography and the android.splash.* references) at render time. Nothing here
hardcodes a hex value. Text is the real Plus Jakarta Sans and icons are the real Fluent glyphs from fluent_icons_kit:
rsvg is pointed at both font folders through a generated fontconfig file (see `render_png`).
"""
import base64
import json
import os
import re
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TOK_DIR = ROOT / "design/system/tokens"
FONT_DIR = ROOT / "design/system/typography/fonts"
KIT = Path(os.environ.get("FLUENT_ICONS_KIT",
                          Path.home() / ".pub-cache/hosted/pub.dev/fluent_icons_kit-0.1.2"))
TOKENS = json.loads((TOK_DIR / "wallhub.tokens.json").read_text())
COLORS = json.loads((TOK_DIR / "colors-data.json").read_text())


# ------------------------------------------------------------------ tokens
def _node(path):
    n = TOKENS
    for p in path.split("."):
        n = n[p]
    return n


def tok(path):
    """Raw token value (resolves {ref} chains and unwraps $value)."""
    n = _node(path)
    n = n.get("$value", n.get("value", n)) if isinstance(n, dict) else n
    if isinstance(n, str) and re.fullmatch(r"\{[^}]+\}", n):
        return tok(n[1:-1])
    return n


def px(path):
    """Numeric px/dp of a token such as shape.large -> 16.0 (full = 9999)."""
    return float(re.match(r"[-\d.]+", str(tok(path))).group(0))


def brand(name):
    return COLORS["brand"][name]


def palette(name):
    return COLORS["palette"][name]


def ref_color(path):
    """Colour for a token whose value is a {palette.x.y}/{brand.x} reference (e.g. android.splash.*)."""
    v = tok(path)
    if isinstance(v, str) and v.startswith("#"):
        return v
    n = _node(path)
    n = n.get("$value", n.get("value", n)) if isinstance(n, dict) else n
    while isinstance(n, str) and n.startswith("{"):
        key = n[1:-1]
        if key.startswith("palette."):
            return COLORS["palette"][key[len("palette."):]]
        if key.startswith("brand."):
            return COLORS["brand"][key[len("brand."):]]
        n = _node(key)
        n = n.get("$value", n.get("value", n)) if isinstance(n, dict) else n
    return n


class Theme:
    def __init__(self, mode):
        self.mode = mode
        self.c = COLORS[mode]

    def __call__(self, role):
        return self.c[role]

    def with_alpha(self, role):  # helper for readability
        return self.c[role]


def type_style(name, emphasized=False):
    s = tok("typography.scale." + name)
    w = tok("typography.emphasizedWeight." + name) if emphasized else s["fontWeight"]
    return float(s["fontSize"].rstrip("px")), int(w)


# ------------------------------------------------------------------ icons
_ICONS = {}


def _load_icons():
    if _ICONS:
        return
    for style in ("line", "filled"):
        txt = (KIT / f"lib/src/generated/{style}_icons.g.dart").read_text()
        for m in re.finditer(r"IconData get (\w+) => const IconData\((0x[0-9a-f]+)", txt):
            _ICONS[(style, m.group(1))] = int(m.group(2), 16)


def has_icon(name):
    _load_icons()
    return ("line", name) in _ICONS and ("filled", name) in _ICONS


# ------------------------------------------------------------------ SVG builder
def esc(s):
    return str(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


class Svg:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.defs, self.body, self._n = [], [], 0

    def uid(self, p="i"):
        self._n += 1
        return f"{p}{self._n}"

    def add(self, s):
        self.body.append(s)

    def rect(self, x, y, w, h, r=0, fill="none", stroke=None, sw=1, opacity=None, extra=""):
        r = min(r, h / 2, w / 2)
        a = f' stroke="{stroke}" stroke-width="{sw}"' if stroke else ""
        o = f' opacity="{opacity}"' if opacity is not None else ""
        self.add(f'<rect x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" rx="{r:g}" fill="{fill}"{a}{o} {extra}/>')

    def circle(self, cx, cy, r, fill="none", stroke=None, sw=1, opacity=None):
        a = f' stroke="{stroke}" stroke-width="{sw}"' if stroke else ""
        o = f' opacity="{opacity}"' if opacity is not None else ""
        self.add(f'<circle cx="{cx:g}" cy="{cy:g}" r="{r:g}" fill="{fill}"{a}{o}/>')

    def path(self, d, fill="none", stroke=None, sw=1, cap="round", extra=""):
        a = f' stroke="{stroke}" stroke-width="{sw}" stroke-linecap="{cap}" stroke-linejoin="round"' if stroke else ""
        self.add(f'<path d="{d}" fill="{fill}"{a} {extra}/>')

    def line(self, x1, y1, x2, y2, stroke, sw=1, cap="butt", dash=None):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        self.add(f'<line x1="{x1:g}" y1="{y1:g}" x2="{x2:g}" y2="{y2:g}" stroke="{stroke}" stroke-width="{sw}" '
                 f'stroke-linecap="{cap}"{d}/>')

    def text(self, x, y, s, size, fill, weight=400, anchor="start", opacity=None, spacing=None):
        o = f' opacity="{opacity}"' if opacity is not None else ""
        ls = f' letter-spacing="{spacing}"' if spacing is not None else ""
        self.add(f'<text x="{x:g}" y="{y:g}" font-family="Plus Jakarta Sans" font-size="{size:g}" '
                 f'font-weight="{weight}" fill="{fill}" text-anchor="{anchor}"{o}{ls}>{esc(s)}</text>')

    def label(self, x, y, s, style, fill, anchor="start", emphasized=False):
        """Text with a typography token (baseline y)."""
        size, w = type_style(style, emphasized)
        self.text(x, y, s, size, fill, w, anchor)

    def icon(self, name, cx, cy, size, fill, filled=False, opacity=None):
        _load_icons()
        cp = _ICONS[("filled" if filled else "line", name)]
        fam = "FluentKitFilled" if filled else "FluentKitLine"
        o = f' opacity="{opacity}"' if opacity is not None else ""
        # glyph box is a square of `size`; baseline sits ~ 0.82 of the em from the top for these fonts
        self.add(f'<text x="{cx:g}" y="{cy + size * 0.34:g}" font-family="{fam}" font-size="{size:g}" '
                 f'fill="{fill}" text-anchor="middle"{o}>&#x{cp:x};</text>')

    def shadow(self, level=2):
        fid = f"sh{level}"
        if not any(fid in d for d in self.defs):
            self.defs.append(f'<filter id="{fid}" x="-30%" y="-30%" width="160%" height="170%">'
                             f'<feDropShadow dx="0" dy="{level}" stdDeviation="{level * 1.3:g}" flood-color="#000" '
                             f'flood-opacity="0.22"/></filter>')
        return f'filter="url(#{fid})"'

    def clip_round(self, x, y, w, h, r):
        cid = self.uid("c")
        self.defs.append(f'<clipPath id="{cid}"><rect x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" rx="{r:g}"/></clipPath>')
        return cid

    def group(self, attrs=""):
        self.add(f"<g {attrs}>")

    def end(self):
        self.add("</g>")

    def render(self):
        return (f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" '
                f'width="{self.w:g}" height="{self.h:g}" viewBox="0 0 {self.w:g} {self.h:g}">'
                f'<defs>{"".join(self.defs)}</defs>{"".join(self.body)}</svg>')


# ------------------------------------------------------------------ rendering
_FC = None


def _fontconfig():
    global _FC
    if _FC:
        return _FC
    d = Path(tempfile.mkdtemp(prefix="wallhub-fc-"))
    conf = d / "fonts.conf"
    conf.write_text(f'<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig>'
                    f'<dir>{FONT_DIR}</dir><dir>{KIT / "assets/fonts"}</dir><cachedir>{d / "cache"}</cachedir></fontconfig>')
    _FC = conf
    return conf


def render_png(svg_text, out, scale=1.0, width=None):
    env = dict(os.environ, FONTCONFIG_FILE=str(_fontconfig()))
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False, encoding="utf-8") as f:
        f.write(svg_text)
    cmd = ["rsvg-convert", "-z", str(scale), f.name, "-o", str(out)]
    if width:
        cmd = ["rsvg-convert", "-w", str(width), f.name, "-o", str(out)]
    subprocess.run(cmd, check=True, env=env)
    os.unlink(f.name)


def render_to_png_bytes(svg_text, width):
    out = Path(tempfile.mktemp(suffix=".png"))
    render_png(svg_text, out, width=width)
    data = out.read_bytes()
    out.unlink()
    return data


def data_uri(png_bytes):
    return "data:image/png;base64," + base64.b64encode(png_bytes).decode()
