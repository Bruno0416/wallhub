#!/usr/bin/env python3
"""Product-agnostic naming and layer-boundary checks (ADR-0023).

Naming: the commercial product name must not appear in internal file names or code
identifiers. It may appear only in the allowlisted places below (canonical product config,
persistent technical ids, brand assets). Documentation, README, CHANGELOG and design/ are not
scanned: the product name belongs there.

Layers (Flutter, feature-first Clean Architecture):
  - features/<f>/domain: pure Dart. No Flutter/UI packages, no bridge functions, no data or
    presentation code of any feature.
  - features/<f>/data: no presentation code.
  - presentation and shared/widgets: no data-layer code, no bridge functions, no platform channels.
  - no dependency cycles between features.
Layers (Rust engine): domain depends on nothing else in the crate and on no I/O crate;
the engine crate never depends on flutter_rust_bridge.

Usage: scripts/validation/check_architecture.py [--root DIR]
Exit 0 = PASS, 1 = violations (each printed as path:line: message).
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

PRODUCT = re.compile(r"wall[_-]?hub", re.IGNORECASE)

# Directories scanned for naming. Generated output is scanned too: its generator must not
# emit the product name.
NAMING_ROOTS = ["app/lib", "app/test", "app/integration_test", "app/android/app/src",
                "app/android/app/build.gradle.kts", "app/rust_builder", "app/pubspec.yaml",
                "app/flutter_rust_bridge.yaml", "app/l10n.yaml", "rust", "scripts"]
NAMING_SUFFIXES = {".dart", ".rs", ".kt", ".kts", ".py", ".sh", ".toml", ".yaml", ".yml",
                   ".xml", ".gradle", ".arb", ".json", ".podspec", ".txt"}
SKIP_DIRS = {"build", ".dart_tool", "target", ".gradle", "__pycache__", ".cxx"}

# Exact substrings that are legitimate wherever they appear, with the reason.
ALLOWED_SUBSTRINGS = {
    # Stable Android applicationId (OQ-001): must never change with the product name.
    "io.github.bruno0416.wallhub": "persistent applicationId",
    # Brand design-token source file and its DTCG extension namespace (design asset).
    "wallhub.tokens.json": "brand design-token file",
    "$extensions.wallhub": "DTCG extension namespace of the brand tokens",
    '"wallhub"': None,  # only allowed in the files listed in ALLOWED_FILE_TOKENS
    # GitHub repository name (Bruno0416/wallhub) in links and CI.
    "Bruno0416/wallhub": "repository name",
}
# Regex exceptions for distribution and external identifiers, limited to scripts/ (release
# pipeline, CI and their tests), with the reason. Each one names something that is not internal
# code: it must stay stable or it mirrors the `[project] name` distribution slug.
ALLOWED_SCRIPT_PATTERNS = [
    (re.compile(r"wallhub-(\{|\d)"), "distribution artifact file name (<slug>-<version>.apk)"),
    (re.compile(r"""name\s*[=:]\s*"?wallhub"?"""), "project slug in project.toml/pubspec fixtures"),
    (re.compile(r'\["product"\],\s*"wallhub"'), "release-manifest product field (= slug)"),
    (re.compile(r"WALLHUB_APP_(CLIENT_ID|PRIVATE_KEY)"), "GitHub App variable/secret names set in repository settings"),
    (re.compile(r"wallhub-release\.keystore"), "release keystore custody file name (signing identity)"),
    (re.compile(r"CN=WallHub"), "certificate subject in signing fixtures"),
    (re.compile(r"evil/wallhub"), "fork repository name in promotion tests"),
    (re.compile(r"design/wallhub-(symbol|wordmark)\.svg"), "brand asset file names"),
]

# Files that may contain the product name anywhere, with the reason.
ALLOWED_FILES = {
    "app/lib/app/config/product.dart": "canonical product configuration (Dart)",
    "scripts/validation/check_architecture.py": "this checker",
    "scripts/tests/test_check_architecture.py": "checker tests (synthetic violations)",
}
# Per-file extra substrings.
ALLOWED_FILE_TOKENS = {
    "scripts/dev/gen_dart_tokens.py": ['"wallhub"', "wallhub."],
    "scripts/tests/test_gen_dart_tokens.py": ['"wallhub"', "wallhub."],
    "app/test/app/theme/token_parity_test.dart": ["'wallhub'", "wallhub."],
    "app/test/app/theme/typography_test.dart": ["['wallhub']", "wallhub."],
}

GENERATED_FN_MODULES = re.compile(
    r"package:app/core/bridge/generated/(api/(core|feed|library|downloads|providers|tools)\.dart|frb_generated\.dart)")
UI_PACKAGES = re.compile(r"package:(flutter|flutter_riverpod|morph_expressive|material_ui|fluent_icons_kit|go_router)/")
IMPORT = re.compile(r"^\s*(?:import|export)\s+'([^']+)'", re.MULTILINE)
FEATURE_PATH = re.compile(r"package:app/features/([a-z_]+)/(domain|data|presentation)/")


def walk(root: Path, rel: str):
    base = root / rel
    if base.is_file():
        yield base
        return
    if not base.exists():
        return
    for p in sorted(base.rglob("*")):
        if p.is_file() and not (set(p.relative_to(root).parts) & SKIP_DIRS):
            yield p


def check_naming(root: Path) -> list[str]:
    errors: list[str] = []
    for rel in NAMING_ROOTS:
        for path in walk(root, rel):
            r = path.relative_to(root).as_posix()
            # Path components (files and directories) never carry the product name, except the
            # Kotlin package directory of the stable namespace, which is not product-named.
            if PRODUCT.search(r):
                errors.append(f"{r}: product name in a file or directory name")
                continue
            if path.suffix not in NAMING_SUFFIXES or r in ALLOWED_FILES:
                continue
            try:
                text = path.read_text(encoding="utf-8")
            except UnicodeDecodeError:
                continue
            extra = ALLOWED_FILE_TOKENS.get(r, [])
            for n, line in enumerate(text.splitlines(), 1):
                if not PRODUCT.search(line):
                    continue
                cleaned = line
                for token, reason in ALLOWED_SUBSTRINGS.items():
                    if reason is not None:
                        cleaned = cleaned.replace(token, "")
                for token in extra:
                    cleaned = cleaned.replace(token, "")
                if r.startswith("scripts/"):
                    for pattern, _reason in ALLOWED_SCRIPT_PATTERNS:
                        cleaned = pattern.sub("", cleaned)
                if PRODUCT.search(cleaned):
                    errors.append(f"{r}:{n}: product name used internally "
                                  "(use Product.name / [product] name, or a neutral identifier)")
    return errors


def dart_imports(path: Path) -> list[tuple[int, str]]:
    text = path.read_text(encoding="utf-8")
    out = []
    for m in IMPORT.finditer(text):
        out.append((text.count("\n", 0, m.start()) + 1, m.group(1)))
    return out


def check_flutter_layers(root: Path) -> list[str]:
    errors: list[str] = []
    lib = root / "app/lib"
    if not lib.exists():
        return errors
    graph: dict[str, set[str]] = {}
    for path in sorted(lib.rglob("*.dart")):
        r = path.relative_to(root).as_posix()
        rl = path.relative_to(lib).as_posix()
        if rl.startswith("core/bridge/generated/") or rl.startswith("l10n/"):
            continue
        parts = rl.split("/")
        feature = parts[1] if parts[0] == "features" and len(parts) > 2 else None
        layer = parts[2] if feature and len(parts) > 3 else None
        for line, uri in dart_imports(path):
            fm = FEATURE_PATH.match(uri)
            if feature and fm and fm.group(1) != feature:
                graph.setdefault(feature, set()).add(fm.group(1))
            if layer == "domain":
                if UI_PACKAGES.match(uri) or uri.startswith("package:flutter/"):
                    errors.append(f"{r}:{line}: domain imports a UI/framework package ({uri})")
                if GENERATED_FN_MODULES.match(uri):
                    errors.append(f"{r}:{line}: domain imports bridge functions ({uri})")
                if fm and fm.group(2) != "domain":
                    errors.append(f"{r}:{line}: domain depends on {fm.group(2)} ({uri})")
                if uri.startswith("package:app/") and not (fm or uri.startswith("package:app/core/bridge/generated/api/")):
                    errors.append(f"{r}:{line}: domain depends on app code outside domain layers ({uri})")
            elif layer == "data":
                if fm and fm.group(2) == "presentation":
                    errors.append(f"{r}:{line}: data depends on presentation ({uri})")
            ui = layer == "presentation" or rl.startswith("shared/widgets/")
            if ui:
                if fm and fm.group(2) == "data":
                    errors.append(f"{r}:{line}: presentation depends on a data implementation ({uri})")
                if GENERATED_FN_MODULES.match(uri):
                    errors.append(f"{r}:{line}: presentation calls the bridge directly ({uri}); use a repository")
                if uri == "package:flutter/services.dart" and "MethodChannel" in path.read_text(encoding="utf-8"):
                    errors.append(f"{r}:{line}: platform channel in presentation; use a data source")
    # Feature-level cycles.
    def cycle_from(start: str) -> list[str] | None:
        stack = [(start, [start])]
        while stack:
            node, trail = stack.pop()
            for nxt in sorted(graph.get(node, ())):
                if nxt == start:
                    return trail + [start]
                if nxt not in trail:
                    stack.append((nxt, trail + [nxt]))
        return None
    seen: set[frozenset[str]] = set()
    for f in sorted(graph):
        cyc = cycle_from(f)
        if cyc and frozenset(cyc) not in seen:
            seen.add(frozenset(cyc))
            errors.append(f"app/lib/features: dependency cycle between features: {' -> '.join(cyc)}")
    return errors


RUST_IO_CRATES = re.compile(r"\b(reqwest|rusqlite|tokio::(fs|net|io)|std::fs|std::net|flutter_rust_bridge)\b")
RUST_CRATE_LAYER = re.compile(r"\bcrate::(application|data|infrastructure|runtime)\b")


def check_rust_layers(root: Path) -> list[str]:
    errors: list[str] = []
    src = root / "rust/crates/engine/src/domain"
    for path in sorted(src.rglob("*.rs")) if src.exists() else []:
        r = path.relative_to(root).as_posix()
        for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            code = line.split("//", 1)[0]
            if RUST_CRATE_LAYER.search(code):
                errors.append(f"{r}:{n}: domain depends on an outer layer")
            m = RUST_IO_CRATES.search(code)
            # error.rs maps I/O and SQLite errors into the domain error kinds; that conversion is
            # the only allowed mention, and only in `impl From<...>` lines.
            if m and not (path.name == "error.rs" and "From<" in code):
                errors.append(f"{r}:{n}: domain uses an I/O crate ({m.group(0)})")
    cargo = root / "rust/crates/engine/Cargo.toml"
    if cargo.exists() and "flutter_rust_bridge" in cargo.read_text(encoding="utf-8"):
        errors.append("rust/crates/engine/Cargo.toml: engine must not depend on flutter_rust_bridge")
    return errors


def main() -> int:
    ap = argparse.ArgumentParser(description="Naming and layer-boundary checks (ADR-0023).")
    ap.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    args = ap.parse_args()
    errors = check_naming(args.root) + check_flutter_layers(args.root) + check_rust_layers(args.root)
    for e in errors:
        print(e)
    if errors:
        print(f"FAIL: architecture ({len(errors)} violation(s))")
        return 1
    print("PASS: architecture (naming, Flutter layers, Rust domain)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
