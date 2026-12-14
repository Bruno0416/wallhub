#!/usr/bin/env bash
# Local-first preflight entry point. Thin wrapper: the orchestration lives in scripts/ci/preflight.py (stdlib only).
#   scripts/ci/preflight.sh                 quick mode (daily development)
#   scripts/ci/preflight.sh full            full mode (mandatory before pushing a candidate)
#   scripts/ci/preflight.sh --list | --help
# Env: PREFLIGHT_PYTHON (interpreter, default python3), PREFLIGHT_SIMULATE_MISSING=tool[,tool] (test hook that
# makes the named tools look uninstalled), PREFLIGHT_EMULATOR_SERIAL (emulator for the smoke test).
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
py="${PREFLIGHT_PYTHON:-python3}"
if ! command -v "$py" >/dev/null 2>&1; then
  echo "BLOCKED: $py not found. Install Python 3.11+ (or set PREFLIGHT_PYTHON)." >&2
  exit 1
fi
exec "$py" "$here/preflight.py" "$@"
