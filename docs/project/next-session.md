# Next session handoff

Purpose: let the next session start `v0.1.0` implementation without prior conversation context.
Finalized at the end of session 01. The next session implements `v0.1.0`.

## Repository state

- Default branch `main`; integration branch `candidate`. Work branches → PR into `candidate`.
- Project mode: `bootstrap` ([`project.toml`](../../project.toml)). No application code exists.
- Reference commit: see [status.md](status.md) (updated per phase).

## Mandatory reading (in order)

1. [`AGENTS.md`](../../AGENTS.md) and [`.agents/README.md`](../../.agents/README.md)
2. [status.md](status.md), [open-questions.md](open-questions.md), [decisions.md](decisions.md)
3. [roadmap/v0.1.0.md](../roadmap/v0.1.0.md) — scope, phases M0–M9, "MVP functional" definition
4. [architecture/overview.md](../architecture/overview.md), then
   [repository-layout](../architecture/repository-layout.md),
   [module-boundaries](../architecture/module-boundaries.md),
   [flutter-rust-bridge](../architecture/flutter-rust-bridge.md),
   [provider-system](../architecture/provider-system.md),
   [pagination](../architecture/pagination.md)
5. [providers/wallhaven.md](../providers/wallhaven.md), [data/schema.md](../data/schema.md)
6. [design/brand.md](../design/brand.md), [`design/README.md`](../../design/README.md) and
   [`.agents/rules/design-system.md`](../../.agents/rules/design-system.md): the identity is final;
   take colours, type, icons, launcher icon and splash from `design/`, never invent them
7. [engineering/testing-strategy.md](../engineering/testing-strategy.md),
   [engineering/quality-gates.md](../engineering/quality-gates.md),
   [release/ci-cd.md](../release/ci-cd.md)

## First steps for v0.1.0 (M0)

1. Resolve OQ-001 (`applicationId`) with the owner — irreversible after the first release.
2. Spikes (OQ-013, OQ-014): Morph Expressive + `go_router` + `flutter_localizations` shell, and
   `reqwest`/rustls crypto provider cross-compiling for Android via cargokit.
3. Create `app/` and `rust/` per [ADR-0007](../architecture/decisions/0007-repository-and-workspace-layout.md),
   switch `project.toml` to `mode = "app"` in the same PR (CI then requires all app components;
   see [ADR-0013](../architecture/decisions/0013-project-mode-bootstrap.md)).
4. Apply the identity in M0 (see [roadmap M0](../roadmap/v0.1.0.md#m0-app-skeleton-and-ci-app-mode)):
   adaptive icon from `design/android/adaptive-icon/`, splash colours from the tokens, Plus Jakarta
   Sans from `design/system/typography/fonts/`, `MorphColorScheme` from
   `design/system/tokens/wallhub.tokens.json` plus a test that keeps Dart and JSON equal.

## Blockers and owner actions

Listed in [open-questions.md](open-questions.md): automation GitHub App (OQ-002), production
signing key (OQ-003). Optional: upload the social preview
(`design/marketing/github/social-preview.png`, manual step in GitHub settings).
