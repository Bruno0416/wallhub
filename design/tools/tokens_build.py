#!/usr/bin/env python3
"""Validate wallhub.tokens.json and emit the derived artefacts.

    python3 design/tools/tokens_build.py            # validate, write CSS + contrast report
    python3 design/tools/tokens_build.py --check    # validate and fail if CSS/report/ramps are stale

Outputs (all generated, never edit by hand):
  design/system/tokens/wallhub.tokens.css
  design/system/accessibility/contrast-report.md
  design/system/tokens/colors-data.json   (resolved colours used by the overview renderer)

Exit code 1 when the JSON is invalid or a required contrast pair fails.
Dependency-free (Python 3.9+).
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import tokens_hct as hct  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
TOKENS = ROOT / "design/system/tokens/wallhub.tokens.json"
CSS_OUT = ROOT / "design/system/tokens/wallhub.tokens.css"
REPORT_OUT = ROOT / "design/system/accessibility/contrast-report.md"
DATA_OUT = ROOT / "design/system/tokens/colors-data.json"

# Every field of MorphColorScheme (morph_color_scheme.dart:21-65), colour fields only.
MORPH_COLOR_FIELDS = """primary onPrimary primaryContainer onPrimaryContainer secondary onSecondary secondaryContainer
onSecondaryContainer tertiary onTertiary tertiaryContainer onTertiaryContainer error onError errorContainer onErrorContainer
surface onSurface onSurfaceVariant surfaceContainerLowest surfaceContainerLow surfaceContainer surfaceContainerHigh
surfaceContainerHighest surfaceDim surfaceBright inverseSurface onInverseSurface inversePrimary outline outlineVariant shadow
scrim surfaceTint emphasis onEmphasis info success warning danger surfaceStrong onSurfaceStrong outlineStrong""".split()

TYPES = {"color", "dimension", "duration", "number", "cubicBezier", "fontFamily", "fontWeight", "typography", "string", "spring"}
HEX = re.compile(r"^#[0-9A-Fa-f]{6}$")
DIM = re.compile(r"^-?\d+(\.\d+)?px$")
DUR = re.compile(r"^\d+(\.\d+)?ms$")
ALIAS = re.compile(r"^\{([^{}]+)\}$")


# ---------------------------------------------------------------- loading / validation
def flatten(node, path=(), inherited=None, out=None):
    """Collect leaf tokens: path -> (type, raw value, description)."""
    out = {} if out is None else out
    if isinstance(node, dict):
        t = node.get("$type", inherited)
        if "$value" in node:
            out[".".join(path)] = (t, node["$value"])
            return out
        for k, v in node.items():
            if k.startswith("$"):
                continue
            flatten(v, path + (k,), t, out)
    return out


def resolve(raw, tokens, trail=()):
    if isinstance(raw, str):
        m = ALIAS.match(raw)
        if m:
            ref = m.group(1)
            if ref in trail:
                raise ValueError("alias cycle: " + " -> ".join(trail + (ref,)))
            if ref not in tokens:
                raise ValueError(f"unresolved alias {{{ref}}}")
            return resolve(tokens[ref][1], tokens, trail + (ref,))
        return raw
    if isinstance(raw, dict):
        return {k: resolve(v, tokens, trail) for k, v in raw.items()}
    return raw


def validate(tokens):
    errors, resolved = [], {}
    for path, (t, raw) in tokens.items():
        if t is None:
            errors.append(f"{path}: no $type (own or inherited)")
            continue
        if t not in TYPES:
            errors.append(f"{path}: unknown $type {t}")
            continue
        try:
            v = resolve(raw, tokens)
        except ValueError as e:
            errors.append(f"{path}: {e}")
            continue
        resolved[path] = (t, v)
        ok = True
        if t == "color":
            ok = isinstance(v, str) and bool(HEX.match(v))
        elif t == "dimension":
            ok = isinstance(v, str) and bool(DIM.match(v))
        elif t == "duration":
            ok = isinstance(v, str) and bool(DUR.match(v))
        elif t == "number":
            ok = isinstance(v, (int, float)) and not isinstance(v, bool)
        elif t == "fontWeight":
            ok = isinstance(v, int) and 1 <= v <= 1000
        elif t == "fontFamily":
            ok = isinstance(v, str) and v != ""
        elif t == "cubicBezier":
            ok = isinstance(v, list) and len(v) == 4 and 0 <= v[0] <= 1 and 0 <= v[2] <= 1
        elif t == "spring":
            ok = isinstance(v, dict) and set(v) == {"stiffness", "damping"} and v["stiffness"] > 0 and 0 < v["damping"] <= 1
        elif t == "typography":
            need = {"fontFamily", "fontSize", "fontWeight", "letterSpacing", "lineHeight"}
            ok = isinstance(v, dict) and set(v) == need and DIM.match(v["fontSize"]) and DIM.match(v["letterSpacing"]) \
                and isinstance(v["fontWeight"], int) and isinstance(v["lineHeight"], (int, float))
            # lineHeight ratio must match the dp value stored in the extension
        elif t == "string":
            ok = isinstance(v, str)
        if not ok:
            errors.append(f"{path}: invalid {t} value {v!r}")
    return errors, resolved


def check_structure(data, resolved):
    errors = []
    for scheme in ("light", "dark"):
        for f in MORPH_COLOR_FIELDS:
            if f"color.{scheme}.{f}" not in resolved:
                errors.append(f"color.{scheme}.{f}: missing MorphColorScheme field")
    for f in resolved:
        if f.startswith("color.amoled.") and f.split(".")[-1] not in MORPH_COLOR_FIELDS:
            errors.append(f"{f}: not a MorphColorScheme field")
    for role, node in data["typography"]["scale"].items():
        if role.startswith("$"):
            continue
        dp = node["$extensions"]["wallhub"]["lineHeightDp"]
        size = float(node["$value"]["fontSize"][:-2])
        if abs(node["$value"]["lineHeight"] - dp / size) > 0.001:
            errors.append(f"typography.scale.{role}: lineHeight ratio does not match lineHeightDp")
    return errors


def scheme_colors(resolved, name):
    """Resolved colour map of a scheme; amoled overlays dark."""
    base = "dark" if name == "amoled" else name
    out = {f: resolved[f"color.{base}.{f}"][1] for f in MORPH_COLOR_FIELDS}
    for k, (t, v) in resolved.items():
        if k.startswith(f"color.{base}.extension."):
            out["ext." + k.split(".")[-1]] = v
    if name == "amoled":
        for k, (t, v) in resolved.items():
            if k.startswith("color.amoled."):
                out[k.split(".")[-1]] = v
    return out


# ---------------------------------------------------------------- colour maths
def blend(fg, bg, a):
    f, b = hct.hex_to_rgb(fg), hct.hex_to_rgb(bg)
    return hct.rgb_to_hex(*[round(f[i] * a + b[i] * (1 - a)) for i in range(3)])


def ratio(a, b):
    return hct.contrast(a, b)


def min_scrim_alpha(text, image, target, scrim="#000000"):
    """Smallest scrim alpha (step 0.01) so that text on (scrim over image) reaches target."""
    for i in range(0, 101):
        a = i / 100
        if ratio(text, blend(scrim, image, a)) >= target:
            return a
    return None


# ---------------------------------------------------------------- contrast pairs
TEXT, LARGE, GRAPHIC, EXEMPT = 4.5, 3.0, 3.0, None

SURFACES = ["surface", "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh",
            "surfaceContainerHighest", "surfaceDim", "surfaceBright"]


def pairs_for(c):
    """(group, label, fg, bg, target, note) for a scheme colour map. fg/bg are hex."""
    P = []

    def add(group, label, fg, bg, target, note=""):
        P.append((group, label, fg, bg, target, note))

    for s in SURFACES:
        add("Normal text", f"onSurface on {s}", c["onSurface"], c[s], TEXT)
    for s in ["surface", "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest"]:
        add("Normal text", f"onSurfaceVariant on {s}", c["onSurfaceVariant"], c[s], TEXT)
    for r in ["primary", "secondary", "tertiary", "error"]:
        cap = r[0].upper() + r[1:]
        add("Normal text", f"on{cap} on {r}", c["on" + cap], c[r], TEXT)
        add("Normal text", f"on{cap}Container on {r}Container", c["on" + cap + "Container"], c[r + "Container"], TEXT)
    add("Normal text", "onInverseSurface on inverseSurface", c["onInverseSurface"], c["inverseSurface"], TEXT)
    add("Normal text", "onEmphasis on emphasis", c["onEmphasis"], c["emphasis"], TEXT)
    add("Normal text", "onSurfaceStrong on surfaceStrong", c["onSurfaceStrong"], c["surfaceStrong"], TEXT)
    add("Normal text", "inversePrimary on inverseSurface (snackbar action)", c["inversePrimary"], c["inverseSurface"], TEXT)
    for s in ["surface", "surfaceContainer", "surfaceContainerHigh"]:
        add("Normal text", f"primary on {s} (text buttons, links)", c["primary"], c[s], TEXT)
        add("Normal text", f"error on {s} (field error text)", c["error"], c[s], TEXT)
    for r in ["success", "warning", "info"]:
        add("Status colours", f"{r} on surface (text/icon)", c[r], c["surface"], TEXT)
        add("Status colours", f"{r} on surfaceContainerHigh (dialog)", c[r], c["surfaceContainerHigh"], TEXT)
        cap = r[0].upper() + r[1:]
        add("Status containers", f"on{cap}Container on {r}Container", c[f"ext.on{cap}Container"], c[f"ext.{r}Container"], TEXT)
    add("Status containers", "onErrorContainer on errorContainer", c["onErrorContainer"], c["errorContainer"], TEXT)
    add("Status containers", "danger on surface", c["danger"], c["surface"], TEXT)

    # selected / unselected chips and navigation
    add("Chips and selection", "selected chip label: onSecondaryContainer on secondaryContainer", c["onSecondaryContainer"], c["secondaryContainer"], TEXT)
    add("Chips and selection", "unselected chip label: onSurfaceVariant on surface", c["onSurfaceVariant"], c["surface"], TEXT)
    add("Chips and selection", "unselected chip icon: primary on surface", c["primary"], c["surface"], GRAPHIC)
    add("Chips and selection", "nav selected icon: onSecondaryContainer on secondaryContainer", c["onSecondaryContainer"], c["secondaryContainer"], GRAPHIC)
    add("Chips and selection", "nav unselected label: onSurfaceVariant on surfaceContainer", c["onSurfaceVariant"], c["surfaceContainer"], TEXT)
    add("Chips and selection", "secondaryContainer vs surface (selected chip fill)", c["secondaryContainer"], c["surface"], EXEMPT,
        "Not required: the label (4.5:1) and a check icon carry selection; fill is reinforcement (WCAG 1.4.1, 1.4.11).")
    add("Chips and selection", "outlineVariant vs surface (unselected chip outline)", c["outlineVariant"], c["surface"], EXEMPT,
        "Decorative outline: the chip is identified by its label, not its border (WCAG 1.4.11 does not apply).")
    add("Chips and selection", "outlineVariant vs surface (dividers)", c["outlineVariant"], c["surface"], EXEMPT, "Decorative divider.")

    # controls and graphics
    for s in ["surface", "surfaceContainer", "surfaceContainerHigh"]:
        add("Controls and graphics", f"outline vs {s} (text field border, switch track off, checkbox)", c["outline"], c[s], GRAPHIC)
    add("Controls and graphics", "outlineStrong vs surface", c["outlineStrong"], c["surface"], GRAPHIC)
    for s in ["surface", "surfaceContainerHigh"]:
        add("Controls and graphics", f"primary vs {s} (focus ring, slider, progress, switch on)", c["primary"], c[s], GRAPHIC)
        add("Controls and graphics", f"secondary vs {s} (icons)", c["secondary"], c[s], GRAPHIC)
        add("Controls and graphics", f"tertiary vs {s} (icons)", c["tertiary"], c[s], GRAPHIC)
    add("Controls and graphics", "onPrimaryContainer vs primaryContainer (icons)", c["onPrimaryContainer"], c["primaryContainer"], GRAPHIC)

    # dialogs, menus, sheets
    add("Dialogs, menus, sheets", "dialog title: onSurface on surfaceContainerHigh", c["onSurface"], c["surfaceContainerHigh"], TEXT)
    add("Dialogs, menus, sheets", "dialog body: onSurfaceVariant on surfaceContainerHigh", c["onSurfaceVariant"], c["surfaceContainerHigh"], TEXT)
    add("Dialogs, menus, sheets", "dialog action: primary on surfaceContainerHigh", c["primary"], c["surfaceContainerHigh"], TEXT)
    add("Dialogs, menus, sheets", "menu item: onSurface on surfaceContainer", c["onSurface"], c["surfaceContainer"], TEXT)
    add("Dialogs, menus, sheets", "bottom sheet: onSurface on surfaceContainerLow", c["onSurface"], c["surfaceContainerLow"], TEXT)
    scrim_over = blend(c["scrim"], c["surface"], 0.32)
    add("Dialogs, menus, sheets", "dialog surface vs modal scrim (0.32) over surface", c["surfaceContainerHigh"], scrim_over, EXEMPT,
        "Informational: dialog edge is not a required boundary (title and actions are text).")

    # state layers
    for name, a in (("hover", 0.08), ("focus", 0.10), ("pressed", 0.10), ("dragged", 0.16)):
        bg = blend(c["onSurface"], c["surface"], a)
        add("State layers", f"onSurface text under {name} layer ({a})", c["onSurface"], bg, TEXT)
        bgp = blend(c["primary"], c["surface"], a)
        add("State layers", f"primary text under {name} layer ({a})", c["primary"], bgp, TEXT)

    # disabled
    dc = blend(c["onSurface"], c["surface"], 0.38)
    add("Disabled (exempt)", "disabled content onSurface@0.38 on surface", dc, c["surface"], EXEMPT,
        "Exempt: WCAG 1.4.3/1.4.11 exclude inactive components. Disabled state must also be conveyed by the control not responding and by semantics.")
    dcont = blend(c["onSurface"], c["surface"], 0.12)
    add("Disabled (exempt)", "disabled container onSurface@0.12 on surface", dcont, c["surface"], EXEMPT, "Exempt, as above.")
    return P


def wallpaper_section(tokens_resolved, c):
    on_img = c["ext.onImage"]
    rows = []
    cases = [("mid-grey #808080", "#808080"), ("light grey #C0C0C0", "#C0C0C0"), ("bright #FFFFFF", "#FFFFFF"),
             ("saturated yellow #FFE066", "#FFE066")]
    for label, img in cases:
        rows.append((label, ratio(on_img, img),
                     min_scrim_alpha(on_img, img, 4.5), min_scrim_alpha(on_img, img, 3.0)))
    tokens = {k.split(".")[-1]: v for k, (t, v) in tokens_resolved.items() if k.startswith("opacity.")}
    checks = []

    def chk(label, token, img, target, text=True):
        a = tokens[token]
        r = ratio(on_img, blend(c["ext.imageScrim"], img, a))
        checks.append((label, token, a, img, r, target, r >= target))

    chk("body text (4.5) on mid-grey", "imageScrimMedium", "#808080", 4.5)
    chk("body text (4.5) on light grey #C0C0C0", "imageScrimMedium", "#C0C0C0", 4.5)
    chk("body text (4.5) on bright #FFFFFF", "imageScrimStrong", "#FFFFFF", 4.5)
    chk("body text (4.5) on yellow #FFE066", "imageScrimStrong", "#FFE066", 4.5)
    chk("icons/large text (3) at top bar on bright #FFFFFF", "imageScrimTop", "#FFFFFF", 3.0)
    chk("badge text (4.5) on bright #FFFFFF", "badgeBackdrop", "#FFFFFF", 4.5)
    # coverage: brightest grey each token covers for 4.5
    cover = {}
    for tok in ("imageScrimMedium", "imageScrimStrong", "imageScrimTop", "badgeBackdrop"):
        best = None
        for v in range(255, -1, -1):
            g = hct.rgb_to_hex(v, v, v)
            if ratio(on_img, blend(c["ext.imageScrim"], g, tokens[tok])) >= 4.5:
                best = g
                break
        cover[tok] = best
    return rows, checks, cover


# ---------------------------------------------------------------- brand combos
def brand_combos(resolved):
    names = ["night", "mint", "azure", "violet", "lavender", "spark"]
    col = {n: resolved[f"brand.{n}"][1] for n in names}
    rows = []
    for i, a in enumerate(names):
        for b in names[i + 1:]:
            r = ratio(col[a], col[b])
            verdict = "text OK (>=4.5)" if r >= 4.5 else "large text / graphics only (>=3)" if r >= 3 else "decoration only, never text or required graphics"
            rows.append((a, col[a], b, col[b], r, verdict))
    return rows


# ---------------------------------------------------------------- CSS
def kebab(s):
    return re.sub(r"(?<=[a-z0-9])([A-Z])", lambda m: "-" + m.group(1).lower(), s).lower()


def css_value(t, v):
    if t == "color" or t == "dimension" or t == "duration":
        return v
    if t == "number":
        return str(v)
    if t == "cubicBezier":
        return "cubic-bezier(" + ", ".join(str(x) for x in v) + ")"
    if t == "fontFamily":
        return f'"{v}"'
    if t == "fontWeight":
        return str(v)
    if t == "spring":
        return f'"{v["stiffness"]}/{v["damping"]}"'
    return None


def build_css(resolved):
    lines = ["/* GENERATED by design/tools/tokens_build.py from wallhub.tokens.json. Do not edit. */", ""]
    root, dark, amoled = [], [], []
    for path, (t, v) in resolved.items():
        parts = path.split(".")
        if parts[0] == "color":
            continue
        if t in ("typography", "string"):
            if t == "typography":
                base = "--wh-" + "-".join(kebab(p) for p in parts)
                root += [f"  {base}-font-size: {v['fontSize']};", f"  {base}-font-weight: {v['fontWeight']};",
                         f"  {base}-line-height: {v['lineHeight']};", f"  {base}-letter-spacing: {v['letterSpacing']};"]
            continue
        cv = css_value(t, v)
        if cv is not None:
            root.append(f"  --wh-{'-'.join(kebab(p) for p in parts)}: {cv};")
    sch = {}
    for name in ("light", "dark"):
        sch[name] = []
        for path, (t, v) in resolved.items():
            if path.startswith(f"color.{name}."):
                p = path.split(".")[2:]
                sch[name].append(f"  --wh-color-{'-'.join(kebab(x) for x in p)}: {v};")
    am = [f"  --wh-color-{kebab(p.split('.')[-1])}: {v};" for p, (t, v) in resolved.items() if p.startswith("color.amoled.")]
    lines += [":root {"] + root + ["}", "", ":root,", "[data-theme=\"light\"] {", "  color-scheme: light;"] + sch["light"] + ["}", "",
              "[data-theme=\"dark\"] {", "  color-scheme: dark;"] + sch["dark"] + ["}", "",
              "@media (prefers-color-scheme: dark) {", "  :root:not([data-theme=\"light\"]) {", "    color-scheme: dark;"] + \
             ["  " + l for l in sch["dark"]] + ["  }", "}", "",
              "/* FUTURE (not MVP): AMOLED variant, only the surface roles differ from dark. */",
              "[data-theme=\"amoled\"] {", "  color-scheme: dark;"] + sch["dark"] + am + ["}", ""]
    return "\n".join(lines)


# ---------------------------------------------------------------- report
def fmt(r):
    return f"{r:.2f}"


def build_report(resolved):
    out = ["# Contrast report", "",
           "GENERATED by `design/tools/tokens_build.py` from `design/system/tokens/wallhub.tokens.json`. Do not edit. "
           "Method: WCAG 2.x relative luminance contrast `(L1+0.05)/(L2+0.05)` on opaque sRGB colours; translucent layers "
           "(state layers, disabled, scrims) are pre-blended in sRGB. Targets: 4.5 normal text, 3.0 large text and "
           "graphics/controls (WCAG 2.2 AA 1.4.3, 1.4.11). `EXEMPT` rows are listed with their reason; they are not counted as failures.", ""]
    totals = {}
    failures = []
    sections = []
    for name in ("light", "dark", "amoled"):
        c = scheme_colors(resolved, name)
        P = pairs_for(c)
        npass = nfail = nex = 0
        lines = []
        group = None
        for g, label, fg, bg, target, note in P:
            r = ratio(fg, bg)
            if target is None:
                status, tgt = "EXEMPT", "n/a"
                nex += 1
            elif r >= target:
                status, tgt = "PASS", f"{target:g}"
                npass += 1
            else:
                status, tgt = "FAIL", f"{target:g}"
                nfail += 1
                failures.append((name, label, r, target))
            if g != group:
                lines += ["", f"#### {g}", "", "| Pair | fg | bg | Ratio | Target | Status | Note |", "|---|---|---|---|---|---|---|"]
                group = g
            lines.append(f"| {label} | `{fg}` | `{bg}` | {fmt(r)} | {tgt} | **{status}** | {note} |")
        totals[name] = (npass, nfail, nex)
        title = {"light": "Light theme", "dark": "Dark theme", "amoled": "AMOLED variant (future, not MVP; dark roles + near-black surfaces)"}[name]
        sections += ["", f"### {title}", "", f"PASS {npass} / FAIL {nfail} / EXEMPT {nex}"] + lines
    out += ["## Summary", "", "| Scheme | PASS | FAIL | EXEMPT |", "|---|---|---|---|"]
    for n, (p, f, e) in totals.items():
        out.append(f"| {n} | {p} | {f} | {e} |")
    out += ["", "## Pairs by theme"] + sections

    c = scheme_colors(resolved, "light")
    rows, checks, cover = wallpaper_section(resolved, c)
    out += ["", "## Text and icons on wallpapers (scrim strategy)", "",
            f"Content on a wallpaper uses `color.*.extension.onImage` (`{c['ext.onImage']}`) over a gradient of "
            f"`imageScrim` (`{c['ext.imageScrim']}`, black). The wallpaper under the text is unknown, so the scrim is sized "
            "for the brightest plausible pixel, not for the average. Contrast of the text over the *unscrimmed* image, and "
            "the minimum scrim alpha (blend of black over the image in sRGB, step 0.01) needed to reach each target:", "",
            "| Worst-case image | Contrast without scrim | Min alpha for 4.5 | Min alpha for 3.0 |", "|---|---|---|---|"]
    for label, r0, a45, a3 in rows:
        out.append(f"| {label} | {fmt(r0)} | {a45:.2f} | {a3:.2f} |")
    out += ["", "A mid-grey is not the worst case for light text: it needs only about 0.1. The binding case is a bright image, "
            "so the strong stop is sized for white. Opacity tokens and verification:", "",
            "| Check | Token | Alpha | Image | Ratio | Target | Status |", "|---|---|---|---|---|---|---|"]
    for label, tok, a, img, r, target, ok in checks:
        out.append(f"| {label} | `opacity.{tok}` | {a} | `{img}` | {fmt(r)} | {target:g} | **{'PASS' if ok else 'FAIL'}** |")
        if not ok:
            failures.append(("wallpaper", label, r, target))
    out += ["", "Brightest neutral grey image under which each token still gives 4.5:1 for `onImage`:", "",
            "| Token | Alpha | Covers images up to |", "|---|---|---|"]
    for tok, g in cover.items():
        out.append(f"| `opacity.{tok}` | {resolved['opacity.' + tok][1]} | `{g}` |")
    out += ["", "Rules that follow: gradient scrims are anchored to the text edge (bottom for captions, top for the viewer top bar); "
            "the stop under the text uses `imageScrimStrong` when the image may be bright (viewer, detail hero) and "
            "`imageScrimMedium` for tile captions where the tile also carries a badge backdrop; never place body text "
            "on an image without a scrim; text over an image is limited to short labels (title, provider, resolution)."]

    out += ["", "## Brand colour combinations (informational)", "",
            "Brand colours are immutable and are not UI roles; this table sets what pairings of them are allowed in promotional "
            "graphics and the mark. Text needs 4.5, large text and required graphics 3.", "",
            "| A | B | Ratio | Verdict |", "|---|---|---|---|"]
    for a, ca, b, cb, r, verdict in brand_combos(resolved):
        out.append(f"| {a} `{ca}` | {b} `{cb}` | {fmt(r)} | {verdict} |")

    out += ["", "## Exemptions and what remains open", "",
            "- Disabled controls (content at 0.38, container at 0.12): exempt by WCAG definition; Morph fixes these opacities "
            "(`morph_state_layer.dart:25-29`) and WallHub does not override them.",
            "- Decorative outlines and dividers (`outlineVariant`) and the selected-chip fill: not required boundaries; text and a "
            "check icon carry the information.",
            "- Brand colour text pairings below 4.5 never appear in UI: UI uses tonal roles, not raw brand colours.",
            "- Real wallpapers vary; the scrim tokens are verified on grey, white and saturated-yellow worst cases, the final "
            "check is a screenshot review per `.agents/checklists/visual-review.md`.", ""]
    return "\n".join(out), failures, totals


# ---------------------------------------------------------------- main
def main():
    data = json.loads(TOKENS.read_text())
    tokens = flatten(data)
    errors, resolved = validate(tokens)
    errors += check_structure(data, resolved)
    if errors:
        print("TOKENS INVALID:")
        for e in errors:
            print(" -", e)
        return 1
    n = len(resolved)
    css = build_css(resolved)
    report, failures, totals = build_report(resolved)
    colors = {name: scheme_colors(resolved, name) for name in ("light", "dark", "amoled")}
    colors["brand"] = {n_: resolved[f"brand.{n_}"][1] for n_ in ("night", "mint", "azure", "violet", "lavender", "spark")}
    colors["palette"] = {k.split(".", 1)[1]: v for k, (t, v) in resolved.items() if k.startswith("palette.")}
    data_json = json.dumps(colors, indent=1, sort_keys=True) + "\n"
    if "--check" in sys.argv:
        stale = [p.name for p, new in ((CSS_OUT, css), (REPORT_OUT, report), (DATA_OUT, data_json))
                 if not p.exists() or p.read_text() != new]
        if stale:
            print("STALE generated files:", ", ".join(stale))
            return 1
    else:
        CSS_OUT.write_text(css)
        REPORT_OUT.parent.mkdir(parents=True, exist_ok=True)
        REPORT_OUT.write_text(report)
        DATA_OUT.write_text(data_json)
    print(f"tokens valid: {n} resolved tokens")
    for k, (p, f, e) in totals.items():
        print(f"  {k}: PASS {p} FAIL {f} EXEMPT {e}")
    if failures:
        print("REQUIRED PAIRS FAILING:")
        for f in failures:
            print(f"  [{f[0]}] {f[1]}: {f[2]:.2f} < {f[3]}")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
