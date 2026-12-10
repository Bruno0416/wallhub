# Project status

Real state of the repository. Updated at the end of every phase. Statuses: **PASS** (verified
by real execution), **FAIL**, **BLOCKED** (needs a specific external element), **NOT APPLICABLE**
(not relevant at this stage), **IN PROGRESS**, **NOT STARTED**.

- **Stage:** foundation (session 01). Project mode: `bootstrap` ([`project.toml`](../../project.toml)).
- **Application code:** none. No Flutter app, no Rust crates, no SQLite schema, no APK.
- **Releases:** none. No tags. `v0.1.0` is planned ([roadmap](../roadmap/v0.1.0.md)).
- **Brand identity:** final ([brand](../design/brand.md)); design foundations in [`design/`](../../design/README.md).
- **Last updated:** branch `design/final-identity`, on top of `candidate` `acc5797`.

## Session 01 phases

| Phase | Status | Evidence | Pending |
|---|---|---|---|
| P0 Audit and repository | PASS | Private repo `Bruno0416/wallhub`; `main` (bootstrap `ef2b744`), `candidate` | — |
| P1 Governance | PASS | PR #1 squash-merged into `candidate` (`203737e`) | — |
| P2 Documentation and architecture | PASS | PR #2 (`a29920a`); audit fixes on `fix/p4-audit` | — |
| P3 CI/CD | PASS (bootstrap scope) | PR #3 (`b9c34d4`), fix PR #4 (`882e8d3`); app-mode jobs untested until app code exists | GitHub App, signing key |
| P4 Infrastructure audit | PASS with BLOCKED items | [audit-session-01.md](audit-session-01.md) | See audit "Blocked" |
| P5 Logo round 1 | PASS | PR #8 (`20861af`), five candidates | — |
| P6 Logo refinement | PASS | Round 02 PR #9 (`4408fb5`), round 03 PR #10 (`acc5797`); owner approved E / p3 | — |
| P7 Visual identity and design foundations | PASS | Branch `design/final-identity`: logo system, tokens, Android icon and splash, marketing, graphic language, components, product studies, motion; [decision record](../design/brand-decision-record.md) | Social preview upload (manual, owner) |
| P8 Final audit and handoff | PASS | Infra checks all PASS (see below); [next-session.md](next-session.md) | — |

## Integration history

| PR | Into | Result | Commit |
|---|---|---|---|
| #1 governance | `candidate` | squash | `203737e` |
| #2 documentation | `candidate` | squash | `a29920a` |
| #3 CI/CD | `candidate` | squash | `b9c34d4` |
| #4 promote-job condition fix | `candidate` | squash | `882e8d3` |
| #5 negative test (broken link) | `candidate` | blocked by gate, closed unmerged | — |
| #6 promotion `candidate` → `main` | `main` | merge commit | `46e822d` |
| #7 P4 audit fixes | `candidate` | squash | `59bbcee` |
| #8 logo round 01 | `candidate` | squash | `20861af` |
| #9 logo round 02 | `candidate` | squash | `4408fb5` |
| #10 logo round 03 | `candidate` | squash | `acc5797` |
| final identity and design system | `candidate` | PR from `design/final-identity` | see PR |

Promotion `candidate` → `main` stays **BLOCKED** by design until the automation GitHub App exists
(OQ-002): the promote job reports "automation app not configured" and `main` remains at `46e822d`.

## Last local verification (design/final-identity)

`bash scripts/ci/run_infra_checks.sh`: actionlint, shellcheck (14 files), compileall, workflow
policy, project mode, docs links, agent files, roadmap, design assets (including the asset
manifest), secret scan and 284 unit tests: all PASS. `design/tools/tokens_build.py --check`:
light, dark and AMOLED 71 PASS / 0 FAIL / 6 EXEMPT. Master `design/brand/logos/symbol.svg`
verified identical to `acc5797:design/brand/rounds/round-03/E/p3/symbol.svg` (root size only).

## Owner actions pending

See [open-questions.md](open-questions.md) (OQ-001 applicationId, OQ-002 automation GitHub App,
OQ-003 signing key). OQ-010 (logo) is closed. Social preview image: manual upload
([steps](../../design/marketing/github/README.md#social-preview-manual-step-owner)).
