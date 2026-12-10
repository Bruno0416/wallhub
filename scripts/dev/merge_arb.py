#!/usr/bin/env python3
"""Merge per-feature ARB parts into the gen-l10n templates and check en/es parity.

Sources: app/lib/l10n/parts/<area>_<locale>.arb (each feature owns its parts, so parallel work never
edits the same file). Output: app/lib/l10n/app_<locale>.arb (committed; input of `flutter gen-l10n`).

Checks (exit 1 on failure): duplicate keys across parts, keys missing in a locale, placeholders that
differ between locales, empty values, invalid JSON. `--check` also fails when the merged files are
out of date.
    python3 scripts/dev/merge_arb.py [--check]
"""
from __future__ import annotations

import json
import sys
from collections import OrderedDict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
L10N = ROOT / "app/lib/l10n"
PARTS = L10N / "parts"
LOCALES = ("en", "es")


def load_parts(locale: str, errors: list[str]) -> OrderedDict:
    merged: OrderedDict = OrderedDict()
    owner: dict[str, str] = {}
    for path in sorted(PARTS.glob(f"*_{locale}.arb")):
        try:
            data = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=OrderedDict)
        except json.JSONDecodeError as exc:
            errors.append(f"{path.name}: invalid JSON ({exc})")
            continue
        for key, value in data.items():
            if key.startswith("@@"):
                continue
            if key in merged and not key.startswith("@"):
                errors.append(f"duplicate key {key!r} in {path.name} and {owner[key]}")
            merged[key] = value
            owner[key] = path.name
    return merged


def build() -> tuple[dict[str, str], list[str]]:
    errors: list[str] = []
    data = {loc: load_parts(loc, errors) for loc in LOCALES}
    keys = {loc: {k for k in d if not k.startswith("@")} for loc, d in data.items()}
    for loc in LOCALES:
        for other in LOCALES:
            for missing in sorted(keys[other] - keys[loc]):
                errors.append(f"{loc}: missing key {missing!r} (present in {other})")
    for key in sorted(keys["en"] & keys["es"]):
        en, es = data["en"][key], data["es"][key]
        if not isinstance(en, str) or not en.strip() or not isinstance(es, str) or not es.strip():
            errors.append(f"{key}: empty or non-string value")
            continue
        declared = (data["en"].get(f"@{key}") or {}).get("placeholders") or {}
        for name in declared:
            for loc, text in (("en", en), ("es", es)):
                if "{" + name not in text:
                    errors.append(f"{key}: placeholder {{{name}}} not used in {loc}")
    out = {}
    for loc in LOCALES:
        doc: OrderedDict = OrderedDict([("@@locale", loc)])
        doc.update(data[loc])
        out[loc] = json.dumps(doc, ensure_ascii=False, indent=2) + "\n"
    return out, errors


def main() -> int:
    out, errors = build()
    for e in errors:
        print(f"error: {e}", file=sys.stderr)
    if errors:
        return 1
    check = "--check" in sys.argv
    stale = []
    for loc, text in out.items():
        target = L10N / f"app_{loc}.arb"
        if check:
            if not target.is_file() or target.read_text(encoding="utf-8") != text:
                stale.append(target.name)
        else:
            target.write_text(text, encoding="utf-8")
    if stale:
        print(f"error: out of date: {', '.join(stale)}; run scripts/dev/merge_arb.py", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
