# WallHub documentation

Entry point for all project documentation. Every document is reachable from this index.
Agents: start with [`AGENTS.md`](../AGENTS.md); this index tells you where facts live.
Current state of the repository: [project/status.md](project/status.md).

## Project

| Document | Purpose |
|---|---|
| [project/status.md](project/status.md) | Real state per phase (PASS/FAIL/BLOCKED/NOT APPLICABLE) |
| [project/next-session.md](project/next-session.md) | Handoff for the next session |
| [project/decisions.md](project/decisions.md) | Index of ADRs and approved decisions |
| [project/open-questions.md](project/open-questions.md) | Pending owner decisions and verifications |
| [project/session-04-native-migration.md](project/session-04-native-migration.md) | Native Android (Kotlin/Compose + Rust JNI) migration: contracts and progress |
| [project/session-05-v0.2.0.md](project/session-05-v0.2.0.md) | v0.2.0: second provider, UX refinement and stability: contracts, team scopes, issue matrix and evidence |
| [project/session-05.2-viewer-navigation.md](project/session-05.2-viewer-navigation.md) | v0.2.0: proportional predictive back, single image surface, horizontal pager and sequences |
| [project/session-06-v0.3.0.md](project/session-06-v0.3.0.md) | v0.3.0: curated catalogues, colour intelligence, evidence |
| [project/session-07-v0.4.0.md](project/session-07-v0.4.0.md) | v0.4.0: three providers, licence gate, CalyxOS retirement, filled-first icons, QA evidence |
| [project/parity-matrix.md](project/parity-matrix.md) | Flutter to native feature parity matrix |
| [project/flutter-removal-plan.md](project/flutter-removal-plan.md) | Exact deletion list and post-deletion validation for the Flutter app |

## Product

| Document | Purpose |
|---|---|
| [product/vision.md](product/vision.md) | Vision and the 17 product principles |
| [product/scope.md](product/scope.md) | In-scope areas, permanent exclusions, allowed Android integration |
| [product/requirements.md](product/requirements.md) | Functional requirements (`FR-*`) |
| [product/non-functional-requirements.md](product/non-functional-requirements.md) | Non-functional requirements (`NFR-*`) |
| [product/user-stories.md](product/user-stories.md) | Stories, use cases and acceptance criteria |
| [product/user-flows.md](product/user-flows.md) | User flows and navigation model |
| [product/traceability.md](product/traceability.md) | Requirements ↔ stories ↔ versions ↔ tests |
| [product/glossary.md](product/glossary.md) | Terms |

## Roadmap

| Document | Purpose |
|---|---|
| [roadmap/overview.md](roadmap/overview.md) | Versions and sequencing |
| [roadmap/session-01-foundation.md](roadmap/session-01-foundation.md) | This foundation session |
| [roadmap/v0.1.0.md](roadmap/v0.1.0.md) | MVP with Wallhaven, phases M0–M9 |
| [roadmap/v0.2.0.md](roadmap/v0.2.0.md) | Alpha Coders |
| [roadmap/v0.3.0.md](roadmap/v0.3.0.md) | CalyxOS, NASA SVS, colour intelligence |
| [roadmap/v0.4.0.md](roadmap/v0.4.0.md) | Wallpapers.com, ArtPexels, NexWall; CalyxOS retired; download authorisation |
| [roadmap/v0.5.0.md](roadmap/v0.5.0.md) | DeviantArt (conditional) |
| [roadmap/future.md](roadmap/future.md) | Non-committal ideas |
| [roadmap/dependencies.md](roadmap/dependencies.md) | Cross-version dependencies |
| [roadmap/risks.md](roadmap/risks.md) | Risks and blocking decisions |

## Architecture

