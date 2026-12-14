# 0013. Project mode (`bootstrap` / `app`) is declared in `project.toml`

- **Status:** Accepted; amended by [ADR-0026](0026-native-android-frontend.md) (in `app` mode the mandatory directories are `android/` and `rust/` per `project.toml` `[paths]`; the Flutter `app/` and `pubspec.yaml` rows below are history)
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0010](0010-branching-and-promotion.md), [ADR-0011](0011-version-source-of-truth.md), [`ci-cd.md`](../../release/ci-cd.md), [`quality-gates.md`](../../engineering/quality-gates.md)

## Context

The repository starts with documentation, governance and CI only; the Flutter app and Rust
workspace arrive in v0.1.0. CI must be green and meaningful before and after that. Prism Mobile
showed the failure mode of inferring state from files: a deleted or misplaced file silently turns a
check into "skipped" and the gate stays green.

## Decision

`project.toml` declares `[project] mode = "bootstrap" | "app"`. Mode is **never inferred** from
missing files. `scripts/ci/resolve_mode.py` validates invariants:

| Mode | Invariants (violation = FAIL) |
|---|---|
| `bootstrap` | `app/` and `rust/` must not exist ("switch mode explicitly"). Flutter, Rust, Android, release are NOT APPLICABLE. |
| `app` | `app/pubspec.yaml` with `version: X.Y.Z+N`, `rust/Cargo.toml`, `rust/Cargo.lock`, `app/test/**/*_test.dart`, Rust tests. All checks, package, smoke and release are REQUIRED. |
| any | `app -> bootstrap` relative to `main`, the PR base or (on push) the previous branch tip is rejected. A change to `[paths]` while the base is in `app` mode is rejected ("paths changed; requires ADR/explicit override"); in `bootstrap` and on the bootstrap -> app transition it is allowed. |

The comparison is fail-closed: a base ref, or a `project.toml` at that ref, that cannot be read fails the
mode check. `--allow-missing-base` exists only for the very first introduction of `project.toml`; CI
does not pass it.

The `Candidate gate` treats a skipped job as a pass only when the resolver declared it
`not_applicable`; in app mode a skipped job fails the gate. Release preparation and release
publication are impossible in bootstrap mode.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Path filters / "if app/ exists" | Deleting files would silently disable checks. |
| Separate workflows per stage | Required check names would change at the transition. |
| Empty app skeleton from day one | Pretends the product exists; pointless build minutes. |

## Consequences

- Positive: one stable set of workflows and required check names across the whole project life.
- Negative / costs: switching to `app` is a deliberate PR (`project.toml`) that must land with the
  app and Rust workspace in the same change.
- Follow-ups: v0.1.0 work package "app skeleton" flips the mode.
