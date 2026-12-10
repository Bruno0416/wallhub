#!/usr/bin/env python3
"""Fill the palette ramps (and the derived surfaceStrong values) of wallhub.tokens.json.

Reads the HCT seeds stored in each palette group ($extensions.wallhub.hct), computes the
tonal ramp with tokens_hct.py and writes the tones back into the same JSON. Run it only when a
seed changes; the JSON stays the single source of truth.

    python3 design/tools/tokens_palette.py          # rewrite the JSON in place
    python3 design/tools/tokens_palette.py --check  # exit 1 if the JSON is not up to date
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import tokens_hct as hct  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
TOKENS = ROOT / "design/system/tokens/wallhub.tokens.json"
TONES = [0, 2, 4, 5, 6, 10, 12, 15, 17, 20, 22, 24, 25, 30, 35, 40, 50, 60, 70, 80, 87, 90, 92, 94, 95, 96, 98, 99, 100]


def resolve_alias(data, ref: str) -> str:
    node = data
    for part in ref.strip("{}").split("."):
        node = node[part]
    if isinstance(node["$value"], str) and node["$value"].startswith("{"):
        return resolve_alias(data, node["$value"])
    return node["$value"]


def alpha_blend(fg: str, bg: str, a: float) -> str:
    f, b = hct.hex_to_rgb(fg), hct.hex_to_rgb(bg)
    return hct.rgb_to_hex(*[round(f[i] * a + b[i] * (1 - a)) for i in range(3)])


def build(data: dict) -> dict:
    for name, group in data["palette"].items():
        if name.startswith("$"):
            continue
        seed = group["$extensions"]["wallhub"]["hct"]
        for tone in TONES:
            group[str(tone)] = {"$type": "color", "$value": hct.hct_to_hex(seed["hue"], seed["chroma"], tone)}
    for scheme in ("light", "dark"):
        s = data["color"][scheme]
        primary = resolve_alias(data, s["primary"]["$value"])
        surface = resolve_alias(data, s["surface"]["$value"])
        s["surfaceStrong"]["$value"] = alpha_blend(primary, surface, 0.06)
    return data


def main() -> int:
    data = json.loads(TOKENS.read_text())
    new = build(json.loads(json.dumps(data)))
    if "--check" in sys.argv:
        if new != data:
            print("palette ramps are out of date: run tokens_palette.py", file=sys.stderr)
            return 1
        print("palette ramps up to date")
        return 0
    TOKENS.write_text(json.dumps(new, indent=2, ensure_ascii=False) + "\n")
    print("wrote", TOKENS.relative_to(ROOT))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