| Document | Purpose |
|---|---|
| [architecture/overview.md](architecture/overview.md) | Software architecture document (start here) |
| [architecture/system-context.md](architecture/system-context.md) | System context |
| [architecture/module-boundaries.md](architecture/module-boundaries.md) | Modules, features, allowed dependencies |
| [architecture/repository-layout.md](architecture/repository-layout.md) | Directory layout |
| [architecture/rust-core.md](architecture/rust-core.md) | Rust core design |
| [architecture/android-app.md](architecture/android-app.md) | Native Android app: layers, data flow, navigation, downloads commit |
| [architecture/state-management.md](architecture/state-management.md) | Presentation state (ViewModel, StateFlow, paging) |
| [architecture/provider-system.md](architecture/provider-system.md) | Provider contract and capabilities |
| [architecture/pagination.md](architecture/pagination.md) | Pagination model and edge cases |
| [architecture/networking.md](architecture/networking.md) | HTTP, rate limiting, TLS |
| [architecture/cache.md](architecture/cache.md) | Caches and invalidation |
| [architecture/downloads.md](architecture/downloads.md) | Download engine and Android storage |
| [architecture/local-library.md](architecture/local-library.md) | Favorites, folders, history |
| [architecture/error-handling.md](architecture/error-handling.md) | Error model |
| [architecture/concurrency.md](architecture/concurrency.md) | Runtime, cancellation, locks |
| [architecture/performance.md](architecture/performance.md) | Performance budgets |
| [architecture/security.md](architecture/security.md) | Threat model |
| [architecture/color-engine.md](architecture/color-engine.md) | Colour engine |
| [architecture/android-integration.md](architecture/android-integration.md) | Android platform integration |
| [architecture/android-platform.md](architecture/android-platform.md) | Native Android platform adapters |
| [architecture/rust-integration.md](architecture/rust-integration.md) | Kotlin to Rust JNI bridge: contract, methods, threading |
| [architecture/dependency-strategy.md](architecture/dependency-strategy.md) | Dependency policy |
| [architecture/library-integration.md](architecture/library-integration.md) | Extracted Kotlin libraries (Fluent Icons, motion): pinned submodules, `includeBuild`, updates |
| [architecture/decisions/](project/decisions.md) | ADRs — indexed in [project/decisions.md](project/decisions.md); template: [decisions/template.md](architecture/decisions/template.md); native frontend: [ADR-0026](architecture/decisions/0026-native-android-frontend.md), bridge: [ADR-0024](architecture/decisions/0024-kotlin-rust-jni-bridge.md), extracted libraries: [ADR-0028](architecture/decisions/0028-extracted-kotlin-libraries.md) |

## Data

| Document | Purpose |
|---|---|
| [data/data-model.md](data/data-model.md) | Conceptual model and ER diagram |
| [data/schema.md](data/schema.md) | Logical schema and indexes |
| [data/migrations.md](data/migrations.md) | Migration strategy |
| [data/retention.md](data/retention.md) | Retention and cleanup |
| [data/integrity.md](data/integrity.md) | Transactions, crash recovery, integrity |

## Providers

| Document | Purpose |
|---|---|
| [providers/overview.md](providers/overview.md) | Provider strategy and status |
| [providers/capabilities.md](providers/capabilities.md) | Capability matrix |
| [providers/integration-guide.md](providers/integration-guide.md) | How to add a provider |
| [providers/wallhaven.md](providers/wallhaven.md) | Wallhaven (v0.1.0) |
| [providers/alpha-coders.md](providers/alpha-coders.md) | Alpha Coders (v0.2.0) |
| [providers/calyxos.md](providers/calyxos.md) | CalyxOS (v0.3.0, retired in v0.4.0) |
| [providers/nasa-svs.md](providers/nasa-svs.md) | NASA SVS (v0.3.0, retired in v0.5.0) |
| [providers/wallpapers-com.md](providers/wallpapers-com.md) | Wallpapers.com (v0.4.0, retired in v0.5.0) |
| [providers/artpexels.md](providers/artpexels.md) | ArtPexels (v0.4.0, retired in v0.5.0) |
| [providers/nexwall.md](providers/nexwall.md) | NexWall (v0.4.0, retired in v0.5.0; saved items without images) |
| [providers/license-audit.md](providers/license-audit.md) | Licence and access gate per provider (v0.4.0) |
| [providers/deviantart.md](providers/deviantart.md) | DeviantArt (v0.5.0 priority, conditional) |
| [providers/alternatives.md](providers/alternatives.md) | Candidates under evaluation |
| [providers/excluded-providers.md](providers/excluded-providers.md) | Excluded providers and why |

