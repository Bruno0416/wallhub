# Software architecture overview

Entry point of the WallHub Software Architecture Document (SAD): goals, constraints, the target
architecture, who owns what, and links to the detailed documents. The native Android app and the
Rust engine described here are implemented for `v0.1.0` (QA in progress; see
[`docs/project/status.md`](../project/status.md)). The earlier Flutter frontend was replaced in
v0.1.0 development by the native app ([ADR-0026](decisions/0026-native-android-frontend.md)).

## 1. Goals

| Goal | Consequence for the architecture |
|---|---|
| Browse and search several independent wallpaper providers, one at a time | A typed provider contract with declared capabilities; no cross-provider merging ([ADR-0003](decisions/0003-single-active-provider.md)) |
| Stay correct under bad networks, rate limits and fast user input | Generations, cancellation, single-flight pages, controlled retries ([pagination](pagination.md)) |
| Private, local-first personal library | SQLite owned by Rust, no backend, no account ([data model](../data/data-model.md)) |
| Safe with credentials and third-party terms | Keys only in Keystore-backed storage and memory ([security](security.md)); official APIs only ([providers overview](../providers/overview.md)) |
| Smooth UI on mid-range Android | All I/O, parsing, hashing, decoding and colour work in Rust or off the main thread ([performance](performance.md)) |
| Maintainable by a single owner plus agents | Two Rust crates, feature-first Kotlin, one contract source (Rust) ([module boundaries](module-boundaries.md)) |

## 2. Constraints

- Android only (minSdk 29, target 36); no iOS/desktop/web in scope ([ADR-0016](decisions/0016-android-targets-and-toolchain.md)).
- Native UI in Kotlin, Jetpack Compose and Material 3 Expressive; logic in Rust reached through a
  JNI bridge with JSON envelopes ([ADR-0026](decisions/0026-native-android-frontend.md),
  [ADR-0024](decisions/0024-kotlin-rust-jni-bridge.md)).
- Permanent product invariants live in [`AGENTS.md`](../../AGENTS.md) §4 and
  [`docs/product/scope.md`](../product/scope.md): one remote provider per exploration context, no
  account/backend/sync, no scraping, no bulk downloads, no persistent services.
- Official, documented provider APIs only, within their terms and rate limits.
- Only the Rust core opens SQLite; Kotlin never parses provider JSON; contracts are defined once,
  in Rust.

## 3. Target architecture

```mermaid
flowchart TD
    UI["Compose UI (Material 3 Expressive)"] --> State["ViewModels (StateFlow)"]
    State --> Repo["Repositories (domain interface, data implementation)"]
    Repo --> Bridge["EngineApi, EngineClient, NativeEngine (JNI, JSON envelopes)"]
    Bridge --> Jni["engine_jni (dispatch, cancellation, event queue)"]
    Jni --> Core["engine application services"]
    Core --> Providers["Providers (Wallhaven, ...)"]
    Core --> Library["Library (favorites, folders, history)"]
    Core --> Downloads["Downloads"]
    Core --> Colors["Colour engine"]
    Providers --> HTTP["HTTP client (reqwest, rate limiter)"]
    Providers --> Cache["Thumbnail disk cache + query cache"]
    Library --> SQLite[("SQLite (rusqlite)")]
    Colors --> SQLite
    Cache --> SQLite
    Downloads --> HTTP
    Downloads -. "ReadyToCommit event" .-> Adapter["Platform adapter (Kotlin MediaStorePublisher)"]
    Adapter --> MediaStore[("MediaStore Pictures")]
```

`Providers -> HTTP` includes thumbnails and previews: Rust fetches them into the disk cache and
returns file paths, which Coil renders ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md)).
The Kotlin platform adapters (`core/platform`) are the only Kotlin code that touches Android
storage, Keystore, locale and connectivity ([android-platform](android-platform.md)).

## 4. Responsibilities: Kotlin vs Rust vs bridge

