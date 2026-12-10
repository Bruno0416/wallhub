#!/usr/bin/env bash
# App-mode quality checks, one scope per CI job. Never called in bootstrap mode.
# Usage: scripts/ci/run_checks.sh flutter|rust|android-lint
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"
scope="${1:?usage: run_checks.sh flutter|rust|android-lint}"

case "$scope" in
  flutter)
    # Generated sources must match their inputs (ARB parts, DTCG tokens).
    python3 scripts/dev/merge_arb.py --check
    python3 scripts/dev/gen_dart_tokens.py --check
    cd app
    flutter --version
    flutter pub get --enforce-lockfile
    dart format --output=none --set-exit-if-changed lib test
    flutter gen-l10n
    git diff --exit-code -- . ':(exclude)pubspec.lock' || { echo "::error::flutter gen-l10n changed tracked files; commit the result"; exit 1; }
    flutter analyze --fatal-infos
    flutter test --reporter expanded
    ;;
  rust)
    # Rust unit tests + lints, then verify committed FRB output equals a fresh codegen run.
    python3 scripts/dev/gen_frb_mirrors.py --check
    (
      cd rust
      cargo fmt --all -- --check
      cargo clippy --locked --workspace --all-targets -- -D warnings
      cargo test --locked --workspace
    )
    frb="$(python3 scripts/ci/frb_version.py rust/Cargo.lock)"
    # The binary is cached by the workflow keyed on the FRB version; install only when absent or another version.
    have_frb=""
    if command -v flutter_rust_bridge_codegen >/dev/null 2>&1; then
      have_frb="$(flutter_rust_bridge_codegen --version 2>/dev/null || true)"
    fi
    if [[ "$have_frb" != *"$frb"* ]]; then
      cargo install flutter_rust_bridge_codegen --locked --version "$frb"
    fi
    (cd app && flutter pub get --enforce-lockfile && flutter_rust_bridge_codegen generate)
    git diff --exit-code -- app/lib/src/rust rust/crates/engine_bridge || {
      echo "::error::FRB generated code is out of date; run flutter_rust_bridge_codegen generate and commit"; exit 1; }
    ;;
  android-lint)
    (cd app && flutter pub get --enforce-lockfile)
    # pub get writes a plugin registrant that includes dev dependencies (integration_test), which the
    # release variant does not compile; --config-only regenerates the release configuration first.
    (cd app && flutter build apk --release --config-only)
    (cd app/android && ./gradlew --no-daemon --warning-mode=all :app:lintRelease)
    ;;
  *)
    echo "unknown scope: $scope" >&2
    exit 2
    ;;
esac
