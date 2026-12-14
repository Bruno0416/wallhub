#!/usr/bin/env python3
"""Resolve the project mode from project.toml and validate its invariants.

Mode comes ONLY from project.toml; it is never inferred from missing files.
Outputs (GitHub outputs): mode, valid, kotlin, rust, android, release_capable.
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
DEFAULT_PATHS = {"app": "android", "rust": "rust", "changelog": "CHANGELOG.md"}
# The release version lives in project.toml [android] version_name / version_code.
VERSION_NAME_RE = re.compile(r'^version_name\s*=\s*"\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?"\s*$', re.M)
VERSION_CODE_RE = re.compile(r'^version_code\s*=\s*"?[1-9]\d*"?\s*$', re.M)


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
            "kotlin": a, "rust": a, "android": a,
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


class BaseUnreadable(Exception):
    """The base ref (or its project.toml) cannot be read. CI treats this as a failure (fail closed)."""


def effective_paths(cfg: dict) -> dict:
    return {**DEFAULT_PATHS, **{k: str(v) for k, v in cfg.get("paths", {}).items()}}


def migrate_flutter_paths(base_paths: dict, head_paths: dict) -> dict:
    """One-time allowance for the Flutter -> native Android migration (docs/project/session-04-native-migration.md).

    A base that still declares the Flutter layout (`app = "app"` plus `pubspec`) is compared as if it already
    declared the native one when the head moved to `app = "android"` and dropped `pubspec`. Remove this function
    once the migration is on `main` (it can never mask any other [paths] change).
    """
    if base_paths.get("app") == "app" and "pubspec" in base_paths and head_paths.get("app") == "android" \
            and "pubspec" not in head_paths:
        moved = {k: v for k, v in base_paths.items() if k != "pubspec"}
        moved["app"] = "android"
        return moved
    return base_paths


def read_base(root: Path, ref: str) -> tuple[str, dict]:
    """(mode, effective [paths]) declared by project.toml at git ref. Raises BaseUnreadable."""
    res = subprocess.run(["git", "-C", str(root), "show", f"{ref}:project.toml"], capture_output=True, text=True)
    if res.returncode != 0:
        raise BaseUnreadable(f"cannot read project.toml at base ref {ref!r}: {res.stderr.strip()[:160]}")
    try:
        cfg = tomllib.loads(res.stdout)
    except tomllib.TOMLDecodeError as exc:
        raise BaseUnreadable(f"project.toml at base ref {ref!r} is not valid TOML: {exc}") from None
    mode = cfg.get("project", {}).get("mode")
    if mode not in MODES:
        raise BaseUnreadable(f"project.toml at base ref {ref!r} has invalid mode {mode!r}")
    return mode, effective_paths(cfg)


def base_mode_from_ref(root: Path, ref: str) -> str | None:
    """Mode at git ref; None when it cannot be read (tests/diagnostics only; CI uses read_base)."""
    try:
        return read_base(root, ref)[0]
    except BaseUnreadable:
        return None


def resolve(root: Path, base_mode: str | None = None, base_paths: dict | None = None,
            extra_bases: tuple = (), base_errors: tuple = ()) -> Resolution:
    """extra_bases: further (label, mode, paths) comparisons; base_errors: unreadable base refs (fail closed)."""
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
    app = root / paths.get("app", DEFAULT_PATHS["app"])
    rust = root / paths.get("rust", "rust")
    project_text = (root / "project.toml").read_text(encoding="utf-8")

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
        r.rows += [("kotlin checks", NA, "bootstrap"), ("rust checks", NA, "bootstrap"),
                   ("android package/smoke/release", NA, "bootstrap")]
    else:
        def need(label: str, ok: bool, detail: str) -> None:
            r.rows.append((label, PASS if ok else FAIL, "ok" if ok else detail))
            if not ok:
                r.problems.append(f"mode is 'app' but required component missing: {detail}")

        android_rel = app.relative_to(root)
        need(f"{android_rel}/ Gradle project", (app / "settings.gradle.kts").is_file() and (app / "gradlew").is_file()
             and (app / "app/build.gradle.kts").is_file(),
             f"{android_rel}/settings.gradle.kts, gradlew or app/build.gradle.kts not found")
        android_tbl = cfg.get("android", {})
        need("project.toml [android] version_name", bool(VERSION_NAME_RE.search(project_text)) and "version_name" in android_tbl,
             "project.toml [android] has no valid version_name = \"X.Y.Z\"")
        need("project.toml [android] version_code", bool(VERSION_CODE_RE.search(project_text)) and "version_code" in android_tbl,
             "project.toml [android] has no valid positive version_code")
        need("rust/Cargo.toml", (rust / "Cargo.toml").is_file(), "rust/Cargo.toml not found")
        need("rust/Cargo.lock", (rust / "Cargo.lock").is_file(), "rust/Cargo.lock not found (commit it)")
        tests = app / "app/src/test"
        need(f"{android_rel}/app/src/test/", tests.is_dir() and any(tests.rglob("*Test.kt")),
             f"{android_rel}/app/src/test/ has no *Test.kt files")
        need("rust tests", rust.is_dir() and has_rust_tests(rust), "no Rust tests found under rust/")
        r.rows += [("kotlin checks", "REQUIRED", "app mode"), ("rust checks", "REQUIRED", "app mode"),
                   ("android package/smoke", "REQUIRED", "app mode")]

    bases = []
    if base_mode is not None:
        bases.append(("base", base_mode, base_paths))
    bases += list(extra_bases)
    head_paths = effective_paths(cfg)
    for label, bmode, bpaths in bases:
        if bmode == "app" and mode == "bootstrap":
            r.problems.append(f"mode regression app -> bootstrap relative to {label} is forbidden")
            r.rows.append((f"mode regression ({label})", FAIL, "app -> bootstrap"))
        else:
            r.rows.append((f"mode regression ({label})", PASS, f"base={bmode} head={mode}"))
        if bpaths is not None:
            bpaths = migrate_flutter_paths(bpaths, head_paths)
            if bmode == "app" and bpaths != head_paths:
                changed = sorted(k for k in set(bpaths) | set(head_paths) if bpaths.get(k) != head_paths.get(k))
                r.problems.append(f"[paths] changed relative to {label} ({', '.join(changed)}) while the project is in "
                                  "app mode: paths changed; requires ADR/explicit override (not available in CI)")
                r.rows.append((f"[paths] unchanged ({label})", FAIL, f"changed: {', '.join(changed)}"))
            else:
                r.rows.append((f"[paths] unchanged ({label})", PASS if bpaths == head_paths else NA,
                               "same" if bpaths == head_paths else "changed, allowed (base is bootstrap)"))
    for err in base_errors:
        r.problems.append(err)
        r.rows.append(("base comparison", FAIL, err))
    if not bases and not base_errors:
        r.rows.append(("mode regression", NA, "no base given"))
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
    ap.add_argument("--base-ref", action="append", default=[],
                    help="git ref whose project.toml is compared (mode regression, [paths] change); repeatable. "
                         "An unreadable ref FAILS unless --allow-missing-base")
    ap.add_argument("--allow-missing-base", action="store_true",
                    help="tolerate a base ref without a readable project.toml (only for the very first "
                         "introduction of project.toml; CI does not use it)")
    ap.add_argument("--base-mode", help="explicit base mode (tests)")
    ns = ap.parse_args(argv)
    root = Path(ns.root)
    bases, errors = [], []
    for ref in ns.base_ref:
        try:
            m, bp = read_base(root, ref)
            bases.append((f"base {ref}", m, bp))
        except BaseUnreadable as exc:
            if not ns.allow_missing_base:
                errors.append(str(exc))
    r = resolve(root, ns.base_mode, extra_bases=tuple(bases), base_errors=tuple(errors))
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
