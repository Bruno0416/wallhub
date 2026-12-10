# Architecture rules

Reference: [`docs/architecture/overview.md`](../../docs/architecture/overview.md),
[`docs/architecture/module-boundaries.md`](../../docs/architecture/module-boundaries.md),
[`docs/architecture/repository-layout.md`](../../docs/architecture/repository-layout.md).

## Layers and responsibilities

```mermaid
flowchart TD
    UI["Flutter widgets (Morph Expressive)"] --> State["Presentation state (Dart)"]
    State --> Bridge["FRB generated API"]
    Bridge --> Api["wallhub_bridge (thin Rust API)"]
    Api --> Core["wallhub_core application services"]
    Core --> Domain["Domain types and rules"]
    Core --> Infra["Infrastructure: HTTP, SQLite, filesystem, image decoding"]
```

| Layer | Owns | Must not |
|---|---|---|
| Widgets | Layout, rendering, gestures, animation, semantics | Business rules, I/O, provider names in generic widgets |
| Presentation state | Screen state, user intent → bridge calls, mapping bridge DTOs to view state | Parse JSON, open DB, build provider URLs |
| `wallhub_bridge` | FRB-exposed functions/types, conversion to/from core types, error mapping | Business logic |
| `wallhub_core` | Providers, query building, normalization, pagination, cache, library, downloads, colour engine | Depend on Flutter or FRB types |

Dependency direction is strictly downward. Domain types never import infrastructure.

## Boundaries that must hold

1. **SQLite**: only `wallhub_core::storage` executes SQL. Other core modules call storage
   functions/repositories; Dart never touches the database file.
2. **HTTP**: one shared HTTP client in Rust (`wallhub_core::net`). Providers receive it; they never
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
  "manager/helper/util" grab-bags, generic repositories over every table.
- Abandoned or unnecessary dependencies.
- CPU-heavy work on the UI isolate.
- Federated search or any cross-provider result merging (ADR-0003, permanent).

## Proportionality

WallHub is a single-user, on-device app. Do not introduce DI frameworks, event buses, CQRS,
plugin loaders, micro-crates per feature, or server-style layering. Two Rust crates (core +
bridge) and feature-first Flutter folders are the baseline; more requires an ADR.

## Changing architecture

Follow [`workflows/architecture-change.md`](../workflows/architecture-change.md): write or update
an ADR first, then code.
