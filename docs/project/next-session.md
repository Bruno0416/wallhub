# Next session handoff

Purpose: let the next session continue `v0.1.0` without prior conversation context.
Finalized at the end of session 02.

## Repository state

- Default branch `main`; integration branch `candidate`. Work branches → PR into `candidate`.
- Project mode: `app`. The MVP lives on `feat/app-foundation` (PR #12 into `candidate`).
- Status and evidence: [status.md](status.md).

## Mandatory reading (in order)

1. [`AGENTS.md`](../../AGENTS.md) and [`.agents/README.md`](../../.agents/README.md)
2. [status.md](status.md), [open-questions.md](open-questions.md), [decisions.md](decisions.md)
3. [roadmap/v0.1.0.md](../roadmap/v0.1.0.md), including the accepted audit limitations
4. [ADR-0022](../architecture/decisions/0022-bridge-api-shape-v010.md) (bridge API) and
   [ADR-0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md)
   (naming, Clean Architecture); [flutter-application.md](../architecture/flutter-application.md)
   and [rust-core.md](../architecture/rust-core.md) for the current layout

## Waiting on the owner

1. Review the `0.1.0-review` APK and screenshots (local deliverable, not in Git).
2. Confirm OQ-001 (`applicationId` `io.github.bruno0416.wallhub`) before the first release.
3. OQ-002 automation GitHub App and OQ-003 production signing key, needed to publish `v0.1.0`.

## Next steps after the review

1. Apply review feedback on `feat/app-foundation`, merge PR #12 into `candidate` when CI is green.
2. Release preparation per [release workflow](../../.agents/workflows/release.md): changelog,
   signed build, promotion. Do not tag or publish before the owner approves.
3. Follow-ups from the audit (D-02 residual, D-04, D-05, D-07, D-08) and the P3 UI notes in the
   session 02 report (collection-name field focus, truncated Paste action in the API key field).
