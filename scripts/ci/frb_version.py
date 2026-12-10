#!/usr/bin/env python3
"""Print the flutter_rust_bridge version locked in rust/Cargo.lock.

The FRB code generator must match the crate version exactly, so CI installs
`flutter_rust_bridge_codegen --version <this>` (cargo install --locked)."""
from __future__ import annotations

import re
import sys
from pathlib import Path


def locked_version(lock_text: str, name: str = "flutter_rust_bridge") -> str:
    for m in re.finditer(r'\[\[package\]\]\nname = "([^"]+)"\nversion = "([^"]+)"', lock_text):
        if m.group(1) == name:
            return m.group(2)
    raise ValueError(f"{name} not found in Cargo.lock")


def main(argv: list | None = None) -> int:
    path = Path((argv or sys.argv[1:] or ["rust/Cargo.lock"])[0])
    try:
        print(locked_version(path.read_text(encoding="utf-8")))
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