## Design

| Document | Purpose |
|---|---|
| [design/principles.md](design/principles.md) | Design principles |
| [design/information-architecture.md](design/information-architecture.md) | Information architecture |
| [design/screen-inventory.md](design/screen-inventory.md) | Screens and states |
| [design/interactions.md](design/interactions.md) | Interactions |
| [design/responsive-layout.md](design/responsive-layout.md) | Layout across window sizes |
| [design/accessibility.md](design/accessibility.md) | Accessibility |
| [design/localization.md](design/localization.md) | Localization |
| [design/design-system.md](design/design-system.md) | Design system layers (Material 3 Expressive) |
| [design/morph-usage.md](design/morph-usage.md) | Morph Expressive lookup (historical, Flutter era) |
| [design/android-design-system.md](design/android-design-system.md) | Native Material 3 Expressive design system |
| [libraries/fluent-icons.md](libraries/fluent-icons.md) | Fluent Icons library (extracted; pointer to its repository) |
| [libraries/motion.md](libraries/motion.md) | Motion library (extracted; pointer to its repository) |
| [design/brand.md](design/brand.md) | Brand identity (final): entry point to `design/` |
| [design/brand-decision-record.md](design/brand-decision-record.md) | How the logo was chosen (rounds, commits, reasons) |

## Engineering

| Document | Purpose |
|---|---|
| [engineering/development-environment.md](engineering/development-environment.md) | Local tools vs CI versions |
| [engineering/build-and-test.md](engineering/build-and-test.md) | Building, testing and validating the native Android app locally |
| [engineering/coding-standards.md](engineering/coding-standards.md) | Coding standards |
| [engineering/dependencies.md](engineering/dependencies.md) | Approved dependency registry |
| [engineering/testing-strategy.md](engineering/testing-strategy.md) | Testing strategy |
| [engineering/quality-gates.md](engineering/quality-gates.md) | Checks per project mode |
| [engineering/observability.md](engineering/observability.md) | Logging and diagnostics |
| [engineering/troubleshooting.md](engineering/troubleshooting.md) | Known pitfalls |
| [engineering/disk-maintenance.md](engineering/disk-maintenance.md) | Safe cleanup of build outputs and prevention |

## Release

| Document | Purpose |
|---|---|
| [release/branching.md](release/branching.md) | Branches and promotion |
| [release/versioning.md](release/versioning.md) | SemVer, versionCode, changelog |
| [release/ci-cd.md](release/ci-cd.md) | Workflows and gates |
| [release/release-process.md](release/release-process.md) | Release process |
| [release/release-recovery.md](release/release-recovery.md) | Recovery scenarios |
| [release/android-signing.md](release/android-signing.md) | Signing key lifecycle |
| [release/secrets.md](release/secrets.md) | Secrets, variables, environments |
| [release/github-setup.md](release/github-setup.md) | External GitHub configuration for the owner |
| [distribution/store-readiness.md](distribution/store-readiness.md) | Store research, Android developer verification, listing draft |
| [legal/privacy-policy.md](legal/privacy-policy.md) | Privacy policy shown in About, with the code it was checked against |

## Assets

The screenshots in the root [README](../README.md) are the store set in
[`design/marketing/store/`](../design/marketing/store/README.md); the photographs inside them are CC0
and credited in [`image-credits.json`](../design/marketing/store/image-credits.json).
