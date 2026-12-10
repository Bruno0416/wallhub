# Software architecture overview

Entry point of the WallHub Software Architecture Document (SAD): goals, constraints, the target
architecture, who owns what, and links to the detailed documents. Everything described here is
**planned for v0.1.0** unless stated otherwise; nothing is implemented yet
(see [`docs/project/status.md`](../project/status.md)).

## 1. Goals

| Goal | Consequence for the architecture |
|---|---|
| Browse and search several independent wallpaper providers, one at a time | A typed provider contract with declared capabilities; no cross-provider merging ([ADR-0003](decisions/0003-single-active-provider.md)) |
| Stay correct under bad networks, rate limits and fast user input | Generations, cancellation, single-flight pages, controlled retries ([pagination](pagination.md)) |
| Private, local-first personal library | SQLite owned by Rust, no backend, no account ([data model](../data/data-model.md)) |
| Safe with credentials and third-party terms | Keys only in Keystore-backed storage and memory ([security](security.md)); official APIs only ([providers overview](../providers/overview.md)) |
| Smooth UI on mid-range Android | All I/O, parsing, hashing, decoding and colour work in Rust off the UI isolate ([performance](performance.md)) |
| Maintainable by a single owner plus agents | Two Rust crates, feature-first Flutter, one contract source (Rust) ([module boundaries](module-boundaries.md)) |

## 2. Constraints

- Android only (minSdk 29, target 36); no iOS/desktop/web in scope ([ADR-0016](decisions/0016-android-targets-and-toolchain.md)).
- Flutter UI built with `morph_expressive`; logic in Rust reached through Flutter Rust Bridge
  ([ADR-0002](decisions/0002-flutter-ui-rust-core.md)).
- Permanent product invariants live in [`AGENTS.md`](../../AGENTS.md) §4 and
  [`docs/product/scope.md`](../product/scope.md): one remote provider per exploration context, no
  account/backend/sync, no scraping, no bulk downloads, no persistent services.
- Official, documented provider APIs only, within their terms and rate limits.
- Only the Rust core opens SQLite; Dart never parses provider JSON; contracts are defined once, in Rust.

## 3. Target architecture

```mermaid
flowchart TD
    UI["Flutter UI (Morph Expressive widgets)"] --> State["Presentation state (Riverpod, Dart)"]
    State --> Bridge["FRB generated API + wallhub_bridge"]
    Bridge --> Core["wallhub_core application services"]
    Core --> Providers["Providers (Wallhaven, ...)"]
    Core --> Library["Library (favorites, folders, history)"]
    Core --> Downloads["Downloads"]
    Core --> Colors["Colour engine"]
    Providers --> HTTP["HTTP client (reqwest, rate limiter)"]
    Providers --> Cache["Thumbnail disk cache + query cache"]
    Library --> SQLite[("SQLite (rusqlite)")]
    Colors --> SQLite
    Cache --> SQLite
    Downloads --> Adapter["Android storage adapter (Kotlin)"]
    Downloads --> HTTP
    Adapter --> MediaStore[("MediaStore / SAF folder")]
```

`Providers -> HTTP` includes thumbnails and previews: Rust fetches them into the disk cache and
returns file paths ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md)). The Android
storage adapter is the only Kotlin code besides the generated Flutter plugin glue
([android-integration](android-integration.md)).

## 4. Responsibilities: Flutter vs Rust vs FRB

| Concern | Flutter / Dart | Rust (`wallhub_core`) | FRB (`wallhub_bridge`) |
|---|---|---|---|
| Rendering, layout, animation, a11y, l10n | owns | - | - |
| Navigation, screen state, scroll, selection | owns | - | - |
| Credentials at rest | owns (`flutter_secure_storage`) | never persists | passes in memory |
| Provider queries, normalisation, pagination, dedup | consumes view state | owns | maps DTOs |
| HTTP, rate limits, retries, TLS | - | owns | - |
| Thumbnail/preview bytes | `Image.file` + `ResizeImage` | fetches, caches, returns paths | `String` paths |
| SQLite, migrations, cache index | - | owns | - |
| Downloads: streaming, validation, state | shows progress | owns | `StreamSink` events |
| Downloads: writing to MediaStore/SAF | - (callback target) | requests commit | Dart callback to Kotlin adapter |
| Colour extraction/classification | colour picker UI | owns | DTOs |
| Fit-my-screen maths (FR-DEVICE) | passes device metrics | computes ([module boundaries](module-boundaries.md#fit-my-screen)) | DTOs |
| Logging/redaction | forwards to Rust sink | owns `tracing` + redaction | log stream |

## 5. Quality attributes

| Attribute | Strategy | Detail |
|---|---|---|
| Correctness under concurrency (NFR-RELIABILITY) | Generation ids, cancel tokens, single-flight | [pagination](pagination.md), [concurrency](concurrency.md) |
| Performance (NFR-PERFORMANCE) | Budgets, bounded caches, off-UI-isolate work | [performance](performance.md), [cache](cache.md) |
| Security and privacy (NFR-SECURITY, NFR-PRIVACY) | No secrets in logs/DB, minimal permissions, no analytics | [security](security.md) |
| Data integrity | WAL, transactions, forward-only migrations | [integrity](../data/integrity.md) |
| Testability (NFR-MAINTAINABILITY) | Fixture server, deterministic clocks, no live network | [testing strategy](../engineering/testing-strategy.md) |
| Compliance with provider terms (NFR-COMPLIANCE) | Capability descriptors, quotas, attribution | [provider system](provider-system.md) |
| Energy | No services, no background polling, bounded prefetch | [concurrency](concurrency.md) |

## 6. Document map

| Topic | Document |
|---|---|
| System context | [system-context.md](system-context.md) |
| Modules and dependency rules | [module-boundaries.md](module-boundaries.md) |
| Repository and workspace layout | [repository-layout.md](repository-layout.md) |
| Rust core internals | [rust-core.md](rust-core.md) |
| Bridge contract | [flutter-rust-bridge.md](flutter-rust-bridge.md) |
| Providers and capabilities | [provider-system.md](provider-system.md) |
| Pagination | [pagination.md](pagination.md) |
| Networking, cache | [networking.md](networking.md), [cache.md](cache.md) |
| Downloads, local library | [downloads.md](downloads.md), [local-library.md](local-library.md) |
| Errors, concurrency, performance | [error-handling.md](error-handling.md), [concurrency.md](concurrency.md), [performance.md](performance.md) |
| Security | [security.md](security.md) |
| Colour engine | [color-engine.md](color-engine.md) |
| Android integration | [android-integration.md](android-integration.md) |
| Dependency policy | [dependency-strategy.md](dependency-strategy.md), registry in [`docs/engineering/dependencies.md`](../engineering/dependencies.md) |
| Data | [`docs/data/`](../data/data-model.md) |
| Decisions | [`project/decisions.md`](../project/decisions.md) |

## Related

[`AGENTS.md`](../../AGENTS.md) · [`.agents/rules/architecture.md`](../../.agents/rules/architecture.md) ·
[`docs/product/vision.md`](../product/vision.md)
