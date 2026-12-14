# Architecture rules

Reference: [`docs/architecture/overview.md`](../../docs/architecture/overview.md),
[`docs/architecture/module-boundaries.md`](../../docs/architecture/module-boundaries.md),
[`docs/architecture/repository-layout.md`](../../docs/architecture/repository-layout.md),
[`docs/architecture/android-app.md`](../../docs/architecture/android-app.md).

## Layers and responsibilities

```mermaid
flowchart TD
    UI["Compose screens (Material 3 Expressive)"] --> State["ViewModels (StateFlow)"]
    State --> KDomain["Kotlin domain: repository contracts"]
    KData["Kotlin data: engine and platform adapters"] --> KDomain
    Root["Composition root (app/bootstrap)"] --> KData
    KData --> Bridge["core/bridge: EngineApi, EngineClient, JNI"]
    Bridge --> Api["engine_jni (thin Rust bridge)"]
    Api --> Core["engine application services"]
    Core --> Domain["Domain types and rules"]
    Core --> Infra["Infrastructure: HTTP, SQLite, filesystem, image decoding"]
```

| Layer | Owns | Must not |
|---|---|---|
| Composables | Layout, rendering, gestures, animation, semantics | Business rules, I/O, provider names in generic components |
| ViewModels (`features/*/presentation/state` or `viewmodel`) | Screen state, user intent to repository calls | Call bridge functions, parse JSON, open DB, build provider URLs |
| Kotlin domain (`features/*/domain`) | Repository contracts, pure rules; entities are `core/model` types | Android/Compose imports, bridge functions, data/presentation code |
| Kotlin data (`features/*/data`) | Contract implementations over `EngineApi` or `core/platform` interfaces | Presentation code |
| `core/platform` | Thin Android adapters (MediaStore, Keystore, connectivity, locale) | Business rules, engine calls |
| `engine_jni` | JNI exports, JSON dispatch, cancellation, event queue | Business logic |
| `engine` | Providers, query building, normalization, pagination, cache, library, downloads, colour engine | Depend on Android, JNI or JSON-envelope types |

Dependency direction is strictly downward. Domain types never import infrastructure.

## Boundaries that must hold

1. **SQLite**: only `engine::data::storage` executes SQL. Other core modules call storage
   functions/repositories; Kotlin never touches the database file.
2. **HTTP**: one shared HTTP client in Rust (`engine::infrastructure::net`). Providers receive it;
   they never build their own. The Android app makes no HTTP requests to providers or CDNs. (Image
   bytes are fetched by Rust into a disk cache per
   [ADR-0018](../../docs/architecture/decisions/0018-image-loading-and-thumbnail-cache.md); Coil
   reads the cached file.)
3. **Providers**: each provider is a module implementing the provider contract. Provider-specific
   code lives only there (Rust) and, if needed, in a provider-specific UI folder that generic
   composables do not import.
4. **Contracts**: types crossing the bridge are defined once in Rust and mirrored in Kotlin
   `core/model`, verified by golden fixtures ([jni-bridge.md](jni-bridge.md)).
5. **Persistence vs secrets**: secrets never enter SQLite (see `security.md`).

## Forbidden patterns

- Business logic in composables or ViewModels beyond presentation orchestration.
- SQLite access from more than one module, or from Kotlin.
- A Kotlin HTTP client per provider; Kotlin models mirroring provider JSON.
- Hand-written Kotlin duplicates of bridge types outside `core/model`.
- UI coupled to external JSON field names.
- Provider `if/when` inside generic components (`if (provider == "wallhaven")` in a grid tile).
- Files mixing unrelated responsibilities. Soft limits: ~400 lines per Kotlin file, ~500 per Rust
  module file; split by responsibility, not by line count alone.
- Global mutable state without ownership (Kotlin top-level `var`, Rust `static mut`, ad-hoc
  singletons). Use ViewModels and the `AppContainer` / explicit Rust state objects.
- Premature abstraction: interfaces with a single implementation and no planned second one,
  "manager/helper/util" grab-bags, generic repositories over every table. Exception by design
  (ADR-0023): Kotlin feature repository contracts, which always have an engine implementation and a
  test double.
- The product name as a technical prefix or suffix anywhere in code, files, crates or generated
  output (ADR-0023). Use `@string/app_name` / `BuildConfig.PRODUCT_NAME` for visible text.
- Imports from a feature's `presentation` into another feature's `data`; bridge calls or platform
  APIs in `presentation` or `shared/components`; cycles between features.
- `core/`, `shared/` or `utils/` used as a dump for files that are hard to classify. `shared/`
  holds only components reused by several features.
- Abandoned or unnecessary dependencies.
- CPU-heavy or blocking work on the main thread.
- Federated search or any cross-provider result merging (ADR-0003, permanent).

## Product-agnostic naming and layers (ADR-0023)

- Names describe responsibility (`AppTheme`, `AppColors`, `ExploreRepository`, crate `engine`). Do
  not blindly replace a prefix with `App`; avoid clashes with Compose and Material names.
- Visible identity: `project.toml` `[product] name` to Gradle (`@string/app_name`, gallery folder,
  `BuildConfig.PRODUCT_NAME`). String resources take the product name through that resource.
- Persistent technical ids are independent of the product name: applicationId, keystore,
  secure-storage keys, database file, GitHub App variable names.
- Kotlin tree: `android/app/src/main/java/io/github/bruno0416/app/{app/{bootstrap,navigation,theme},
  core/{bridge,model,platform,image}, features/<f>/{domain,data,presentation}, shared/{components,
  formatting}}`. Create only the sub-folders a feature needs.
- Rust tree: `engine/src/{domain,application,data,infrastructure}` + `runtime.rs` (composition
  root); `engine_jni/src` only dispatches operations and maps errors.
- Enforced by `scripts/validation/check_architecture.py` (infra checks). Its allowlist is small and
  every entry states its reason; extend it only for brand, docs, distribution or persistent
  identifiers.

## Proportionality

WallHub is a single-user, on-device app. Do not introduce DI frameworks, event buses, CQRS,
plugin loaders, micro-crates per feature, or server-style layering. Two Rust crates (`engine` +
`engine_jni`) and feature-first Kotlin packages are the baseline; more requires an ADR.

## Changing architecture

Follow [`workflows/architecture-change.md`](../workflows/architecture-change.md): write or update
an ADR first, then code.
