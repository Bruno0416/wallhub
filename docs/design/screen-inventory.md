# Screen inventory

Every screen and its states. Target versions follow [`docs/roadmap/overview.md`](../roadmap/overview.md); everything
here is planned, nothing is implemented. Layout and navigation: [information-architecture](information-architecture.md).

## State vocabulary

| State | Meaning | Mapping |
|---|---|---|
| Loading | First load, no content | `LoadState.initialLoading` with `EmptyInitial` |
| Ready | Content shown, possibly with background loading | `Items` + any non-error load state |
| Empty | Valid query/screen with nothing | `NoResults` (remote) or empty library |
| Error | Unexpected failure (server, invalid query) | `LoadState.error(server\|invalidQuery)` |
| Offline | No connectivity | `error(offline)` |
| Auth required | Provider or capability needs an API key / is rejected (401) | `error(authRequired)` |
| Rate limited | 429 or local limiter | `error(rateLimited, retryAfter)` |

Common rules: errors with existing items keep the items and show an inline banner or footer; without items they use a
full-screen state with an icon, one-sentence cause, and one primary action. Copy is localized and never exposes keys,
URLs with credentials or raw exceptions. Offline never blocks library screens.

## Screens

### Explore (feed + search)

Active provider feed with search bar, chips row, grid, footer ([interactions](interactions.md)).

| State | Presentation |
|---|---|
| Loading | Skeleton grid, one viewport; app bar and search bar already usable |
| Ready | Grid; footer reflects `loadingMore` / `error` / `endReached` |
| Empty | "No wallpapers for these filters" with Clear filters; for local refinement: "No more matching in loaded results" with "Load more pages" and Clear refinement |
| Error | Full-screen if no items: retry. With items: footer retry |
| Offline | Cached first pages (if Rust has them) show with an "Offline" banner; otherwise full-screen with Retry; library shortcut |
| Auth required | Explains which capability or provider needs a key; button "Open settings"; never a login form here |
| Rate limited | Banner with countdown from `retryAfter`; items stay; retry disabled until elapsed |

### Provider drawer

Ready only, plus per-row status (key set / key required / rate limited / offline unknown) and, for providers with settings, a
trailing settings action (FR-PROVIDER-005). See
[information-architecture](information-architecture.md#provider-drawer). If descriptors fail to load: bootstrap error.

### Filters sheet

Bottom sheet with sections generated from capabilities: Sort, Categories, Purity (with auth gate), Resolution,
Ratio, Colour, plus "Refine loaded results" section. States: ready; disabled-with-hint for `RequiresAuth`; empty
section hidden; "Apply" and "Reset". No loading/error of its own.

### Wallpaper details

| State | Presentation |
|---|---|
| Loading | Preview from cached thumbnail immediately; metadata skeleton lines |
| Ready | Large preview, actions row (favourite, folder, download, open source), metadata (resolution, size, file type, colours, tags, provider, uploader/author if known, licence/attribution when provided), related action |
| Error | Preview stays; metadata area shows retry |
| Offline | Local data and preview only; Download disabled with reason |
| Auth required | NSFW or restricted item: explains key requirement |
| Rate limited | Metadata retry countdown |
| Not found | "This wallpaper is no longer available" with Back (also for bad deep links) |

### Fullscreen viewer

Ready (zoom/pan, transient chrome); loading full resolution (thin progress indicator over the preview); error
(keep preview, "Could not load full resolution", retry). No offline state beyond cached file.

### Library: Favourites

Ready (grid with provider badge on each tile), empty ("Nothing saved yet" with Explore button), selection mode.
No remote states. Items whose remote source vanished still open from local data.

### Library: Collections

List of folders (name, count, preview mosaic); ready, empty ("Create your first collection"), create/rename/delete
dialogs; folder view = grid like Favourites, with empty state and provider badges.

### Library: Downloads

Rows with progress. States per item: queued, downloading (progress), paused/failed (retry), completed (open, share, delete
file, delete record). Empty: "No downloads yet". Offline: queued items wait with "Waiting for network".
Rate limited: item waits with countdown.

### Colours

Picker (swatches + custom), results grid. Scope label states "Searching <provider>" (only if capability) or
"In your library". Empty result and unsupported-colour states ("This provider cannot search by colour; showing library
only"), plus loading/error/offline/rate-limited as Explore when remote.

### Settings

Sections: Language (system/English/Spanish), Appearance (theme mode, density), Grid (columns, density), Providers
(per-provider API key set/replace/remove, status, content filters), Storage (cache size, clear), About and licences.
States: ready; key validation (checking/valid/invalid/rate limited/offline); destructive confirmations only for clearing data.

### Bootstrap error

Blocking screen if the Rust core cannot start (storage cannot open, migration failure): cause in one sentence, Retry,
and "Copy diagnostics" (redacted). Not dismissible.

### Secondary surfaces

| Surface | States |
|---|---|
| Add-to-folder sheet | ready, empty (offers create), creating |
| Snackbars | success with Undo (favourite removed, folder deleted), download started/completed, errors with Retry |
| Licences page | ready (Fluent System Icons MIT licence, Google Sans Flex OFL, Rust crates; see [dependency-strategy](../architecture/dependency-strategy.md)) |

## Requirements coverage

Explore: FR-EXPLORE, FR-PAGINATION; search/filters: FR-SEARCH; provider: FR-PROVIDER; details/viewer: FR-DETAIL, FR-DEVICE;
library: FR-LIBRARY; downloads: FR-DOWNLOAD; colours: FR-COLOR; settings: FR-SETTINGS, FR-L10N. Exact ids in
[`docs/product/requirements.md`](../product/requirements.md).

## Related

[interactions.md](interactions.md) · [state-management](../architecture/state-management.md)
