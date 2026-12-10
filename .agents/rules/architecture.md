# Architecture rules

Reference: [`docs/architecture/overview.md`](../../docs/architecture/overview.md),
[`docs/architecture/module-boundaries.md`](../../docs/architecture/module-boundaries.md),
[`docs/architecture/repository-layout.md`](../../docs/architecture/repository-layout.md).

## Layers and responsibilities

```mermaid
flowchart TD
    UI["Flutter widgets (Morph Expressive)"] --> State["Presentation state (Dart)"]
    State --> DDomain["Dart domain: repository contracts"]
    DData["Dart data: bridge adapters"] --> DDomain
    Root["Composition root (app/bootstrap)"] --> DData
    DData --> Bridge["FRB generated API"]
    Bridge --> Api["engine_bridge (thin Rust API)"]
    Api --> Core["engine application services"]
    Core --> Domain["Domain types and rules"]
    Core --> Infra["Infrastructure: HTTP, SQLite, filesystem, image decoding"]
```

| Layer | Owns | Must not |
|---|---|---|
| Widgets | Layout, rendering, gestures, animation, semantics | Business rules, I/O, provider names in generic widgets |
| Presentation state (`features/*/presentation/state`) | Screen state, user intent → repository calls | Call bridge functions, parse JSON, open DB, build provider URLs |
| Dart domain (`features/*/domain`) | Repository contracts, pure rules; entities = generated bridge data types | Flutter/UI imports, bridge functions, data/presentation code |
| Dart data (`features/*/data`) | Contract implementations over the bridge or platform channels | Presentation code |
| `engine_bridge` | FRB-exposed functions/types, conversion to/from core types, error mapping | Business logic |
| `engine` | Providers, query building, normalization, pagination, cache, library, downloads, colour engine | Depend on Flutter or FRB types |

Dependency direction is strictly downward. Domain types never import infrastructure.

## Boundaries that must hold

1. **SQLite**: only `engine::data::storage` executes SQL. Other core modules call storage
   functions/repositories; Dart never touches the database file.
2. **HTTP**: one shared HTTP client in Rust (`engine::infrastructure::net`). Providers receive it; they never
   build their own. Flutter makes no HTTP requests to providers. (Image bytes for thumbnails are
   fetched by Rust into a disk cache per
   [ADR-0018](../../docs/architecture/decisions/0018-image-loading-and-thumbnail-cache.md).)
3. **Providers**: each provider is a module implementing the provider contract. Provider-specific
   code lives only there (Rust) and, if needed, in a provider-specific UI folder that generic
   widgets do not import.
4. **Contracts**: types crossing the bridge are defined once in Rust and generated for Dart.
5. **Persistence vs secrets**: secrets never enter SQLite (see `security.md`).

## Forbidden patterns

- Business logic in widgets or `build()` methods.
- SQLite access from more than one module, or from Dart.
- A Dart HTTP client per provider; Dart models mirroring provider JSON.
- Hand-written Dart duplicates of bridge DTOs.
- UI coupled to external JSON field names.
- Provider `if/switch` inside generic components (`if (provider == 'wallhaven')` in a grid tile).
- Files mixing unrelated responsibilities. Soft limits: ~400 lines per Dart file, ~500 per Rust
  module file; split by responsibility, not by line count alone.
- Global mutable state without ownership (Dart top-level mutable variables, Rust `static mut`,
  ad-hoc singletons). Use Riverpod providers / explicit Rust state objects.
- Premature abstraction: interfaces with a single implementation and no planned second one,
  "manager/helper/util" grab-bags, generic repositories over every table. Exception by design
  (ADR-0023): Dart feature repository contracts, which always have a bridge implementation and a
  test double.
- The product name as a technical prefix or suffix anywhere in code, files, crates or generated
  output (ADR-0023). Use `Product.name` for visible text.
- Imports from a feature's `presentation` into another feature's `data`; bridge functions or
  platform channels in `presentation` or `shared/widgets`; cycles between features.
- `core/`, `shared/` or `utils/` used as a dump for files that are hard to classify. `shared/`
  holds only components reused by several features.
- Abandoned or unnecessary dependencies.
- CPU-heavy work on the UI isolate.
- Federated search or any cross-provider result merging (ADR-0003, permanent).

## Product-agnostic naming and layers (ADR-0023)

- Names describe responsibility (`AppTheme`, `ColorTokens`, `FeedRepository`, crate `engine`). Do
  not blindly replace a prefix with `App`; avoid clashes with Flutter names (`Durations`, `Icons`).
- Visible identity: `project.toml` `[product] name` → Gradle (`@string/app_name`, gallery folder)
  and `Product.name` (Dart, parity test). ARB strings take a `{product}` placeholder.
- Persistent technical ids are independent of the product name: applicationId, keystore,
  secure-storage keys, database file, GitHub App variable names.
- Flutter tree: `app/lib/{app/{bootstrap,config,navigation,theme}, core/{bridge,errors,display,images},
  features/<f>/{domain,data,presentation/{screens,widgets,state}}, shared/{widgets,formatting}, l10n}`.
  Create only the sub-folders a feature needs.
- Rust tree: `engine/src/{domain,application,data,infrastructure}` + `runtime.rs` (composition
  root); `engine_bridge/src/api` only exposes operations and maps errors.
- Enforced by `scripts/validation/check_architecture.py` (infra checks and Flutter CI scope). Its
  allowlist is small and every entry states its reason; extend it only for brand, docs,
  distribution or persistent identifiers.

## Proportionality

WallHub is a single-user, on-device app. Do not introduce DI frameworks, event buses, CQRS,
plugin loaders, micro-crates per feature, or server-style layering. Two Rust crates (`engine` +
`engine_bridge`) and feature-first Flutter folders are the baseline; more requires an ADR.

## Changing architecture

Follow [`workflows/architecture-change.md`](../workflows/architecture-change.md): write or update
an ADR first, then code.
