# State management

Presentation-state design for the Flutter app: Riverpod conventions, per-provider exploration state, dynamic filters
generated from provider capabilities, restore/expiry rules and visual pagination. Decision record:
[ADR-0005](decisions/0005-state-management-riverpod.md). Pagination mechanics (generations, cursors, look-ahead,
retry) are specified in [pagination.md](pagination.md) and [provider-system.md](provider-system.md); this document
only covers how the UI holds and shows them. All type names below are conceptual until the bridge contract exists
([flutter-rust-bridge.md](flutter-rust-bridge.md)).

## Conventions

- `flutter_riverpod` 3.x, **manual** `Notifier` / `AsyncNotifier` / `NotifierProvider.family`. No `riverpod_generator`,
  no hand-written `build_runner`/`freezed` code for state (Dart 3 sealed classes and records are enough; FRB generates DTOs, and
  the generated bridge code may itself depend on `freezed`/`build_runner`, see [flutter-rust-bridge.md](flutter-rust-bridge.md) section 7).
- State classes are immutable; updates by `copyWith` or sealed-class transitions.
- Notifiers live in `features/<f>/application/`, call the bridge only through the facade (below), and expose view state
  to widgets. Widgets read with `ref.watch(provider.select(...))`.
- No top-level mutable variables; no `setState` for state that outlives a widget. `ChangeNotifier` only where a Morph
  widget requires one (e.g. `MorphSearchController`, `MorphNavigationDrawerController`), wrapped by a provider that owns
  its lifecycle.
- UI-only ephemeral state (focus, animation, sheet detents) stays in widgets.

## Bridge facade and dependency injection

`shared/bridge/` defines one abstract facade per capability area (explore, library, downloads, settings) as plain Dart
interfaces whose signatures use the FRB-generated DTOs (no duplicate models). The real implementation delegates to
`src/rust/`; tests provide fakes through `ProviderScope` overrides.

```dart
// Conceptual.
final exploreBridgeProvider = Provider<ExploreBridge>((ref) => RustExploreBridge());
// tests: ProviderScope(overrides: [exploreBridgeProvider.overrideWithValue(FakeExploreBridge())])
```

This is the single DI mechanism: no service locator, no DI framework ([proportionality](../../.agents/rules/architecture.md)).
Facades are justified by two real consumers: the app and tests with the fixture server
([testing rules](../../.agents/rules/testing.md)).

## Provider graph

```mermaid
flowchart TD
    D["providerDescriptorsProvider (list of ProviderDescriptor DTOs)"] --> Act["activeProviderProvider (Notifier, persisted id)"]
    Act --> Ex["explorationProvider(providerId) family"]
    D --> Spec["filterSpecProvider(providerId)"]
    Spec --> Ex
    Ex --> Grid["Explore grid / search results"]
    Ex --> Mem["ExplorationMemory (LRU of inactive states)"]
    Lib["libraryProvider (favorites, folders, downloads flags)"] --> Grid
    Cred["credentialProvider(providerId)"] --> Ex
```

- `providerDescriptorsProvider`: loaded once from Rust at start; immutable during a session.
- `activeProviderProvider`: the single active provider id. Persisted through the Rust preferences store. Changing it
  is a pure state change: it never cancels, clears or reloads another provider's state.
