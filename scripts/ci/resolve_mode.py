#!/usr/bin/env python3
"""Resolve the WallHub project mode from project.toml and validate its invariants.

Mode comes ONLY from project.toml; it is never inferred from missing files.
Outputs (GitHub outputs): mode, valid, flutter, rust, android, release_capable.
Exit code 1 when an invariant is violated (the outputs are still written so downstream
jobs can render a report, but the gate fails).
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
import tomllib
from dataclasses import dataclass, field
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import NA, PASS, FAIL, set_output, write_summary, annotate  # noqa: E402

MODES = ("bootstrap", "app")
PUBSPEC_VERSION_RE = re.compile(r"^version:\s*\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?\+\d+\s*$", re.M)


@dataclass
class Resolution:
    mode: str = "invalid"
    problems: list = field(default_factory=list)
    rows: list = field(default_factory=list)  # (check, status, detail)

    @property
    def valid(self) -> bool:
        return not self.problems

    @property
    def applicable(self) -> str:
        return "applicable" if self.mode == "app" and self.valid else "not_applicable"

    def outputs(self) -> dict:
        a = self.applicable
        return {
            "mode": self.mode,
            "valid": "true" if self.valid else "false",
            "flutter": a, "rust": a, "android": a,
            "release_capable": "true" if self.mode == "app" and self.valid else "false",
        }


def load_project(root: Path) -> dict:
    with open(root / "project.toml", "rb") as fh:
        return tomllib.load(fh)


def has_rust_tests(rust: Path) -> bool:
    for p in rust.rglob("*.rs"):
        if "target" in p.parts:
            continue
        if "tests" in p.parts:
            return True
        try:
            text = p.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        if "#[test]" in text or "#[tokio::test]" in text or "#[cfg(test)]" in text:
            return True
    return False


def base_mode_from_ref(root: Path, ref: str) -> str | None:
    """Mode declared by project.toml at git ref; None when the file/ref does not exist."""
    res = subprocess.run(["git", "-C", str(root), "show", f"{ref}:project.toml"],
                         capture_output=True, text=True)
    if res.returncode != 0:
        return None
    try:
        return tomllib.loads(res.stdout).get("project", {}).get("mode")
    except tomllib.TOMLDecodeError:
        return None


def resolve(root: Path, base_mode: str | None = None) -> Resolution:
    r = Resolution()
    try:
        cfg = load_project(root)
    except FileNotFoundError:
        r.problems.append("project.toml is missing")
        r.rows.append(("project.toml", FAIL, "missing"))
        return r
    except tomllib.TOMLDecodeError as exc:
        r.problems.append(f"project.toml is not valid TOML: {exc}")
        r.rows.append(("project.toml", FAIL, "invalid TOML"))
        return r

    mode = cfg.get("project", {}).get("mode")
    if mode not in MODES:
        r.problems.append(f"project.toml [project].mode must be one of {MODES}, got {mode!r}")
        r.rows.append(("mode", FAIL, f"invalid {mode!r}"))
        return r
    r.mode = mode
    r.rows.append(("mode", PASS, mode))

    paths = cfg.get("paths", {})
    app = root / paths.get("app", "app")
    rust = root / paths.get("rust", "rust")
    pubspec = root / paths.get("pubspec", "app/pubspec.yaml")

    if mode == "bootstrap":
        for d in (app, rust):
            if d.exists():
                r.problems.append(
                    f"mode is 'bootstrap' but {d.relative_to(root)}/ exists: "
                    "switch mode explicitly in project.toml (bootstrap -> app) instead of "
                    "leaving the stage inconsistent")
                r.rows.append((f"{d.name}/ absent", FAIL, "present in bootstrap mode"))
            else:
                r.rows.append((f"{d.name}/ absent", PASS, "bootstrap invariant"))
        r.rows += [("flutter checks", NA, "bootstrap"), ("rust checks", NA, "bootstrap"),
                   ("android package/smoke/release", NA, "bootstrap")]
    else:
        def need(label: str, ok: bool, detail: str) -> None:
            r.rows.append((label, PASS if ok else FAIL, "ok" if ok else detail))
            if not ok:
                r.problems.append(f"mode is 'app' but required component missing: {detail}")

        need("app/pubspec.yaml", pubspec.is_file(), f"{pubspec.relative_to(root)} not found")
        if pubspec.is_file():
            ok = bool(PUBSPEC_VERSION_RE.search(pubspec.read_text(encoding="utf-8")))
            need("pubspec version X.Y.Z+N", ok, "pubspec.yaml has no valid 'version: X.Y.Z+BUILD'")
        need("rust/Cargo.toml", (rust / "Cargo.toml").is_file(), "rust/Cargo.toml not found")
        need("rust/Cargo.lock", (rust / "Cargo.lock").is_file(), "rust/Cargo.lock not found (commit it)")
        tests = app / "test"
        need("app/test/", tests.is_dir() and any(tests.rglob("*_test.dart")),
             "app/test/ has no *_test.dart files")
        need("rust tests", rust.is_dir() and has_rust_tests(rust), "no Rust tests found under rust/")
        r.rows += [("flutter checks", "REQUIRED", "app mode"), ("rust checks", "REQUIRED", "app mode"),
                   ("android package/smoke", "REQUIRED", "app mode")]

    if base_mode == "app" and mode == "bootstrap":
        r.problems.append("mode regression app -> bootstrap relative to base ref is forbidden")
        r.rows.append(("mode regression", FAIL, "app -> bootstrap"))
    elif base_mode is not None:
        r.rows.append(("mode regression", PASS, f"base={base_mode} head={mode}"))
    else:
        r.rows.append(("mode regression", NA, "no base project.toml to compare"))
    return r


def render_table(r: Resolution) -> str:
    lines = ["### Project mode", "", f"Mode: `{r.mode}`  |  valid: `{r.valid}`", "",
             "| Check | Status | Detail |", "|---|---|---|"]
    lines += [f"| {c} | {s} | {d} |" for c, s, d in r.rows]
    if r.problems:
        lines += ["", "**Problems**", ""] + [f"- {p}" for p in r.problems]
    return "\n".join(lines)


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root", default=str(Path(__file__).resolve().parents[2]))
    ap.add_argument("--base-ref", help="git ref whose project.toml is compared for mode regression")
    ap.add_argument("--base-mode", help="explicit base mode (tests)")
    ns = ap.parse_args(argv)
    root = Path(ns.root)
    base = ns.base_mode or (base_mode_from_ref(root, ns.base_ref) if ns.base_ref else None)
    r = resolve(root, base)
    table = render_table(r)
    print(table)
    for k, v in r.outputs().items():
        set_output(k, v)
    write_summary(table)
    for p in r.problems:
        annotate("error", p)
    return 0 if r.valid else 1


if __name__ == "__main__":
    raise SystemExit(main())
