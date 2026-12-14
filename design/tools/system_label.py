#!/usr/bin/env python3
"""Render a text label PNG (transparent, trimmed) in Plus Jakarta Sans, for the ImageMagick-based scripts.
Usage: system_label.py OUT.png "text" SIZE_PX "#RRGGBB" [WEIGHT]
ImageMagick's own font lookup cannot see the repository font, so labels are drawn by rsvg with a generated fontconfig
that points at design/system/typography/fonts."""
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from system_lib import Svg, render_png  # noqa: E402

out, text, size, color = sys.argv[1], sys.argv[2], float(sys.argv[3]), sys.argv[4]
weight = int(sys.argv[5]) if len(sys.argv) > 5 else 500
w = int(len(text) * size * 0.7 + 20)
h = int(size * 2)
s = Svg(w, h)
s.text(10, size * 1.3, text, size, color, weight)
render_png(s.render(), out, scale=3)
subprocess.run(["magick", out, "-trim", "+repage", "-resize", "33.333%", "-define", "png:color-type=6", out], check=True)
