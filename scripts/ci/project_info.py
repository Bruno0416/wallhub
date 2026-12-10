#!/usr/bin/env python3
"""Print one value from project.toml, e.g. `project_info.py android.application_id`."""
from __future__ import annotations

import sys
import tomllib
from pathlib import Path


def lookup(data: dict, dotted: str):
    cur = data
    for part in dotted.split("."):
        cur = cur[part]
    return cur


def main(argv: list | None = None) -> int:
    args = argv if argv is not None else sys.argv[1:]
    if len(args) != 1:
        print("usage: project_info.py <section.key>", file=sys.stderr)
        return 2
    root = Path(__file__).resolve().parents[2]
    try:
        data = tomllib.loads((root / "project.toml").read_text(encoding="utf-8"))
        print(lookup(data, args[0]))
    except (OSError, KeyError, tomllib.TOMLDecodeError) as exc:
        print(f"error: {exc!r}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
