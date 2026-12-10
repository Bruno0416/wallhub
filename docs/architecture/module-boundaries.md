# Module boundaries

Which modules exist, what each owns, and which dependencies are allowed. Complements the layer
table in [`.agents/rules/architecture.md`](../../.agents/rules/architecture.md); this file is the
detailed reference. Planned for v0.1.0.

## 1. Layering without multiplying layers

Four roles exist; they map onto folders, not onto four packages each.

| Role | Rust (`wallhub_core`) | Dart (`app/lib`) |
|---|---|---|
| Presentation | - | `features/<f>/presentation/` widgets, screens |
| Application | `service.rs` of a module: use-cases, orchestration | `features/<f>/application/` Riverpod notifiers: user intent to bridge call, DTO to view state |
| Domain | `model.rs` of a module: types and pure rules (query, capability, cursor, colour maths) | none. Bridge DTOs *are* the domain model in Dart; no hand-written mirror |
| Infrastructure | `storage/`, `net/`, `cache/` file I/O, provider `client.rs`, Android adapter trait | `shared/platform/` only: secure storage, storage-adapter channel, url launcher |

Rules: domain code imports no infrastructure; infrastructure never calls up into services; a
module without real logic does not get all four files. A Dart feature without state of its own
(for example a pure list screen) has no `application/` folder.

## 2. Rust modules (`rust/crates/wallhub_core/src/`)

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
| `downloads` | queue, streaming to temp file, validation, duplicate policy, commit through `StorageCommitter` trait | `DownloadManager` |
| `colors` | HEX parsing, sRGB→OKLab, OKLab distance, nearest palette colour (Wallhaven mapping), palette distance; written in WallHub ([ADR-0021](decisions/0021-independent-colour-engine.md)). `fit` holds the fit-my-screen maths | `ColorService` |
| `diagnostics` | `tracing` setup, redaction layer, ring-buffer log export | `LogSink` |

`wallhub_bridge/src/api/` mirrors the feature list: `core.rs` (init, credentials, preferences),
`providers.rs`, `feed.rs`, `images.rs`, `library.rs`, `downloads.rs`, `colors.rs`, `diagnostics.rs`.
No file contains logic beyond argument checks, calls into core and DTO/error mapping
([bridge](flutter-rust-bridge.md)).

### Allowed Rust dependencies

Rows may use columns marked `Y`. Anything not marked is forbidden; `wallhub_core` never depends on
`wallhub_bridge`, Flutter or FRB types.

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

## 3. Flutter features (`app/lib/features/`)

| Feature (folder) | Screens | Rust modules used (through the bridge) | Requirement area |
|---|---|---|---|
| `explore` | Home feed, grid, pull-to-refresh | `pagination`, `providers`, `cache` | FR-EXPLORE, FR-PAGINATION |
| `search` | Search bar, filters sheet, history, saved searches, autocomplete | `providers`, `pagination`, `library` | FR-SEARCH |
| `providers` (selection) | Provider drawer/picker, provider status, API key entry | `providers`, `runtime` (credentials) | FR-PROVIDER |
| `wallpaper_detail` | Detail, zoom preview, tags, related, attribution | `providers`, `cache`, `colors`, `library` | FR-DETAIL |
| `collections` | Folders and folder contents | `library` | FR-LIBRARY |
| `favorites` | Favorites list | `library` | FR-LIBRARY |
| `downloads` | Queue, progress, history | `downloads` | FR-DOWNLOAD |
| `colors` | Colour picker, HEX/RGB input, recent colours, palettes, colour results | `colors`, `providers`, `pagination`, `library` | FR-COLOR |
| `settings` | Preferences, cache size/clear, storage location, about/licences, log export | `runtime`, `cache`, `diagnostics`, `downloads` | FR-SETTINGS, FR-L10N |

`app/lib/app/` holds bootstrap, router, theme (Morph) and the core-initialisation provider.
`app/lib/shared/` holds generic widgets (no provider names), formatting helpers, and
`shared/platform/` adapters.

### Allowed Dart dependencies

- `presentation` may import its own `application`, `shared/`, generated `src/rust/` DTOs (types only),
  Morph/Material widgets. Not other features' `presentation`.
- `application` may import generated bridge API (`src/rust/api/*`), `shared/platform`, Riverpod, and
  other features' `application` through their public provider only (for example `search` reads the
  active provider id from `providers`).
- `shared/` imports no feature. Generic widgets receive data and callbacks; they never branch on a
  provider id ([ADR-0003](decisions/0003-single-active-provider.md), architecture rules).
- Provider-specific UI (if ever needed) lives in `features/providers/provider_ui/<id>/` and is
  selected from the descriptor, never imported by generic widgets.

## 4. Per-provider independent state

The invariant "pagination state is independent per provider and per query" is split as follows
(details in [pagination](pagination.md#state-ownership)):

| State | Owner |
|---|---|
| Feed items, dedup set, cursor, generation, load state, random seed | Rust `FeedSession`, keyed `(provider_id, query_key)` |
| Draft query/filters being edited, selected provider, scroll offset, expanded sections | Dart (Riverpod family by provider id, kept alive; scroll in `PageStorageKey`/controller) |
| Persisted last query, saved searches, provider preferences | SQLite via `library` |

## Fit-my-screen

Compatibility maths for FR-DEVICE (aspect ratio, scale/crop of a wallpaper against the device
screen, resolution sufficiency) is **computed in Rust** (`providers::model` helpers or a small
`device` submodule of `library`/`providers`, to be placed at implementation time) from device
metrics passed by Dart (`width_px`, `height_px`, density). Dart only renders the returned result
and the crop preview. The product definition is in [`docs/product/`](../product/scope.md).

## Related

[overview](overview.md) · [repository-layout](repository-layout.md) · [rust-core](rust-core.md) ·
[ADR-0007](decisions/0007-repository-and-workspace-layout.md)
