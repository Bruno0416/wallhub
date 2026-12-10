#!/usr/bin/env python3
"""Generate the vector sources of the Android identity from the master symbol.

Input : design/brand/logos/symbol.svg (read-only master, 108 x 108 adaptive canvas)
Output: design/android/adaptive-icon/*.svg          layers as SVG
        design/android/adaptive-icon/*.xml          layers as Android VectorDrawable + ic_launcher.xml
        design/android/splash/res/**                reference splash resources

Nothing is redrawn: the path data (including the A arc commands) is copied verbatim from the master, so every
derived asset stays identical to it. VectorDrawable pathData supports the full SVG path grammar, arcs included.

Why the master is not rendered as is: its background <rect> has no width/height, so SVG renderers that follow SVG 1.1
(librsvg, Inkscape) draw it as nothing. The derived background layer gives the rect its explicit 108 x 108 size.

Usage: python3 design/tools/android_build.py
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MASTER = ROOT / "design/brand/logos/symbol.svg"
OUT = ROOT / "design/android"

src = MASTER.read_text(encoding="utf-8")

bg_match = re.search(r'<g id="background">\s*<rect[^>]*fill="(#[0-9A-Fa-f]{6})"', src)
if not bg_match:
    sys.exit("master background colour not found")
NIGHT = bg_match.group(1).upper()

shapes = []  # (id, kind, attrs)
for m in re.finditer(r'<path id="(swatch-\d)" fill="(#[0-9A-Fa-f]{6})" d="([^"]+)"/>', src):
    shapes.append((m.group(1), "path", {"fill": m.group(2).upper(), "d": m.group(3)}))
hub = re.search(r'<circle id="hub" cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)" fill="(#[0-9A-Fa-f]{6})"/>', src)
if len(shapes) != 4 or not hub:
    sys.exit("expected 4 swatches and the hub in the master")
cx, cy, r = (float(hub.group(i)) for i in (1, 2, 3))
HUB_FILL = hub.group(4).upper()


def circle_path(cx, cy, r):
    """A circle as two arcs, the form VectorDrawable needs (it has no <circle>)."""
    return (f"M{cx - r:g},{cy:g}a{r:g},{r:g} 0 1 0 {2 * r:g},0"
            f"a{r:g},{r:g} 0 1 0 {-2 * r:g},0z")


XMLNS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def svg_layer(name, body, title):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">\n'
            f'  <title>{title}</title>\n{body}</svg>\n')


def fg_svg(mono=False):
    lines = ['  <g id="foreground">']
    for sid, _, a in shapes:
        fill = "#000000" if mono else a["fill"]
        lines.append(f'    <path id="{sid}" fill="{fill}" d="{a["d"]}"/>')
    fill = "#000000" if mono else HUB_FILL
    lines.append(f'    <circle id="hub" cx="{cx:g}" cy="{cy:g}" r="{r:g}" fill="{fill}"/>')
    lines.append("  </g>\n")
    return "\n".join(lines)


def fg_xml(mono=False):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           f'<vector {XMLNS}',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    for sid, _, a in shapes:
        fill = "#FF000000" if mono else "#FF" + a["fill"][1:]
        out += [f'    <!-- {sid} -->', '    <path',
                f'        android:fillColor="{fill}"',
                f'        android:pathData="{a["d"]}" />']
    fill = "#FF000000" if mono else "#FF" + HUB_FILL[1:]
    out += ['    <!-- hub -->', '    <path', f'        android:fillColor="{fill}"',
            f'        android:pathData="{circle_path(cx, cy, r)}" />', '</vector>', '']
    return "\n".join(out)


def write(rel, text):
    p = OUT / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding="utf-8")
    print("wrote", p.relative_to(ROOT))


A = "adaptive-icon/"
write(A + "ic_launcher_foreground.svg", svg_layer("fg", fg_svg(), "WallHub adaptive icon - foreground"))
write(A + "ic_launcher_monochrome.svg",
      svg_layer("mono", fg_svg(mono=True), "WallHub adaptive icon - monochrome (themed icon layer)"))
write(A + "ic_launcher_background.svg", svg_layer(
    "bg", f'  <g id="background">\n    <rect width="108" height="108" fill="{NIGHT}"/>\n  </g>\n',
    "WallHub adaptive icon - background (Night)"))

write(A + "ic_launcher_foreground.xml", fg_xml())
write(A + "ic_launcher_monochrome.xml", fg_xml(mono=True))
write(A + "ic_launcher_background.xml", "\n".join([
    '<?xml version="1.0" encoding="utf-8"?>',
    f'<vector {XMLNS}', '    android:width="108dp"', '    android:height="108dp"',
    '    android:viewportWidth="108"', '    android:viewportHeight="108">',
    '    <path', f'        android:fillColor="#FF{NIGHT[1:]}"',
    '        android:pathData="M0,0h108v108h-108z" />', '</vector>', '']))
write(A + "ic_launcher.xml", "\n".join([
    '<?xml version="1.0" encoding="utf-8"?>',
    f'<adaptive-icon {XMLNS}>',
    '    <background android:drawable="@drawable/ic_launcher_background" />',
    '    <foreground android:drawable="@drawable/ic_launcher_foreground" />',
    '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />',
    '</adaptive-icon>', '']))

# Splash reference resources (proposed values; the tokens work may refine the light colour).
sys.path.insert(0, str(Path(__file__).resolve().parent))
from system_lib import ref_color  # noqa: E402  (colours come from design/system/tokens, never hardcoded)
LIGHT_BG = ref_color("android.splash.background.light").upper()
DARK_BG = ref_color("android.splash.background.dark").upper()
ICON_BG = ref_color("android.splash.iconBackground").upper()
write("splash/res/values/splash_colors.xml", "\n".join([
    '<?xml version="1.0" encoding="utf-8"?>', '<resources>',
    '    <!-- Generated from tokens android.splash.*: light = palette.primary.96, dark and icon tile = brand.night. -->',
    f'    <color name="splash_background">{LIGHT_BG}</color>',
    f'    <color name="splash_icon_background">{ICON_BG}</color>', '</resources>', '']))
write("splash/res/values-night/splash_colors.xml", "\n".join([
    '<?xml version="1.0" encoding="utf-8"?>', '<resources>',
    f'    <color name="splash_background">{DARK_BG}</color>',
    f'    <color name="splash_icon_background">{ICON_BG}</color>', '</resources>', '']))
write("splash/res/values-v31/splash_theme.xml", "\n".join([
    '<?xml version="1.0" encoding="utf-8"?>', '<resources>',
    '    <!-- Android 12+ platform attributes. API 29-30 (no platform splash API) need the compat library or a windowBackground fallback: see splash.md. -->',
    '    <style name="LaunchTheme" parent="@android:style/Theme.DeviceDefault.NoActionBar">',
    '        <item name="android:windowSplashScreenBackground">@color/splash_background</item>',
    '        <item name="android:windowSplashScreenAnimatedIcon">@drawable/ic_launcher_foreground</item>',
    '        <item name="android:windowSplashScreenIconBackgroundColor">@color/splash_icon_background</item>',
    '    </style>', '</resources>', '']))
