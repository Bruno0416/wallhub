# 0023. Product-agnostic naming and feature-first Clean Architecture

- **Status:** Accepted; the Flutter/Dart tree it describes is replaced by the Kotlin tree of [ADR-0026](0026-native-android-frontend.md) (same principles: product-agnostic names, feature-first domain/data/presentation, layer checker).
- **Date:** 2026-12-10
- **Deciders:** owner
- **Amends:** [ADR-0007](0007-repository-and-workspace-layout.md) (crate and folder names),
  [ADR-0022](0022-bridge-api-shape-v010.md) (Dart output path)
- **Related:** [module-boundaries](../module-boundaries.md), [android-app](../android-app.md),
  [`.agents/rules/architecture.md`](../../../.agents/rules/architecture.md)

## Context

The commercial name was used as a technical prefix (`wallhub_core`, `WallhubTheme`,
`wallhub_tokens.g.dart`, `package:wallhub`). A rename of the product would then force a refactor
of crates, packages, classes and files. The Flutter code also needed an explicit split between
contracts, adapters and UI so that widgets never reach the bridge directly.

## Decision

### Naming

1. No internal identifier (file, directory, class, function, provider, constant, crate, module,
   package, generated symbol, script variable) contains the product name. Names describe
   responsibility (`AppTheme`, `ColorTokens`, `FeedRepository`, crate `engine`).
2. The commercial identity has one source: `project.toml` `[product] name`. Gradle reads it for
   the launcher label (`@string/app_name`) and the gallery folder (`Pictures/<name>`); Dart
   declares `Product.name` in `app/lib/app/config/product.dart`, checked against `project.toml` by
   a test. ARB strings that need the name take a `{product}` placeholder.
3. Stable technical identifiers stay independent of the product name and are never renamed with
   it: `applicationId` (`project.toml` `[android] application_id`), the release keystore file,
   GitHub App variable/secret names, secure-storage keys (`credential.<provider>`), the database
   file (`library.db`). The distribution slug (`[project] name`) names artifacts
   (`<slug>-<version>.apk`) and the release manifest.
4. Renames applied in v0.1.0: crates `engine` and `engine_bridge` (native library
   `libengine_bridge.so`); Dart package `app`; FRB output `app/lib/core/bridge/generated/`;
   plugin `rust_bridge`; Android namespace `io.github.bruno0416.app`; platform channel
   `media_store`; design-system classes per `docs/design/morph-usage.md`.

### Clean Architecture (Flutter)

5. `app/lib/` = `app/` (bootstrap/composition root, config, navigation, theme), `core/` (bridge
   bootstrap and generated code, errors, display, images), `features/<feature>/{domain,data,presentation}`,
   `shared/` (only genuinely reused widgets/formatting), `l10n/`.
6. `domain`: repository contracts and pure rules. Entities are the plain data types generated
   from the Rust domain (`core/bridge/generated/api/mirror.dart`); they are not duplicated in Dart.
   No Flutter, UI packages or bridge functions.
7. `data`: implements the contracts over the generated bridge functions or platform channels.
8. `presentation`: `screens/`, `widgets/`, `state/` (Riverpod notifiers and providers), plus
   `sheets/`/`dialogs/` when real. Never calls bridge functions or platform channels.
9. Repository providers are declared in the feature's `presentation/state` and default to
   `UnimplementedError`; `app/bootstrap/dependencies.dart` binds the bridge implementations
   (`appDependencies()`), tests bind fakes. Contracts have two implementations by construction
   (bridge and test double), which is the justification against the "single implementation"
   anti-pattern.
10. No dependency cycles between features. Cross-feature use goes through another feature's
    domain contract or `presentation/state` providers.

### Clean Architecture (Rust)

11. `engine/src/` = `domain` (model, errors, colour and fit rules, provider port) ←
    `application` (library, downloads, feeds) ← `data` (providers, SQLite storage) and
    `infrastructure` (HTTP client, image cache); `runtime` is the composition root. The domain
    uses no I/O crate. SQLite stays behind `data::storage`; no trait is added over it while it
    has a single implementation and tests run against real temporary databases.
12. `engine` never depends on FRB; `engine_bridge` only exposes operations and maps errors.

### Enforcement

13. `scripts/validation/check_architecture.py` (stdlib only) checks naming with a small,
    justified allowlist, Dart layer imports, feature cycles and the Rust domain. It runs in the
    infra checks and in the Flutter CI scope.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Keep the prefix, rename later | A product rename would become an architecture refactor |
| Generate Dart/Android identity from a template | One value; a test plus a Gradle read is enough |
| Separate Dart entity classes + mappers | Duplicates the Rust domain the bridge already generates |
| Traits over SQLite repositories | One implementation; integration tests use real SQLite |

## Consequences

- Positive: renaming the product touches `[product] name`, brand assets and docs only; widgets
  are testable with plain fakes; layer rules are machine-checked.
- Negative: one more indirection per bridge call; a larger import surface per feature.
- Follow-ups: none for v0.1.0.
