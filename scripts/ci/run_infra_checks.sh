#!/usr/bin/env bash
# Run every CI-infrastructure check locally (and in the `infra-checks` CI job).
# Prints a PASS/FAIL/BLOCKED/NOT APPLICABLE table; exits non-zero on any FAIL.
# BLOCKED = could not run (missing tool); it is never counted as PASS.
#
# Env: INFRA_PYTHON (python used for scripts/tests; default: .tools/venv/bin/python if present, else python3)
set -uo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root" || exit 2

py="${INFRA_PYTHON:-}"
if [ -z "$py" ]; then
  if [ -x "$root/.tools/venv/bin/python" ]; then py="$root/.tools/venv/bin/python"; else py="python3"; fi
fi
export PATH="$root/.tools/bin:$PATH"

names=()
statuses=()
details=()
record() { names+=("$1"); statuses+=("$2"); details+=("$3"); }

run_check() { # name cmd...
  local name="$1"; shift
  local out rc
  out="$("$@" 2>&1)"; rc=$?
  if [ "$rc" -eq 0 ]; then
    if grep -q '^NOT APPLICABLE' <<<"$out"; then record "$name" "NOT APPLICABLE" "$(grep -m1 '^NOT APPLICABLE' <<<"$out")"; else record "$name" "PASS" ""; fi
  else
    record "$name" "FAIL" "exit $rc"
    echo "----- $name (exit $rc) -----"; echo "$out" | tail -n 40
  fi
}

have() { command -v "$1" >/dev/null 2>&1; }

# --- tools -----------------------------------------------------------------------------------
if ! have actionlint || ! have shellcheck; then
  if bash scripts/ci/install_tools.sh >/dev/null 2>&1; then :; fi
fi

# --- workflow lint ---------------------------------------------------------------------------
if have actionlint; then
  mapfile -t wfs < <(find .github/workflows -maxdepth 1 -name '*.yml' | sort)
  if [ "${#wfs[@]}" -gt 0 ]; then run_check "actionlint" actionlint -shellcheck="$(command -v shellcheck || true)" "${wfs[@]}"; else record "actionlint" "FAIL" "no workflows"; fi
else
  record "actionlint" "BLOCKED" "actionlint not installed (scripts/ci/install_tools.sh failed: offline?)"
fi

if have shellcheck; then
  mapfile -t sh_files < <(git ls-files -co --exclude-standard '*.sh' | sort)
  if [ "${#sh_files[@]}" -gt 0 ]; then run_check "shellcheck (${#sh_files[@]} files)" shellcheck -x "${sh_files[@]}"; else record "shellcheck" "NOT APPLICABLE" "no shell scripts"; fi
else
  record "shellcheck" "BLOCKED" "shellcheck not installed"
fi

# --- python checks ---------------------------------------------------------------------------
run_check "python syntax (compileall)" "$py" -m compileall -q scripts
if "$py" -c 'import yaml' 2>/dev/null; then
  run_check "workflow policy" "$py" scripts/validation/check_workflows.py
else
  record "workflow policy" "BLOCKED" "PyYAML missing (pip install --require-hashes -r scripts/requirements-ci.txt)"
fi
run_check "project mode" "$py" scripts/ci/resolve_mode.py
run_check "docs links/anchors/mermaid" "$py" scripts/validation/check_docs.py
run_check "agent files" "$py" scripts/validation/check_agents.py
run_check "roadmap consistency" "$py" scripts/validation/check_roadmap.py
run_check "design assets" "$py" scripts/validation/check_design_assets.py
run_check "secret scan" "$py" scripts/validation/check_secrets.py
run_check "architecture (naming, layers)" "$py" scripts/validation/check_architecture.py

# --- unit tests ------------------------------------------------------------------------------
tests_out="$("$py" -m unittest discover -s scripts/tests -p 'test_*.py' 2>&1)"; rc=$?
summary="$(grep -E '^(Ran [0-9]+ tests|OK|FAILED)' <<<"$tests_out" | tr '\n' ' ')"
if [ "$rc" -eq 0 ]; then
  skipped="$(grep -oE 'skipped=[0-9]+' <<<"$tests_out" | head -n1 | cut -d= -f2)"
  if [ -n "${skipped:-}" ] && [ "$skipped" -gt 0 ]; then
    record "unit tests" "PASS" "$summary (BLOCKED subset: $skipped skipped, see output)"
  else
    record "unit tests" "PASS" "$summary"
  fi
else
  record "unit tests" "FAIL" "$summary"
  echo "$tests_out" | tail -n 60
fi

# --- report ----------------------------------------------------------------------------------
fail=0
echo
printf '%-34s %-15s %s\n' "CHECK" "STATUS" "DETAIL"
printf '%-34s %-15s %s\n' "-----" "------" "------"
for i in "${!names[@]}"; do
  printf '%-34s %-15s %s\n' "${names[$i]}" "${statuses[$i]}" "${details[$i]}"
  [ "${statuses[$i]}" = "FAIL" ] && fail=1
done
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### Infrastructure checks"; echo
    echo "| Check | Status | Detail |"; echo "|---|---|---|"
    for i in "${!names[@]}"; do echo "| ${names[$i]} | ${statuses[$i]} | ${details[$i]} |"; done
  } >> "$GITHUB_STEP_SUMMARY"
fi
exit "$fail"