- `explorationProvider(providerId)`: one notifier per provider id (`NotifierProvider.family`), kept alive (see
  [Memory and expiry](#memory-and-expiry)).
- `libraryProvider`: favourite/download flags for visible items, so tiles update without rebuilding the grid.

## Exploration state

State is split into **content** and **load** ([ADR-0017](decisions/0017-pagination-model.md)); they vary independently
(e.g. content has items while load is `loadingMore`, or `error` with items still visible).

```mermaid
classDiagram
    class ExplorationState {
      providerId
      QueryState query
      int generation
      ContentState content
      LoadState load
      double scrollOffset
      DateTime lastActive
    }
    class QueryState {
      String text
      Map~String,FilterValue~ filters
      SortChoice sort
      LocalRefinements refinements
    }
    class ContentState {
      <<sealed>>
      EmptyInitial
      Items(list, hasMore)
      NoResults
    }
    class LoadState {
      <<sealed>>
      Idle
      InitialLoading
      LoadingMore
      Refreshing
      Error(kind, retryable, retryAfter)
      EndReached
    }
    ExplorationState --> QueryState
    ExplorationState --> ContentState
    ExplorationState --> LoadState
```

| Concern | Rule |
|---|---|
| Identity of an item | `(provider_id, external_id)`; list keys and library lookups use the pair |
| Query | Held per provider; editing a query creates a new draft, submitting asks Rust for a new `generation` |
| Generation | Assigned by Rust per (provider, normalized query). Every page response carries it; the notifier drops responses whose generation differs from the current one. Dart never invents generations |
| Cancel | Superseded or disposed requests are cancelled through the bridge cancel handle; a `Cancelled` error is never shown |
| Dedup/order | Done in Rust; Dart appends the page it receives |
| Errors | Kept inside `LoadState.error`; visible items stay. Retry targets only the failed page |
| Error kinds | `offline`, `rateLimited(retryAfter)`, `authRequired`, `server`, `invalidQuery` map one-to-one to UI states ([screen-inventory](../design/screen-inventory.md)) |

### Restore on provider return

Switching provider A to B to A shows A exactly as left: same items, filters, scroll position, load state, no network
request.

1. Leaving A: the explore screen saves the grid `scrollOffset` into `ExplorationState` (on scroll end and on switch).
2. B's notifier is created or restored. A's notifier stays alive in `ExplorationMemory`.
3. Returning to A: grid builds with `ScrollController(initialScrollOffset: state.scrollOffset)`; content is already in
   memory; nothing is requested. If A was in `loadingMore` when left, the in-flight request completes in the
   background and updates A's state (it is keyed to A's generation, so it cannot leak into B).
4. If A is **stale** (below) the screen shows its content and a non-blocking "Updated N minutes ago · Refresh" bar;
   it does not auto-reload and does not jump the user.

An alternative of one `IndexedStack`/branch per provider was rejected: it keeps every grid's widget tree and decoded
bitmaps alive and does not scale to a growing provider list ([ADR-0006](decisions/0006-navigation-go-router.md)).

### Memory and expiry

The numbers (5 feed sessions per provider, 500 loaded items per session, 30-minute staleness hint, memory-pressure
behaviour) have one canonical home: [provider-system](provider-system.md#expiry-and-memory-limits), mirrored in
FR-PROVIDER-008/009. This document only states how the Dart presentation state follows them
(constants in `features/explore/application/exploration_limits.dart`, tuned with profiling):

| Concern | Dart behaviour |
|---|---|
| Live states | `ExplorationMemory` keeps the notifiers of inactive providers and queries within the canonical per-provider session limit; the oldest is evicted to a **snapshot** (query, filters, sort, scrollOffset) and rebuilt by one request on return |
| Item cap | Dart holds what Rust sends, at most the canonical per-session item limit. The **head is never trimmed while it is visible** (it would shift scroll); dropped pages are only those scrolled out of view, and scroll-back re-fetches them. Under memory pressure loaded pages are dropped first, query state is kept |
| Stale | After the canonical staleness hint the screen keeps its content and shows a non-blocking "Updated N minutes ago - Refresh" bar on return; it never auto-reloads |
| Cold start | State is discarded; the provider opens fresh. Query/filter snapshot survives only through the v0.2.0 restoration of query, filters, sort, seed and scroll anchor (FR-PROVIDER-009). There is no time-based hard expiry |
| Decoded image memory | Flutter `ImageCache` cap (see [flutter-application](flutter-application.md#image-display)); not part of Riverpod state |

Rationale: DTOs are small (a few hundred bytes each); the dominant cost is decoded bitmaps, controlled by `ResizeImage`
and the image cache, not by list length. Eviction exists to bound long-lived sessions across many providers.
Cold-start persistence of results is out of scope: the Rust disk cache already makes a fresh load fast.

## Dynamic filters from capabilities

Controls are never hard-coded per provider. Rust exposes a `ProviderDescriptor` with typed capabilities and a support
level each ([providers rules](../../.agents/rules/providers.md)). The app maps it once to a `FilterSpec` (Dart view
model) and generic widgets render from it.

```mermaid
flowchart LR
    PD["ProviderDescriptor DTO"] --> Map["FilterSpec mapper (application/)"]
    Map --> Chips["Chips row (MorphChip.filter ...)"]
    Map --> Sheet["Filters sheet (MorphBottomSheet)"]
    Map --> Sort["Sort menu"]
    Map --> Cat["Category toggles"]
    Q["QueryState"] <--> Chips
    Q <--> Sheet
```

| Support level | UI treatment |
|---|---|
| `Native` | Normal control; changes the remote query |
| `LocalRefinement` | Placed in a separate "Refine loaded results" section, labelled as such; shows count of loaded items; never worded as a catalogue search |
| `RequiresAuth` | Control visible but disabled with an inline "Add API key in Settings" action; becomes `Native` when a key is configured |
| `PerItem` | Not a filter; shown on the detail screen (licence, availability) |
| `Unsupported` | Not rendered |

Control kinds the mapper must support (derived from what providers declare, not from provider names):
single-choice (sort, order), multi-toggle bitmask (categories, purity), single value with fixed palette (colour),
free text, numeric/pair (minimum resolution), list of fixed options (resolutions, aspect ratios), and **dependent**
controls (a time range that only appears when the chosen sort supports it).

Wallhaven example (from [providers research](../providers/wallhaven.md)): categories general/anime/people, purity
SFW/sketchy (NSFW as `RequiresAuth`, off by default), sort `date_added | relevance | random | views | favorites |
toplist`, order, `topRange` dependent on `toplist`, minimum resolution, exact resolutions, ratios, single colour from
29 fixed values, file type. Random sort: Rust persists the seed for the query lifetime; the UI offers "Shuffle" which
requests a new generation.

Rules:

- A control change updates `QueryState`; submission is debounced (chips apply immediately, free text on submit).
- Changing a query resets content to `EmptyInitial` with `InitialLoading` but keeps the previous items visible
  (dimmed) until the first page of the new generation arrives, to avoid flashing.
- Local refinements apply to loaded items only; Rust applies them and may look ahead a bounded number of pages
  ([pagination.md](pagination.md)); the UI shows "no more matching in loaded results" at the end.
- Adding a provider never changes UI code: a new descriptor produces a new `FilterSpec`.

## Visual pagination

The mechanics are Rust's; the UI contract:

| Aspect | Rule |
|---|---|
| Trigger | When the last visible index is within 1.5 viewport heights (about 2 grid rows on a phone) of the end and `hasMore != false`, the notifier requests the next page once |
| Coalescing | Scroll notifications only set a "near end" flag; the notifier ignores it while `LoadingMore`, `Refreshing`, `Error` or `EndReached` |
| `hasMore` unknown | Treated as "maybe more": keep trying until an empty page; then `EndReached` |
| Footer | One sliver below the grid: loading row (`MorphLoadingIndicator`) during `loadingMore`; inline error row with **Retry** and, for `rateLimited`, a countdown from `retryAfter` and disabled retry until it elapses; end row "You reached the end" (and "No more matching in loaded results" for local refinement) |
| Retry | Explicit button and automatic only through Rust's bounded backoff; never a tight loop |
| Pull to refresh | `MorphRefreshIndicator`; starts a new generation for the same query; items stay until the first page returns |
| Skeleton | `MorphSkeleton` tiles only for `InitialLoading` with no content; count equals one viewport |
| Errors with items | Banner or footer; list stays scrollable. Without items: full-screen state |
| Jump to top | Scroll-to-top affordance after 3 viewports of scrolling (does not discard content) |

## Other features' state

| Feature | State | Notes |
|---|---|---|
| wallpaper_details | `detailProvider((providerId, externalId))` family, auto-dispose | Loads full metadata; reads cached list item for instant first paint |
| favorites / collections | Streams or queries from Rust, exposed as `AsyncNotifier`; mutations call the bridge and update flags in `libraryProvider` | Optimistic toggle with rollback on error |
| downloads | Progress from a bridge stream mapped to `StreamProvider`; terminates on completion/cancel | One notification surface, no persistent service |
| settings | `AsyncNotifier` over Rust preferences; locale/theme/density/grid-density | Applied in app shell |
| color_discovery | Local picker state plus a `colorQuery` merged into `QueryState` only if the provider declares a colour capability | Library colour filter is local and says so |

## Testing

`ProviderContainer` with a fake facade; notifier tests assert: stale generation dropped, one in-flight page, error keeps
items, restore without request, eviction snapshot, capability-to-`FilterSpec` mapping per support level.

## Related

[flutter-application.md](flutter-application.md) · [pagination.md](pagination.md) · [provider-system.md](provider-system.md) ·
[interactions](../design/interactions.md) · [screen-inventory](../design/screen-inventory.md)
