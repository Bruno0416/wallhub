# State management

Presentation-state design for the native Android app: ViewModel conventions, exploration state,
filters generated from provider capabilities, and visual pagination. Decision record:
[ADR-0026](decisions/0026-native-android-frontend.md) (it replaced the Riverpod design of the
former Flutter app, [ADR-0005](decisions/0005-state-management-riverpod.md)). Pagination mechanics
(generations, cursors, look-ahead, retry) are specified in [pagination.md](pagination.md) and
[provider-system.md](provider-system.md); this document only covers how the UI holds and shows
them. Bridge contract: [rust-integration.md](rust-integration.md).

## Conventions

- One `ViewModel` per screen (`features/<f>/presentation/state` or `viewmodel`), created with a
  factory provided by `AppContainer` and scoped per Navigation 3 entry.
- State is an immutable `data class XxxUiState` exposed as a `StateFlow`; composables collect it
  with `collectAsStateWithLifecycle`. Intents are ViewModel functions (`loadMore()`, `retry()`,
  `toggleFavourite(summary)`); one-off effects (a snackbar after a rolled-back favourite) are a
  `Channel`/`SharedFlow` of effect types.
- ViewModels call the bridge only through a repository interface of their feature's `domain`
  (implemented in `data` over `EngineApi`). Tests replace the repository with a fake or the whole
  engine with `FakeEngineClient`.
- Drafts that must survive process death (the search form) use `SavedStateHandle`.
- No global mutable state. UI-only ephemeral state (focus, sheet visibility, animation) stays in
  composables with `remember`/`rememberSaveable`.

## Exploration state

State is split into **content** and **load** ([ADR-0017](decisions/0017-pagination-model.md)); they
vary independently (content has items while load is `LoadingMore`, or `Error` with items still
visible). In code:

```mermaid
classDiagram
    class ExploreUiState {
      ProviderInfo provider
      SearchQuery query
      List~WallpaperSummary~ items
      Set~WallpaperKey~ favourites
      PagingStatus paging
      GridDensity density
    }
    class PagingStatus {
      <<sealed>>
      Idle
      LoadingFirst
      LoadingMore
      EndReached
      Error(kind, retryAfterMs, initial)
    }
    ExploreUiState --> PagingStatus
```

| Concern | Rule |
|---|---|
| Identity of an item | `(provider_id, external_id)` (`WallpaperKey`); list keys and library lookups use the pair |
| Query | Held by the ViewModel for the active provider; editing filters or submitting a search opens a new feed (`feed_open`) and Rust assigns the `generation` |
| Generation | Every page response carries it; the ViewModel drops responses that belong to a superseded feed. Kotlin never invents generations |
| Cancel | Superseded requests are cancelled through coroutine cancellation (`nativeCancel`); a `Cancelled` error is never shown |
| Dedup/order | Done in Rust; Kotlin appends the page it receives |
| Errors | Kept inside `PagingStatus.Error`; visible items stay (`initial = false` gives an inline footer, `true` a full-screen state). Retry targets only the failed page |
| Error kinds | `Offline`, `RateLimited(retryAfter)`, `AuthRequired`, `NotFound` and generic map one-to-one to `ErrorUiKind` states ([screen-inventory](../design/screen-inventory.md)) |
| Favourite toggle | Optimistic update with rollback and an effect on failure |

### Per-provider state and restore

