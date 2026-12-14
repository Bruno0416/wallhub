#!/usr/bin/env bash
# App-mode quality checks, one scope per CI job. Never called in bootstrap mode.
# Usage: scripts/ci/run_checks.sh kotlin|rust|libraries|android-lint
#   kotlin       library pins, then Gradle JVM unit tests of :app and of the two extracted libraries (included
#                builds from external/, ADR-0028; native build skipped)
#   rust         cargo fmt, clippy -D warnings, cargo test (the engine_jni contract fixtures drift check is a test)
#   libraries    library pins, then the Fluent icon sources of the pinned commit must equal a fresh generator run
#   android-lint Gradle lint of :app (release variant; the native build is not needed). The libraries are
#                linted in their own repositories.
# Gradle runs from android/ (the wrapper is the pinned build tool). In CI (CI=true) the daemon is disabled.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"
scope="${1:?usage: run_checks.sh kotlin|rust|libraries|android-lint}"

gradle() { # run from the repository root; all Gradle work happens in android/
  local daemon=()
  [ "${CI:-}" = "true" ] && daemon=(--no-daemon)
  (cd android && ./gradlew "${daemon[@]}" --warning-mode=all "$@")
}

check_pins() {
  # Every library submodule must be checked out at the commit this repository records, without local edits:
  # the recorded SHA is the version the app is built and tested with.
  local status bad=0
  status="$(git submodule status --recursive)"
  [ -n "$status" ] || { echo "no library submodules: run git submodule update --init --recursive" >&2; return 1; }
  while IFS= read -r line; do
    case "${line:0:1}" in
      " ") ;;
      "-") echo "submodule not initialised: $line" >&2; bad=1 ;;
      "+") echo "submodule not at its recorded commit: $line" >&2; bad=1 ;;
      *) echo "submodule in conflict: $line" >&2; bad=1 ;;
    esac
  done <<<"$status"
  # Untracked files the build may write (local.properties, caches) are ignored by the libraries themselves.
  if [ -n "$(git submodule foreach --quiet --recursive 'git status --porcelain --untracked-files=no')" ]; then
    echo "a library submodule has local modifications" >&2
    bad=1
  fi
  [ "$bad" -eq 0 ] && echo "library pins: $(git submodule status | awk '{print $2"@"substr($1,1,10)}' | tr '\n' ' ')"
  return "$bad"
}

check_icons() {
  # The generator downloads the pinned upstream SVGs unless its build/ cache is already present.
  local gen=external/fluent-icons-compose/scripts
  local args=(--check)
  [ -d "$gen/build" ] && args+=(--offline)
  python3 -I "$gen/generate.py" "${args[@]}"
}

case "$scope" in
  kotlin)
    check_pins
    gradle -PskipNative=true \
      :app:testDebugUnitTest \
      :fluent-icons-compose:fluent-icons:testDebugUnitTest \
      :expressive-motion-compose:motion:testDebugUnitTest
    ;;
  rust)
    (
      cd rust
      cargo fmt --all -- --check
      cargo clippy --locked --workspace --all-targets -- -D warnings
      cargo test --locked --workspace
    )
    ;;
  libraries)
    check_pins
    check_icons
    ;;
  android-lint)
    gradle -PskipNative=true :app:lintRelease
    ;;
  *)
    echo "unknown scope: $scope" >&2
    exit 2
    ;;
esac
