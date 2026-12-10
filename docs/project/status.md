# Project status

Real state of the repository. Updated at the end of every phase. Statuses: **PASS** (verified
by real execution), **FAIL**, **BLOCKED** (needs a specific external element), **NOT APPLICABLE**
(not relevant at this stage), **IN PROGRESS**, **NOT STARTED**.

- **Stage:** v0.1.0 MVP implemented (session 02), awaiting owner review. Project mode: `app`
  ([`project.toml`](../../project.toml)).
- **Application code:** Rust `engine` + `engine_bridge` crates, Flutter app in `app/`
  ([ADR-0022](../architecture/decisions/0022-bridge-api-shape-v010.md),
  [ADR-0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md)).
- **Releases:** none. No tags. A review APK (`0.1.0-review`, debug-key signed, package suffix
  `.review`) exists only as a local, uncommitted deliverable for the owner.
- **Brand identity:** final ([brand](../design/brand.md)); design foundations in [`design/`](../../design/README.md).
- **Last updated:** branch `feat/app-foundation` (PR #12 into `candidate`).

## Session 02 (v0.1.0 MVP)

| Area | Status | Evidence |
|---|---|---|
| Rust engine (storage, Wallhaven, pagination, downloads, cache, colours, fit) | PASS | `run_checks.sh rust`: fmt, clippy `-D warnings`, 124 tests, FRB codegen check |
| Flutter app (Explore, Search, Colours, Details, Library, Settings, Provider settings, About; en/es) | PASS | `run_checks.sh flutter`: format, analyze `--fatal-infos`, 238 tests |
| Architecture (product-agnostic naming, layers, no feature cycles) | PASS | `scripts/validation/check_architecture.py` in the infra gate |
| Infra checks | PASS | `run_infra_checks.sh`: 12 checks, 302 Python tests |
| Android lint | PASS | `run_checks.sh android-lint` (release configuration) |
| Review APK | PASS | `verify_apk.py`: `io.github.bruno0416.wallhub.review`, `0.1.0-review`, ABIs arm64-v8a + x86_64, minSdk 29, debug certificate (not distributable) |
| Emulator E2E (API 37, x86_64, live Wallhaven, bounded) | PASS with notes | E01–E13 in the owner report; E08 (cancel) and E13 (cache security) verified by automated tests and audit, not by hand on the device |
| Pre-release audit | PASS | No P0/P1; P2 fixed; accepted items in [roadmap v0.1.0](../roadmap/v0.1.0.md#known-limitations-pre-release-audit) |
| Release `v0.1.0`, tag, promotion to `main` | NOT STARTED | Waits for owner review; production signing key (OQ-003) and automation app (OQ-002) still open |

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
| #11 final identity and design system | `candidate` | squash | `5dad557` |
| #12 v0.1.0 MVP | `candidate` | open, awaiting owner review | — |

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