The product rule (AGENTS.md section 4) is that pagination state is independent per provider and per
query, and that returning to a provider shows it as it was left (items, filters, scroll position,
no network request). Rust owns the feed sessions keyed by `(provider_id, query_key)` with the
canonical limits (5 sessions per provider, 500 items per session, 30-minute staleness hint:
[provider-system](provider-system.md#expiry-and-memory-limits)). Wallhaven is the only provider in
v0.1.0, so the Kotlin side holds one active exploration state; keeping one retained state per
provider id and restoring the scroll position is part of adding the second provider (v0.2.0) and is
not exercised or claimed for v0.1.0. Switching provider must never cancel, clear or reload another
provider's state.

## Dynamic filters from capabilities

Controls are never hard-coded per provider. Rust exposes a `ProviderDescriptor` with typed
`Capabilities` and a support level each ([providers rules](../../.agents/rules/providers.md));
`ExploreUiState.capabilities` and the search form render controls from them, and generic composables
never branch on a provider id.

| Support level | UI treatment |
|---|---|
| `Native` | Normal control; changes the remote query |
| `LocalRefinement` | Applied by the engine on loaded results only; labelled as such, never worded as a catalogue search |
| `Unsupported` | Not rendered |

(`FilterSupport` in `core/model` has exactly these three values. Provider authentication is
described by `AuthMode` (`None`, `OptionalApiKey`); Wallhaven's key is optional and changes what
the API returns, not which controls exist. The richer levels `RequiresAuth` and `PerItem` of the
design in [provider-system](provider-system.md) are not part of the v0.1.0 contract.)

Wallhaven example (from [providers research](../providers/wallhaven.md)): categories
general/anime/people, purity, sort, order, top range (dependent on the toplist sort), minimum
resolution, exact resolutions, ratios, a colour from the provider's fixed palette (chosen with the
colour wheel and mapped to the nearest provider colour in Rust, `color_nearest`), file type. Random
sort: Rust persists the seed for the query lifetime.

Rules:

- A control change updates the draft query; chips apply immediately, free text on submit.
- Changing a query keeps the previous items visible until the first page of the new feed arrives,
  to avoid flashing.
- Local refinements apply to loaded items only and say so.
- Adding a provider never changes UI code: a new descriptor produces new controls.

## Visual pagination

The mechanics are Rust's; the UI contract:

| Aspect | Rule |
|---|---|
| Trigger | `shouldLoadMore(lastVisibleIndex, itemCount, paging)` asks for the next page when the last visible item is within `PREFETCH_DISTANCE` (8 items) of the end and paging is `Idle` |
| Coalescing | The ViewModel ignores `loadMore()` while `LoadingFirst`, `LoadingMore`, `Error` or `EndReached` |
| Footer | One item below the grid: loading indicator during `LoadingMore`; inline error row with **Retry** and, for rate limits, the retry-after hint; end row at `EndReached` |
| Retry | Explicit button; automatic retries only through Rust's bounded backoff, never a tight loop |
| Skeleton | Skeleton tiles only while `LoadingFirst` with no content |
| Errors with items | Inline footer; the list stays scrollable. Without items: full-screen state |

## Other features' state

| Feature | State | Notes |
|---|---|---|
| details | `DetailViewModel` per wallpaper | Renders from the summary at once, loads `wallpaper_detail` in the background |
| library / collections | `FavoritesViewModel`, `CollectionsViewModel`, `CollectionDetailViewModel`, `AddToCollectionViewModel` | Mutations call the engine and update local flags; failures roll back |
| downloads | `DownloadsViewModel` over the shared `EngineDownloadsRepository` (events from `nativeNextEvent`) | One live store per process shared by the list, the detail button and the committer |
| settings | `SettingsViewModel`, `ProviderSettingsViewModel`, `StorageViewModel`, `AboutViewModel` over the engine preferences | Theme, locale, density, device colours applied by the app shell |
| search | `SearchViewModel` with `SearchDraft` | Draft survives process death; results are shown by Explore |

## Testing

ViewModel tests use a fake repository or `FakeEngineClient` and assert: stale generation dropped,
one in-flight page, error keeps items, optimistic favourite rollback, capability-to-control mapping
per support level.

## Related

[android-app.md](android-app.md) · [pagination.md](pagination.md) · [provider-system.md](provider-system.md) ·
[interactions](../design/interactions.md) · [screen-inventory](../design/screen-inventory.md)
