# Decisions index

Index of architecture decision records and other approved decisions. ADR files live in
[`docs/architecture/decisions/`](../architecture/decisions/); the process is described in
[ADR-0001](../architecture/decisions/0001-record-architecture-decisions.md).

## Architecture decision records

| ADR | Title | Area | Status |
|---|---|---|---|
| [0001](../architecture/decisions/0001-record-architecture-decisions.md) | Record architecture decisions | Process | Accepted |
| [0002](../architecture/decisions/0002-flutter-ui-rust-core.md) | Flutter UI with an embedded Rust core | Architecture | Accepted |
| [0003](../architecture/decisions/0003-single-active-provider.md) | Single active provider; no federated search (permanent) | Product | Accepted |
| [0004](../architecture/decisions/0004-sqlite-rusqlite.md) | SQLite through rusqlite, owned by the Rust core | Data | Accepted |
| [0005](../architecture/decisions/0005-state-management-riverpod.md) | Riverpod for presentation state | Flutter | Accepted |
| [0006](../architecture/decisions/0006-navigation-go-router.md) | Navigation with go_router | Flutter | Accepted |
| [0007](../architecture/decisions/0007-repository-and-workspace-layout.md) | Repository and Cargo workspace layout | Architecture | Accepted |
| [0008](../architecture/decisions/0008-http-stack-reqwest-tokio.md) | HTTP stack: reqwest + rustls + tokio | Rust | Accepted |
| [0009](../architecture/decisions/0009-credential-storage.md) | Credential storage in Android Keystore-backed secure storage | Security | Accepted |
| [0010](../architecture/decisions/0010-branching-and-promotion.md) | Branching and automatic promotion | Release | Accepted |
| [0011](../architecture/decisions/0011-version-source-of-truth.md) | Version source of truth | Release | Accepted |
| [0012](../architecture/decisions/0012-automation-auth-github-app.md) | Automation authentication with a GitHub App | CI/CD | Accepted |
| [0013](../architecture/decisions/0013-project-mode-bootstrap.md) | Explicit project mode (bootstrap/app) | CI/CD | Accepted |
| [0014](../architecture/decisions/0014-color-engine-huegen-vendoring.md) | Colour engine: vendor a minimal Huegen slice | Rust | Superseded by 0021 |
| [0015](../architecture/decisions/0015-morph-expressive-distribution.md) | Morph Expressive from pub.dev | Flutter | Accepted |
| [0016](../architecture/decisions/0016-android-targets-and-toolchain.md) | Android targets, ABIs and toolchain | Android | Accepted |
| [0017](../architecture/decisions/0017-pagination-model.md) | Common pagination model | Architecture | Accepted |
| [0018](../architecture/decisions/0018-image-loading-and-thumbnail-cache.md) | Rust-owned image loading and thumbnail cache | Architecture | Accepted |
| [0019](../architecture/decisions/0019-repository-language-english.md) | Repository language English; owner reports Spanish | Process | Accepted |
| [0020](../architecture/decisions/0020-release-signing.md) | Release signing | Release | Accepted |
| [0021](../architecture/decisions/0021-independent-colour-engine.md) | Colour engine written in WallHub, independent of Huegen | Rust | Accepted |
| [0022](../architecture/decisions/0022-bridge-api-shape-v010.md) | Bridge API shape for v0.1.0 | Bridge | Accepted |
| [0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md) | Product-agnostic naming and feature-first Clean Architecture | Architecture | Accepted |

## Other approved decisions (session 01)

