#!/usr/bin/env python3
"""Re-render the whole design system evidence from the tokens with one command:

    design/tools/system_render.sh        (wraps this script and the Android scripts)

Outputs
  design/system/components/components-{light,dark}.png
  design/system/product-studies/{1..6}-<study>-{light,dark}.png and overview.png
  design/system/motion/easing-curves.png
Colours are read from design/system/tokens/ at render time; nothing is hardcoded.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import system_components  # noqa: E402
import system_studies  # noqa: E402
from system_lib import ROOT, COLORS, Svg, Theme, data_uri, render_png, render_to_png_bytes, tok  # noqa: E402


def components():
    out = ROOT / "design/system/components"
    out.mkdir(parents=True, exist_ok=True)
    for mode in ("light", "dark"):
        render_png(system_components.build(mode).render(), out / f"components-{mode}.png")
        print("wrote", (out / f"components-{mode}.png").relative_to(ROOT))


def studies():
    out = ROOT / "design/system/product-studies"
    out.mkdir(parents=True, exist_ok=True)
    frames = {}
    for i, (key, name, fn) in enumerate(system_studies.STUDIES, 1):
        for mode in ("light", "dark"):
            svg = fn(mode).render()
            p = out / f"{i}-{key}-{mode}.png"
            render_png(svg, p, scale=2)
            frames[(i, mode)] = p
            print("wrote", p.relative_to(ROOT))
    # overview: 6 columns x 2 rows (light, dark), each frame at 0.5 scale
    fw, fh = 412 / 2, (915 + system_studies.CAP) / 2
    gap, top, side = 18, 96, 30
    W = int(side * 2 + 6 * fw + 5 * gap)
    H = int(top + 2 * fh + 2 * 48 + 20)
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, COLORS["light"]["surfaceContainerHighest"])
    th = Theme("light")
    s.text(side, 40, "WallHub product studies: six concept screens, light and dark", 22, th("onSurface"), 700)
    s.text(side, 58, "Concept, not final UI. Thumbnails are the brand's abstract wallpapers; the provider is Wallhaven.", 12, th("onSurfaceVariant"))
    for r, mode in enumerate(("light", "dark")):
        y = top + r * (fh + 48)
        s.rect(0, y - 12, W, fh + 36, 0, COLORS[mode]["surfaceDim" if mode == "dark" else "surfaceContainerHigh"], opacity=1)
        for i, (key, name, fn) in enumerate(system_studies.STUDIES, 1):
            x = side + (i - 1) * (fw + gap)
            png = frames[(i, mode)].read_bytes()
            s.add(f'<image x="{x:g}" y="{y:g}" width="{fw:g}" height="{fh:g}" xlink:href="{data_uri(png)}"/>')
            s.text(x + fw / 2, y + fh + 16, f"{i} {name}", 12, COLORS[mode]["onSurface"], 600, "middle")
    p = out / "overview.png"
    render_png(s.render(), p, scale=1.5)
    print("wrote", p.relative_to(ROOT))


def easing():
    out = ROOT / "design/system/motion"
    out.mkdir(parents=True, exist_ok=True)
    names = ["standard", "spatial", "enter", "exit", "emphasized", "emphasizedDecelerate", "emphasizedAccelerate",
             "standardDecelerate", "standardAccelerate", "linear"]
    th = Theme("light")
    cw, ch = 170, 190
    W = 30 + 5 * cw
    H = 70 + 2 * ch
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, th("surface"))
    s.text(30, 36, "MorphMotion curves (morph_expressive 1.0.0), from tokens motion.easing.*", 18, th("onSurface"), 700)
    for i, n in enumerate(names):
        x1, y1, x2, y2 = tok("motion.easing." + n)
        ox = 30 + (i % 5) * cw
        oy = 64 + (i // 5) * ch
        bx, by, bw, bh = ox, oy + 20, 120, 100
        s.rect(bx, by, bw, bh, 0, "none", th("outlineVariant"), 1)
        s.line(bx, by + bh, bx + bw, by, th("outlineVariant"), 1, dash="3 3")
        d = (f"M{bx} {by + bh} C{bx + x1 * bw:.1f} {by + bh - y1 * bh:.1f} {bx + x2 * bw:.1f} {by + bh - y2 * bh:.1f} "
             f"{bx + bw} {by}")
        s.path(d, "none", th("primary"), 3)
        s.text(bx, oy + 10, n, 12, th("onSurface"), 700)
        s.text(bx, by + bh + 18, f"({x1:g}, {y1:g}, {x2:g}, {y2:g})", 11, th("onSurfaceVariant"))
    render_png(s.render(), out / "easing-curves.png", scale=1.5)
    print("wrote design/system/motion/easing-curves.png")


if __name__ == "__main__":
    components()
    studies()
    easing()
