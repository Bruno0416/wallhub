#!/usr/bin/env python3
"""Product-agnostic naming and layer-boundary checks (ADR-0023).

Naming: the commercial product name must not appear in internal file names or code
identifiers. It may appear only in the allowlisted places below (canonical product config,
persistent technical ids, brand assets). Documentation, README, CHANGELOG and design/ are not
scanned: the product name belongs there.

Layers (Kotlin, feature-first Clean Architecture; android/app/src/*/java/io/github/bruno0416/app/):
  - features/<f>/domain: pure Kotlin. No android.* / androidx.compose.*, no core.bridge, no UI packages
    (shared.components, app.theme, app.navigation), no data or presentation of any feature.
  - features/<f>/data: no presentation code.
  - features/<f>/presentation: no core.bridge and no data layer (own or foreign).
  - a feature never imports another feature's data or presentation; importing another feature's domain needs an
    entry in KOTLIN_CROSS_FEATURE_ALLOWED (empty by default: shared needs move to core/ or shared/).
  - core/ and shared/ never import features/.
  - the extracted libraries (external/*, ADR-0028) never import the app package (libraries are app-independent).
Layers (Rust engine): domain depends on nothing else in the crate and on no I/O crate;
the engine crate never depends on a bridge crate (jni).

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
NAMING_ROOTS = ["android", "rust", "scripts"]
NAMING_SUFFIXES = {".rs", ".kt", ".kts", ".py", ".sh", ".toml", ".yaml", ".yml",
                   ".xml", ".gradle", ".json", ".txt", ".properties", ".pro", ".java"}
SKIP_DIRS = {"build", "target", ".gradle", ".kotlin", "__pycache__", ".cxx"}

# Exact substrings that are legitimate wherever they appear, with the reason.
ALLOWED_SUBSTRINGS = {
    # Stable Android applicationId (OQ-001): must never change with the product name.
    # Persistent technical id (project.toml [android] application_id): it keeps the installed app and its SQLite
    # library upgradable and must NEVER be renamed with the product, so it is the one allowed literal in code.
    # (handled by APP_ID, a regex, so that a Kotlin PACKAGE like io.github.bruno0416.wallhub.core is still flagged)
    # Brand design-token source file and its DTCG extension namespace (design asset).
    "wallhub.tokens.json": "brand design-token file",
    "$extensions.wallhub": "DTCG extension namespace of the brand tokens",
    '"wallhub"': None,  # only allowed in the files listed in ALLOWED_FILE_TOKENS
    # GitHub repository name (Bruno0416/wallhub) in links and CI.
    "Bruno0416/wallhub": "repository name",
}
# The stable applicationId, optionally with the .review/.dev build suffix, but never as the prefix of a longer
# dotted name (a package or class path such as io.github.bruno0416.wallhub.core is product-named code).
APP_ID = re.compile(r"io\.github\.bruno0416\.wallhub(?:\.(?:review|dev))?(?![\w]|\.[A-Za-z_])")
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
    "scripts/validation/check_architecture.py": "this checker",
    "scripts/tests/test_check_architecture.py": "checker tests (synthetic violations)",
}

# Per-file extra substrings (none since the Flutter token tools were removed).
ALLOWED_FILE_TOKENS: dict[str, list[str]] = {}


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
                cleaned = APP_ID.sub("", line)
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


# --- Kotlin (native Android) layers -----------------------------------------------------------------------------

APP_PACKAGE = "io.github.bruno0416.app"
KOTLIN_APP_SRC = "android/app/src"
KOTLIN_LIB_ROOTS = ["external"]
KOTLIN_IMPORT = re.compile(r"^\s*import\s+([\w.]+?)(?:\.\*)?(?:\s+as\s+\w+)?\s*$", re.MULTILINE)
KOTLIN_FEATURE = re.compile(re.escape(APP_PACKAGE) + r"\.features\.([a-z0-9_]+)\.(domain|data|presentation)\b")
KOTLIN_DOMAIN_FORBIDDEN = (
    ("android.", "Android framework"),
    ("androidx.compose.", "Compose"),
    (APP_PACKAGE + ".core.bridge", "the JNI bridge"),
    (APP_PACKAGE + ".shared.components", "shared UI components"),
    (APP_PACKAGE + ".app.theme", "the theme"),
    (APP_PACKAGE + ".app.navigation", "navigation"),
)
# Explicit allow-list of cross-feature DOMAIN imports as (importing feature, imported feature). Empty on purpose:
# a need shared by two features moves to core/ or shared/ instead (docs/project/session-04-native-migration.md).
KOTLIN_CROSS_FEATURE_ALLOWED: set = set()
# core.bridge types that presentation may name: the typed error carrier. Repositories throw BridgeException(kind) and
# presentation maps its ErrorKind to ErrorUiKind (session-04 contract, "Errors"); nothing else of the bridge is allowed.
KOTLIN_PRESENTATION_BRIDGE_ALLOWED = {APP_PACKAGE + ".core.bridge.BridgeException"}


def kotlin_imports(path: Path) -> list[tuple[int, str]]:
    text = path.read_text(encoding="utf-8")
    return [(text.count("\n", 0, m.start()) + 1, m.group(1)) for m in KOTLIN_IMPORT.finditer(text)]


def kotlin_position(rel: Path) -> tuple[str | None, str | None, str | None]:
    """(top-level area, feature, layer) of a file under .../java/io/github/bruno0416/app/ (None when elsewhere)."""
    parts = rel.parts
    marker = ["io", "github", "bruno0416", "app"]
    for i in range(len(parts) - len(marker)):
        if list(parts[i:i + 4]) == marker:
            rest = parts[i + 4:]
            area = rest[0] if len(rest) > 1 else None
            if area == "features" and len(rest) > 3:
                return area, rest[1], rest[2]
            return area, None, None
    return None, None, None


def check_kotlin_layers(root: Path) -> list[str]:
    errors: list[str] = []
    src = root / KOTLIN_APP_SRC
    for path in sorted(src.rglob("*.kt")) if src.exists() else []:
        rel = path.relative_to(src)
        if set(rel.parts) & SKIP_DIRS:
            continue
        r = path.relative_to(root).as_posix()
        area, feature, layer = kotlin_position(rel)
        for line, imp in kotlin_imports(path):
            fm = KOTLIN_FEATURE.match(imp)
            if area in ("core", "shared") and fm:
                errors.append(f"{r}:{line}: {area}/ imports a feature ({imp}); features depend on core/shared, never the reverse")
            if feature is None:
                continue
            if fm and fm.group(1) != feature:
                other, other_layer = fm.group(1), fm.group(2)
                if other_layer != "domain":
                    errors.append(f"{r}:{line}: feature '{feature}' imports the {other_layer} layer of feature "
                                  f"'{other}' ({imp})")
                elif (feature, other) not in KOTLIN_CROSS_FEATURE_ALLOWED:
                    errors.append(f"{r}:{line}: feature '{feature}' imports the domain of feature '{other}' ({imp}); "
                                  "move the shared type to core/ or add it to KOTLIN_CROSS_FEATURE_ALLOWED")
            if layer == "domain":
                for prefix, what in KOTLIN_DOMAIN_FORBIDDEN:
                    if imp == prefix.rstrip(".") or imp.startswith(prefix if prefix.endswith(".") else prefix + "."):
                        errors.append(f"{r}:{line}: domain imports {what} ({imp})")
                if fm and fm.group(2) != "domain":
                    errors.append(f"{r}:{line}: domain depends on the {fm.group(2)} layer ({imp})")
            elif layer == "data":
                if fm and fm.group(2) == "presentation":
                    errors.append(f"{r}:{line}: data depends on presentation ({imp})")
            elif layer == "presentation":
                if (imp == APP_PACKAGE + ".core.bridge" or imp.startswith(APP_PACKAGE + ".core.bridge.")) \
                        and imp not in KOTLIN_PRESENTATION_BRIDGE_ALLOWED:
                    errors.append(f"{r}:{line}: presentation calls the bridge directly ({imp}); go through a repository")
                if fm and fm.group(2) == "data" and fm.group(1) == feature:
                    errors.append(f"{r}:{line}: presentation depends on a data implementation ({imp})")
    for rel_root in KOTLIN_LIB_ROOTS:
        base = root / rel_root
        for path in sorted(base.rglob("*.kt")) if base.exists() else []:
            if set(path.relative_to(root).parts) & SKIP_DIRS:
                continue
            for line, imp in kotlin_imports(path):
                if imp == APP_PACKAGE or imp.startswith(APP_PACKAGE + "."):
                    errors.append(f"{path.relative_to(root).as_posix()}:{line}: library/sample imports the app package "
                                  f"({imp}); libraries must stay app-independent")
    return errors


RUST_IO_CRATES = re.compile(r"\b(reqwest|rusqlite|tokio::(fs|net|io)|std::fs|std::net|jni)\b")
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
    if cargo.exists():
        text = cargo.read_text(encoding="utf-8")
        for dep in ("jni",):
            if re.search(rf"(?m)^{dep}\b", text):
                errors.append(f"rust/crates/engine/Cargo.toml: engine must not depend on {dep} (bridges depend on the engine)")
    return errors


def main() -> int:
    ap = argparse.ArgumentParser(description="Naming and layer-boundary checks (ADR-0023).")
    ap.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    args = ap.parse_args()
    errors = (check_naming(args.root) + check_kotlin_layers(args.root)
              + check_rust_layers(args.root))
    for e in errors:
        print(e)
    if errors:
        print(f"FAIL: architecture ({len(errors)} violation(s))")
        return 1
    print("PASS: architecture (naming, Kotlin layers, Rust domain)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
