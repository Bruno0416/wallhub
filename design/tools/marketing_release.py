#!/usr/bin/env python3
"""Release announcement graphic (1600x900) with editable fields.

Usage (repo venv, fontTools needed):
  .tools/venv/bin/python design/tools/marketing_release.py --version v0.2.0 --title "Second provider" \
      --subtitle "Optional line" --highlight "One short highlight" [--out-dir build/design/releases] [--name release]
  .tools/venv/bin/python design/tools/marketing_release.py --metadata release.json [--out-dir DIR] [--name NAME]

--metadata reads a JSON object {"version", "title", "subtitle"?, "highlight"?} (for example written by a
release workflow); flags given on the command line override its fields. The version must be vMAJOR.MINOR.PATCH
(optionally -rc.N), fields must be single-line, and the template placeholders are refused. The accessible
title is XML-escaped; every visible text is outlined, so no markup from the fields reaches the SVG.

Writes an outlined SVG and a PNG (via rsvg-convert) into --out-dir (default build/design/releases,
outside the repository tracking). Text is converted to paths, so no font is needed to view the result.
The committed template (design/marketing/releases/release-template.svg) is this script run with the
placeholder fields below.
"""
import argparse
import json
import re
from xml.sax.saxutils import escape
import shutil
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from marketing_lib import *  # noqa

W, H = 1600, 900
LEFT = 120
MAXW = 600
PLACEHOLDERS = dict(version="vX.Y.Z", title="Release title",
                    subtitle="Optional subtitle", highlight="One short highlight")


def fit(s, size, weight, maxw, tracking=0.0):
    _, w = text_path(s, size, weight, tracking)
    return size * min(1.0, maxw / w)


def render(version, title, subtitle="", highlight=""):
    defs = lin("bg", [(0, "#0E1A2B"), (0.6, "#10203A"), (1, "#1A3260")], 0, 0, 1, 0.4)
    cx, cy, sc = 1370, 470, 10.2
    r = 46 * sc
    body = [f'  <rect width="{W}" height="{H}" fill="url(#bg)"/>']
    body.append(f'  <circle cx="{cx}" cy="{cy}" r="{f(r * 1.2)}" fill="#FFFFFF" fill-opacity="0.045"/>')
    w = END_R * sc * 0.2
    gp = w * 2 + sc * 2.8
    rr = r + sc * 6.5
    body.append(arcs(cx, cy, [(rr, w, -210, 20), (rr + gp, w, -150, 80), (rr + 2 * gp, w, -260, -70)],
                     LAVENDER, 0.20))
    body.append(bloom(cx, cy, sc, SPARK))
    mk, _, _ = embed("lockup-horizontal-dark.svg", LEFT, 96, height=64)
    body.append(mk)
    # version: lavender, heavy
    vs = fit(version, 200, 800, MAXW - 40, -0.02)  # stays clear of the outer ring
    el, _ = text_el(version, LEFT - 6, 470, vs, LAVENDER, weight=800, tracking=-0.02)
    body.append(el)
    ts = fit(title, 68, 700, MAXW)
    el, _ = text_el(title, LEFT, 570, ts, SPARK, weight=700)
    body.append(el)
    y = 570
    if subtitle:
        ss = fit(subtitle, 34, 500, MAXW)
        y += 62
        el, _ = text_el(subtitle, LEFT, y, ss, "#B5C3D9", weight=500)
        body.append(el)
    if highlight:
        hs = fit(highlight, 30, 600, MAXW - 90)
        _, tw = text_path(highlight, hs, 600)
        py = y + 62
        ph, pw = 64, tw + 90
        body.append(f'  <rect x="{LEFT}" y="{py}" width="{f(pw)}" height="{ph}" rx="{ph // 2}" '
                    f'fill="{LAVENDER}" fill-opacity="0.16"/>')
        body.append(f'  <circle cx="{LEFT + 34}" cy="{py + ph // 2}" r="{f(HUB_R * 1.5)}" fill="{MINT}"/>')
        el, _ = text_el(highlight, LEFT + 62, py + ph // 2 + hs * 0.35, hs, SPARK, weight=600)
        body.append(el)
    label = escape(f"WallHub {version}: {title}", {'"': "&quot;"})
    return svg_doc(W, H, defs, "\n".join(body), label)


VERSION = re.compile(r"^v\d+\.\d+\.\d+(-rc\.\d+)?$")
LIMITS = dict(title=48, subtitle=60, highlight=40)


def validate(fields):
    """Raises SystemExit with a message when the release fields cannot make a correct banner."""
    if not VERSION.match(fields.get("version", "")):
        sys.exit(f"version must look like v1.2.3 or v1.2.3-rc.1, got {fields.get('version')!r}")
    if not fields.get("title"):
        sys.exit("title is required")
    for key, value in fields.items():
        if not isinstance(value, str) or "\n" in value or "\r" in value:
            sys.exit(f"{key} must be a single-line string")
        if value and value == PLACEHOLDERS.get(key):
            sys.exit(f"{key} is still the template placeholder {value!r}")
        if key in LIMITS and len(value) > LIMITS[key]:
            sys.exit(f"{key} is longer than {LIMITS[key]} characters")


def build_template():
    out = g.ROOT / "marketing" / "releases"
    out.mkdir(parents=True, exist_ok=True)
    (out / "release-template.svg").write_text(render(**PLACEHOLDERS))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--metadata", help="JSON file with version, title, subtitle, highlight")
    ap.add_argument("--version")
    ap.add_argument("--title")
    ap.add_argument("--subtitle")
    ap.add_argument("--highlight")
    ap.add_argument("--out-dir", default=str(REPO / "build" / "design" / "releases"))
    ap.add_argument("--name", default="release")
    a = ap.parse_args()
    fields = {}
    if a.metadata:
        data = json.loads(Path(a.metadata).read_text(encoding="utf-8"))
        if not isinstance(data, dict):
            sys.exit("--metadata must hold a JSON object")
        fields = {k: data[k] for k in ("version", "title", "subtitle", "highlight") if k in data}
    for key in ("version", "title", "subtitle", "highlight"):
        if getattr(a, key) is not None:
            fields[key] = getattr(a, key)
    fields.setdefault("subtitle", "")
    fields.setdefault("highlight", "")
    validate(fields)
    out = Path(a.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    svg = out / f"{a.name}.svg"
    svg.write_text(render(fields["version"], fields["title"], fields["subtitle"], fields["highlight"]))
    if not shutil.which("rsvg-convert"):
        sys.exit("rsvg-convert is needed for the PNG export")
    subprocess.run(["rsvg-convert", "-w", str(W), str(svg), "-o", str(out / f"{a.name}.png")], check=True)
    print(svg)
    print(out / f"{a.name}.png")


if __name__ == "__main__":
    main()
