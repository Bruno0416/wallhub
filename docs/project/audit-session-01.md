# Session 01 infrastructure audit (P4)

Audit of governance, documentation and CI/CD before any application code exists. Statuses follow
[status.md](status.md). Every PASS below was observed in a real local run or a real GitHub Actions
run; run ids are listed so they can be re-opened.

## Local checks

Command: `bash scripts/ci/run_infra_checks.sh` (branch `fix/p4-audit`).

| Check | Status | Detail |
|---|---|---|
| actionlint | PASS | all workflows |
| shellcheck | PASS | 8 scripts |
| python syntax | PASS | `compileall` |
| workflow policy | PASS | pinned actions, permissions, no `secrets: inherit`, `always()` on `needs.*.result` |
| project mode | PASS | `bootstrap` |
| docs links/anchors/mermaid | PASS | 35/35 Mermaid diagrams also rendered with mermaid-cli by the QA reviewer |
| agent files | PASS | every `.agents/` file reachable from the index |
| roadmap consistency | PASS | — |
| design assets | PASS | SVGs: no `<image>`, no external href, viewBox present |
| secret scan | PASS | — |
| unit tests | PASS | 279 tests |

Remote settings, read-only: `python scripts/ci/check_github_settings.py` → 28/28 PASS (repository
merge settings, Actions permissions, `automation` and `release-signing` environments restricted to
`candidate` and `main`, rulesets `protect-main`, `protect-candidate`, `protect-release-tags`).

## Remote end-to-end test (no release)

| Step | Status | Evidence |
|---|---|---|
| PR CI on `candidate` (bootstrap: app jobs skipped as not applicable) | PASS | run 48619762123 |
| Negative test: PR with a broken link is blocked | PASS | PR #5, run 48620376690: Candidate gate FAIL, merge blocked by ruleset; closed |
| Push to `candidate` → gate → promote job | FAIL → fixed | run 48619935224: promote skipped (implicit `success()` with skipped ancestors); fixed in PR #4, validator rule + test added |
| Promote job after fix | BLOCKED (expected) | run 48620604527: "automation app not configured" (OQ-002) |
| Promotion PR `candidate` → `main` | PASS (owner token substitute) | PR #6 created by `scripts/release/promotion.py ensure` run locally; run 48620879663 Promotion gate PASS; merge commit `46e822d` |
| Push to `main` → release workflow | PASS | run 48621041989: tree identical to promoted candidate head; package/publish skipped in bootstrap; 0 releases, 0 tags |
| `candidate` survives `delete_branch_on_merge` | PASS | protected by ruleset |

## Findings and fixes

Security review of CI/CD (20 items) and QA review of documentation (14 items). All fixed on
`fix/p4-audit` except where noted. Main items:

- Environment `automation` had no branch policy → restricted to `candidate`/`main` (both environments).
- Release manifest recorded `github.sha` instead of the built commit → explicit `commit` input, HEAD check.
- Recovery rebuild was not reproducible → "adopt verified draft" path in `publish_release.py`.
- Signing secrets and App key exposed at job level / via `secrets: inherit` → step-scoped only; validator forbids regressions.
- `resolve_mode.py` failed open on unreadable refs → fails closed; `[paths]` changes in app mode require an ADR.
- Promotion trusted any check-run → only `github-actions` app; promoted head must be an ancestor of `candidate`; root commit pinned.
- ABIs reduced to `arm64-v8a` + `x86_64`; 16 KB page alignment verified statically (ELF `PT_LOAD` + `zipalign -P 16`).
- Documentation contradictions (navigation model, FRB/freezed, provider status, colour bands, fit-my-screen arithmetic) reconciled.

## Limitations

- Adopt, App-token and signing paths are covered by unit and static tests only; they run live
  once the GitHub App and the signing key exist.
- Application jobs (Rust, Flutter, APK, smoke) are untested until `project.toml` switches to `app`.
- A PR can edit the workflow that gates it; accepted and documented in
  [ci-cd.md](../release/ci-cd.md) with compensating controls.

## Blocked on the owner

- OQ-002: create the `wallhub-automation` GitHub App and store its secrets in `automation`.
- OQ-003: generate and custody the release signing key; store it in `release-signing`.
- OQ-001: confirm the applicationId.
