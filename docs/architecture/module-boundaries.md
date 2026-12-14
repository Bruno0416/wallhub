# Module boundaries

Which modules exist, what each owns, and which dependencies are allowed. Complements the layer
table in [`.agents/rules/architecture.md`](../../.agents/rules/architecture.md); this file is the
detailed reference. Planned for v0.1.0.

## 1. Layering without multiplying layers

Four roles exist; they map onto folders, not onto four packages each.

| Role | Rust (`engine`) | Kotlin (`android/app`) |
|---|---|---|
| Presentation | - | `features/<f>/presentation/` composables, screens, ViewModels |
| Application | `service.rs` of a module: use-cases, orchestration | ViewModels: user intent to repository call, model to UI state |
| Domain | `model.rs` of a module: types and pure rules (query, capability, cursor, colour maths) | `features/<f>/domain/` repository interfaces and pure rules; the data model is `core/model` (mirrors of Rust types, no second model) |
| Infrastructure | `storage/`, `net/`, `cache/` file I/O, provider `client.rs` | `features/<f>/data/` engine repositories; `core/platform/` Android adapters (MediaStore, Keystore, connectivity, locale, links); `core/image/` |

Rules: domain code imports no infrastructure; infrastructure never calls up into services; a
module without real logic does not get all four files. A Kotlin feature without state of its own
(for example a pure list screen) has no ViewModel of its own.

## 2. Rust modules (`rust/crates/engine/src/`)

| Module | Owns | Public surface (summary) |
|---|---|---|
| `runtime` | tokio runtime, `CancelToken`/`JobRegistry`, core init/shutdown, in-memory `CredentialStore` | `Core`, `JobId`, `CancelToken` |
| `error` | per-module error enums conversion helpers, `Redacted<T>` | error types |
| `providers` | `Provider` trait, `ProviderDescriptor`, `Capability`, `SearchQuery`/`NormalizedQuery`, wallpaper model, registry; `providers/wallhaven/` (client, query builder, normaliser) | `ProviderRegistry`, `Provider::{search, detail, autocomplete, related}` |
| `pagination` | `PageCursor`, `PageRequest/Result`, `FeedSession` state machine (generations, single-flight, dedup, refinement look-ahead), load/content state | `FeedManager` |
| `net` | the single `reqwest::Client`, per-host rate limiter, retry/backoff, URL/header redaction | `HttpClient`, `RateLimiter` |
| `cache` | thumbnail/preview disk cache with LRU index, query cache (via `storage`) | `ImageCache`, `QueryCache` |
| `storage` | the only module executing SQL: connection setup, migrations, repositories | `Storage`, `*Repo` |
| `library` | favorites, folders, search history, saved searches, provider preferences (use-cases over `storage`) | `LibraryService` |
| `downloads` | queue, streaming to temp file, validation, duplicate policy, commit handshake (`ReadyToCommit` event, then `download_commit_done` / `download_commit_failed`) | `DownloadManager` |
| `colors` | HEX parsing, sRGB→OKLab, OKLab distance, nearest palette colour (Wallhaven mapping), palette distance; written in WallHub ([ADR-0021](decisions/0021-independent-colour-engine.md)). `fit` holds the fit-my-screen maths | `ColorService` |
| `diagnostics` | `tracing` setup, redaction layer, ring-buffer log export | `LogSink` |

`engine_jni/src/dispatch.rs` maps each bridge method (`feed_open`, `favorite_set`,
`download_start`, `color_nearest`, ...) to one engine call; `bridge.rs`, `registry.rs`, `events.rs`
and `envelope.rs` hold request ids, cancellation, the event queue and the JSON envelope. No file
contains logic beyond argument checks, calls into core and error mapping
([bridge](rust-integration.md)).

### Allowed Rust dependencies

Rows may use columns marked `Y`. Anything not marked is forbidden; `engine` never depends on
`engine_jni`, JNI or Android types.

| from \ to | runtime | error | providers | pagination | net | cache | storage | library | downloads | colors |
|---|---|---|---|---|---|---|---|---|---|---|
| `providers` | Y | Y | - | - | Y | - | - | - | - | - |
| `pagination` | Y | Y | Y | - | - | Y (query cache) | - | - | - | Y (refinement) |
| `cache` | Y | Y | - | - | Y | - | Y | - | - | - |
| `library` | Y | Y | Y (model only) | - | - | - | Y | - | - | - |
| `downloads` | Y | Y | Y (model, URL) | - | Y | Y (reuse preview) | Y | Y | - | - |
| `colors` | Y | Y | Y (model only) | - | - | Y (read thumbnail path) | Y | - | - | - |
| `storage` | - | Y | - | - | - | - | - | - | - | - |
| `net` | Y | Y | - | - | - | - | - | - | - | - |
| `diagnostics` | - | - | - | - | - | - | - | - | - | - |

