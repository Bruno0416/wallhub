# Quality gates

Which checks run in which project mode and what each result means. Mechanism:
[`docs/release/ci-cd.md`](../release/ci-cd.md); mode rules:
[ADR-0013](../architecture/decisions/0013-project-mode-bootstrap.md). Result vocabulary (also used in
every job summary): **PASS**, **FAIL**, **BLOCKED** (could not run: missing tool/secret, never counts as
PASS), **NOT APPLICABLE** (declared by the mode resolver, never inferred).

Local reproduction of these gates: `scripts/ci/preflight.sh` (quick) and `scripts/ci/preflight.sh full` (before pushing a candidate); see [local-validation.md](../release/local-validation.md).

## Required checks

| Check name | Branch | Defined in | Passes when |
|---|---|---|---|
| `Candidate gate` | `candidate` (PRs; pushes reuse the validated PR result) | `ci.yml` | every dependency `success`, or `skipped` and declared NOT APPLICABLE by the resolver (smoke additionally on PR events) |
| `Promotion gate` | `main` (promotion PR) | `promotion.yml` | `Promotion policy`, `Promotion project mode`, `Promotion infrastructure checks` all `success` |

Leaf jobs are never required checks.

## Matrix by mode

| Check | `bootstrap` | `app` | Script / tool |
|---|---|---|---|
| Project mode + invariants | PASS/FAIL | PASS/FAIL | `resolve_mode.py` |
| `app -> bootstrap` regression | FAIL if detected | n/a | `resolve_mode.py --base-ref` |
| actionlint | PASS/FAIL | PASS/FAIL | actionlint 1.7.12 |
| ShellCheck | PASS/FAIL | PASS/FAIL | ShellCheck 0.12.0 |
| Workflow policy (pins, permissions, timeouts, injection, gates) | PASS/FAIL | PASS/FAIL | `check_workflows.py` |
| Docs links, anchors, reachability, Mermaid fences | PASS/FAIL (Mermaid render NOT APPLICABLE without `mmdc`) | same | `check_docs.py` |
| Agent files reachable, `CLAUDE.md` pointer-only | PASS/FAIL | same | `check_agents.py` |
| Roadmap versions and requirement ids | PASS/FAIL | same | `check_roadmap.py` |
| Design assets (SVG/PNG) | NOT APPLICABLE when `design/` has none | same | `check_design_assets.py` |
| Secret scan | PASS/FAIL | same | `check_secrets.py` |
| CI/release script unit tests | PASS/FAIL | same | `scripts/tests` |
| Kotlin: library submodule pins, Gradle unit tests (app + the two included libraries) | NOT APPLICABLE | **required** | `run_checks.sh kotlin` |
| Libraries: submodule pins, Fluent icon generator drift from the pinned submodule | NOT APPLICABLE | **required** | `run_checks.sh libraries` |
| Rust fmt, clippy `-D warnings`, test `--locked` (JNI contract fixtures drift is a test) | NOT APPLICABLE | **required** | `run_checks.sh rust` |
| Android lint (Gradle `:app:lintRelease`; libraries are linted in their own repositories) | NOT APPLICABLE | **required** | `run_checks.sh android-lint` |
| Package: build, `apksigner`, pin, debug-cert reject, versions, ABIs (`arm64-v8a`, `x86_64`), 16 KB (static: `zipalign -P 16` + ELF `PT_LOAD` alignment) | NOT APPLICABLE | **required** (unsigned on PRs, signed on push) | `build-apk`, `verify_apk.py` |
| Emulator smoke (x86_64 image, API 35) | NOT APPLICABLE | **required on push**; NOT APPLICABLE on PRs | `smoke_run.sh` |
| Promotion policy | n/a | n/a | `promotion.py verify` (promotion PR only) |
| Release decision/publication | "no release" (success) | when version newer + changelog | `publish_release.py` |

In `app` mode a skipped Kotlin/Rust/Android job **fails** the gate; this is what stops a deleted
`android/` Gradle project or the `project.toml` version from turning checks silently off (it makes the resolver fail instead).

## Current state (this repository, bootstrap mode)

| Item | State |
|---|---|
| Infra checks (actionlint, ShellCheck, validators, tests) | runnable and enforced |
| Kotlin / Rust / Android checks, package, smoke, signed release | scaffolded, reachable only in app mode: **BLOCKED until v0.1.0** (no app yet; not claimed as tested) |
| `publish_release.py` / `promotion.py` real GitHub client | unit-tested against fakes only; first live run is the rehearsal in [release-recovery.md](../release/release-recovery.md#rehearsal) |
| Mermaid rendering | NOT APPLICABLE locally (no `mmdc`) |
| Required-check wiring in rulesets | applied after the first `Candidate gate`/`Promotion gate` run ([github-setup.md](../release/github-setup.md#3-rulesets-api)) |

## Local reproduction

`bash scripts/ci/run_infra_checks.sh` reproduces the `infra-checks` job. Environment details:
[development-environment.md](development-environment.md).

## Related

[testing-strategy.md](testing-strategy.md) · [`.agents/rules/testing.md`](../../.agents/rules/testing.md)
