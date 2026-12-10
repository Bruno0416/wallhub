#!/usr/bin/env bash
# Create or update the repository rulesets from scripts/ci/rulesets/*.json.
# OWNER/ORCHESTRATOR TOOL: it mutates repository settings. Default is a dry run; pass --apply to execute.
# Requires an authenticated `gh` with repository administration rights. Idempotent: matches by name.
# Usage: apply_rulesets.sh [--apply] [owner/repo]
set -euo pipefail

apply=0
if [ "${1:-}" = "--apply" ]; then apply=1; shift; fi
repo="${1:-$(gh repo view --json nameWithOwner -q .nameWithOwner)}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

existing="$(gh api "repos/${repo}/rulesets" --paginate)"
for file in "$root"/scripts/ci/rulesets/*.json; do
  name="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["name"])' "$file")"
  id="$(python3 -c 'import json,sys; n=sys.argv[1]; print(next((r["id"] for r in json.load(sys.stdin) if r["name"]==n), ""))' "$name" <<< "$existing")"
  if [ -n "$id" ]; then method="PUT"; path="repos/${repo}/rulesets/${id}"; else method="POST"; path="repos/${repo}/rulesets"; fi
  echo "${method} ${path}  (${name})"
  if [ "$apply" -eq 1 ]; then
    gh api --method "$method" "$path" --input "$file" --silent
  fi
done
[ "$apply" -eq 1 ] || echo "dry run only; re-run with --apply to execute"