`storage` knows row structs, not provider logic. `net` knows hosts and limits via parameters, not
providers. CI enforces the table with a small `cargo` test that parses `use crate::` lines
(planned, [testing strategy](../engineering/testing-strategy.md)).

## 3. Kotlin features (`android/app/src/main/java/io/github/bruno0416/app/features/`)

| Feature (folder) | Screens | Rust modules used (through the bridge) | Requirement area |
|---|---|---|---|
| `explore` | Provider feed, grid, quick filters, pull-to-refresh | `pagination`, `providers`, `cache` | FR-EXPLORE, FR-PAGINATION |
| `search` | Search form, categories, sort, advanced filters, recent searches, results handoff to Explore | `providers`, `pagination`, `library` | FR-SEARCH |
| `colors` | Colour wheel picker (hue ring, saturation/value, brightness, HEX row) | `colors` | FR-COLOR |
| `details` | Immersive viewer with zoom, details, fit information | `providers`, `cache`, `colors`, `library` | FR-DETAIL |
| `library` | Favourites | `library` | FR-LIBRARY |
| `collections` | Collections (folders), collection contents, add-to-collection sheet | `library` | FR-LIBRARY |
| `downloads` | Downloads list, progress, retry, commit to the gallery | `downloads` | FR-DOWNLOAD |
| `settings` | Preferences, provider settings and API key, storage and cache, about/licences | `runtime` (credentials), `cache`, `library` | FR-SETTINGS, FR-L10N, FR-PROVIDER |

`app/bootstrap` holds the application class, `AppContainer` and `MainActivity`; `app/navigation`
holds route keys, the `NavDisplay` host, the root scaffold and the drawer; `app/theme` holds the
Material 3 Expressive theme. `shared/components` holds generic composables (no provider names) and
`shared/formatting` pure formatters; `core/platform` holds the Android adapters.

### Allowed Kotlin dependencies

- `presentation` may import its own feature's `domain`, `shared/`, `app/theme`, the Fluent Icons and motion libraries,
  `core/model` types and Compose/Material. Not other features' `presentation` or `data`, and not
  `core/bridge` or `core/platform`.
- `data` may import its own feature's `domain`, `core/bridge` (`EngineApi`), `core/model` and
  `core/platform` interfaces. Not `presentation`.
- `domain` imports only `core/model` and the Kotlin standard library and coroutines.
- `shared/` imports no feature. Generic composables receive data and callbacks; they never branch
  on a provider id ([ADR-0003](decisions/0003-single-active-provider.md), architecture rules).
- Only `app/bootstrap` instantiates `data` implementations; `app/navigation` is the only place that
  knows route types.
- Provider-specific UI (if ever needed) lives in its own folder selected from the provider
  descriptor and is never imported by generic composables.

## 4. Per-provider independent state

The invariant "pagination state is independent per provider and per query" is split as follows
(details in [pagination](pagination.md#state-ownership)):

| State | Owner |
|---|---|
| Feed items, dedup set, cursor, generation, load state, random seed | Rust `FeedSession`, keyed `(provider_id, query_key)` |
| Draft query/filters being edited, selected provider, scroll offset, expanded sections | Kotlin (ViewModel state per screen, drafts in `SavedStateHandle`; scroll in the list state) |
| Persisted last query, saved searches, provider preferences | SQLite via `library` |

## Fit-my-screen

Compatibility maths for FR-DEVICE (aspect ratio, scale/crop of a wallpaper against the device
screen, resolution sufficiency) is **computed in Rust** (`providers::model` helpers or a small
`device` submodule of `library`/`providers`, to be placed at implementation time) from device
metrics passed by Kotlin (`ScreenSpec` width and height in pixels, normalised to portrait by
`ScreenSpecProvider`). Kotlin only renders the result of `fit_evaluate`. The product definition is in [`docs/product/`](../product/scope.md).

## Related

[overview](overview.md) · [repository-layout](repository-layout.md) · [rust-core](rust-core.md) ·
[ADR-0007](decisions/0007-repository-and-workspace-layout.md)