| Concern | Kotlin app | Rust (`engine`) | Bridge (`engine_jni`) |
|---|---|---|---|
| Rendering, layout, animation, a11y, l10n | owns | - | - |
| Navigation, screen state, scroll, selection | owns | - | - |
| Credentials at rest | owns (`KeystoreSecretStore`) | never persists | passes in memory |
| Provider queries, normalisation, pagination, dedup | consumes view state | owns | JSON envelopes |
| HTTP, rate limits, retries, TLS | - | owns | - |
| Thumbnail/preview bytes | Coil decodes the cached file | fetches, caches, returns paths | `String` paths |
| SQLite, migrations, cache index | - | owns | - |
| Downloads: streaming, validation, state | shows progress | owns | `nativeNextEvent` pull queue |
| Downloads: writing to MediaStore | `MediaStorePublisher` | requests commit, records result | `download_commit_*` methods |
| Colour extraction/classification | colour wheel UI | owns | JSON |
| Fit-my-screen maths (FR-DEVICE) | passes the screen size | computes ([module boundaries](module-boundaries.md#fit-my-screen)) | JSON |
| Logging/redaction | Android log, redacted | owns `tracing` + redaction | - |

## 5. Quality attributes

| Attribute | Strategy | Detail |
|---|---|---|
| Correctness under concurrency (NFR-RELIABILITY) | Generation ids, cancel tokens, single-flight | [pagination](pagination.md), [concurrency](concurrency.md) |
| Performance (NFR-PERFORMANCE) | Budgets, bounded caches, off-main-thread work | [performance](performance.md), [cache](cache.md) |
| Security and privacy (NFR-SECURITY, NFR-PRIVACY) | No secrets in logs/DB, minimal permissions, no analytics | [security](security.md) |
| Data integrity | WAL, transactions, forward-only migrations | [integrity](../data/integrity.md) |
| Testability (NFR-MAINTAINABILITY) | Fixture server, deterministic clocks, golden fixtures, no live network in tests | [testing strategy](../engineering/testing-strategy.md) |
| Compliance with provider terms (NFR-COMPLIANCE) | Capability descriptors, quotas, attribution | [provider system](provider-system.md) |
| Energy | No services, no background polling, bounded prefetch | [concurrency](concurrency.md) |

## 6. Document map

| Topic | Document |
|---|---|
| System context | [system-context.md](system-context.md) |
| Android app (Kotlin/Compose) | [android-app.md](android-app.md) |
| Modules and dependency rules | [module-boundaries.md](module-boundaries.md) |
| Repository and workspace layout | [repository-layout.md](repository-layout.md) |
| Rust core internals | [rust-core.md](rust-core.md) |
| Kotlin to Rust bridge | [rust-integration.md](rust-integration.md) |
| Providers and capabilities | [provider-system.md](provider-system.md) |
| Pagination | [pagination.md](pagination.md) |
| Presentation state | [state-management.md](state-management.md) |
| Networking, cache | [networking.md](networking.md), [cache.md](cache.md) |
| Downloads, local library | [downloads.md](downloads.md), [local-library.md](local-library.md) |
| Errors, concurrency, performance | [error-handling.md](error-handling.md), [concurrency.md](concurrency.md), [performance.md](performance.md) |
| Security | [security.md](security.md) |
| Colour engine | [color-engine.md](color-engine.md) |
| Android integration and platform adapters | [android-integration.md](android-integration.md), [android-platform.md](android-platform.md) |
| Design system, libraries | [android-design-system](../design/android-design-system.md), [fluent-icons](../libraries/fluent-icons.md), [motion](../libraries/motion.md) |
| Dependency policy | [dependency-strategy.md](dependency-strategy.md), registry in [`docs/engineering/dependencies.md`](../engineering/dependencies.md) |
| Data | [`docs/data/`](../data/data-model.md) |
| Decisions | [`project/decisions.md`](../project/decisions.md) |

## Related

[`AGENTS.md`](../../AGENTS.md) · [`.agents/rules/architecture.md`](../../.agents/rules/architecture.md) ·
[`docs/product/vision.md`](../product/vision.md)