| Decision | Source |
|---|---|
| Product principles and exclusions are fixed as given by the owner | [`docs/product/vision.md`](../product/vision.md), [`docs/product/scope.md`](../product/scope.md) |
| Wallhaven is the default and first provider (v0.1.0) | [`docs/providers/wallhaven.md`](../providers/wallhaven.md) |
| Provider order: Alpha Coders v0.2.0, CalyxOS + NASA SVS v0.3.0, Wallpapers.com v0.4.0 (conditional), DeviantArt v0.5.0 (conditional) | [`docs/roadmap/overview.md`](../roadmap/overview.md) |
| Unsplash, Pexels, ArtStation, Apple excluded | [`docs/providers/excluded-providers.md`](../providers/excluded-providers.md) |
| `.agents/` is the canonical instruction set; `CLAUDE.md` only imports it | [`AGENTS.md`](../../AGENTS.md) |
| Logo: "Swatch Fan", round 03 / E / p3, master `design/brand/logos/symbol.svg` (immutable) | [brand-decision-record.md](../design/brand-decision-record.md) |
| Brand palette night/mint/azure/violet/lavender/spark; primary from violet/lavender, secondary azure, tertiary mint | [`design/README.md`](../../design/README.md) |
| UI colour: `MorphColorScheme` const constructor from HCT tonal roles (not `fromSeed`); dynamic colour off in v0.1.0; AMOLED future | [`design/system/tokens/README.md`](../../design/system/tokens/README.md) |
| Single type family: Plus Jakarta Sans (OFL 1.1) | [typography.md](../../design/brand/guidelines/typography.md) |
| Icons: Fluent System Icons via `fluent_icons_kit` (no second family) | [iconography](../../design/system/iconography/README.md) |
| Canonical design tokens: `design/system/tokens/wallhub.tokens.json` (DTCG); Dart mirrors it | [tokens README](../../design/system/tokens/README.md) |
| Android: adaptive icon only (minSdk 29, no legacy PNGs), Night background, monochrome layer; splash via `core-splashscreen`, no animation in v0.1.0 | [`design/android/README.md`](../../design/android/README.md) |
| Work branches squash-merge into `candidate`; promotion uses merge commits; no back-sync | [ADR-0010](../architecture/decisions/0010-branching-and-promotion.md) |
| No open-source licence; proprietary | [`README.md`](../../README.md) |
| `minSdk` 29; no `WRITE_EXTERNAL_STORAGE` ever (MediaStore/SAF only) — 2026-12-10 | [ADR-0016](../architecture/decisions/0016-android-targets-and-toolchain.md), [downloads](../architecture/downloads.md) |
| Permissions: `INTERNET` + `ACCESS_NETWORK_STATE` only — 2026-12-10 | [android-integration](../architecture/android-integration.md) |
| `allowBackup=false` in v0.1.0; data loss on uninstall/corruption accepted (R-17); library export is future work — 2026-12-10 | [risks](../roadmap/risks.md), [future](../roadmap/future.md) |
| TLS roots via `webpki-roots` (CDLA-Permissive-2.0 accepted by licence policy) — 2026-12-10 | [ADR-0008](../architecture/decisions/0008-http-stack-reqwest-tokio.md) |
| Wallhaven orientation is native (`portrait`/`landscape`/`1x1`, verified live); random seed generated by Rust or adopted from `meta.seed` — 2026-12-10 | [wallhaven](../providers/wallhaven.md), [ADR-0017](../architecture/decisions/0017-pagination-model.md) |
| Per-provider state limits: 5 sessions × 500 items, 30 min staleness hint (canonical) — 2026-12-10 | [provider-system](../architecture/provider-system.md#expiry-and-memory-limits) |
| applicationId `io.github.bruno0416.wallhub` adopted (OQ-001); review builds add `.review` and `-review` and are signed with the debug key, never presented as production — 2026-12-10 | [ADR-0020](../architecture/decisions/0020-release-signing.md), [`project.toml`](../../project.toml) |
| TLS: rustls with `aws-lc-rs` provider and `webpki-roots`, no platform verifier (OQ-013 closed) — 2026-12-10 | [ADR-0008](../architecture/decisions/0008-http-stack-reqwest-tokio.md) |
| Bridge v0.1.0: request/response feeds, download event stream, MediaStore commit handshake, FRB mirrors — 2026-12-10 | [ADR-0022](../architecture/decisions/0022-bridge-api-shape-v010.md) |
| Colour engine written in WallHub; Huegen not used — 2026-12-10 | [ADR-0021](../architecture/decisions/0021-independent-colour-engine.md) |
| Product name only in `[product] name`, brand assets and docs; no product-named identifiers; feature-first domain/data/presentation; layer checker — 2026-12-10 | [ADR-0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md) |
