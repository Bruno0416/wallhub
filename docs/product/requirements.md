# Requirements

This document is the authoritative list of functional requirements (`FR-<AREA>-NNN`) for WallHub, with stable ids, priority and target version. Ids are never renumbered; a dropped requirement is marked Deprecated. Every requirement is traced to user stories, versions and planned tests in [traceability](traceability.md); non-functional requirements are in [non-functional-requirements](non-functional-requirements.md). Nothing below is implemented yet: "target" is the planned version.

Priority: **M** = must for the target version, **S** = should (may slip one version with owner approval).
Capability support levels used below (`Native`, `LocalRefinement`, `RequiresAuth`, `PerItem`, `Unsupported`) are defined in [provider capabilities](../providers/capabilities.md).
Universal rule: any provider-dependent requirement means "when the active provider declares the capability"; the UI never shows a control the provider cannot honour (ADR-0003, P8).

## Index of areas

| Area | Ids | Count |
|---|---|---|
| [FR-EXPLORE](#fr-explore) | 001-013 | 13 |
| [FR-PAGINATION](#fr-pagination) | 001-009 | 9 |
| [FR-DETAIL](#fr-detail) | 001-011 | 11 |
| [FR-SEARCH](#fr-search) | 001-019 | 19 |
| [FR-PROVIDER](#fr-provider) | 001-013 | 13 |
| [FR-LIBRARY](#fr-library) | 001-013 | 13 |
| [FR-DOWNLOAD](#fr-download) | 001-015 | 15 |
| [FR-SETTINGS](#fr-settings) | 001-011 | 11 |
| [FR-COLOR](#fr-color) | 001-017 | 17 |
| [FR-DEVICE](#fr-device-fit-my-screen) | 001-008 | 8 |
| [FR-L10N](#fr-l10n) | 001-005 | 5 |

## FR-EXPLORE

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-EXPLORE-001 | The app opens on the Explore screen showing the default provider's feed (Wallhaven on first launch) with no account, onboarding wall or mandatory key. | M | v0.1.0 |
| FR-EXPLORE-002 | Results are shown as a scrollable thumbnail grid; tapping a tile opens the detail screen. | M | v0.1.0 |
| FR-EXPLORE-003 | The user can choose grid density (compact / standard / comfortable = more/fewer columns); the choice persists (FR-SETTINGS-005) and applies to Explore, Library and results alike. | M | v0.1.0 |
| FR-EXPLORE-004 | Progressive loading: placeholders (skeletons) with the final aspect ratio reserve space, thumbnails fade in as they arrive; no layout jumps. | M | v0.1.0 |
| FR-EXPLORE-005 | "Latest" sort is offered where the provider supports it. | M | v0.1.0 |
| FR-EXPLORE-006 | "Popular" sorts (e.g. views, favorites) are offered where the provider supports them. | M | v0.1.0 |
| FR-EXPLORE-007 | "Top rated / toplist" with the provider's time ranges is offered where supported (Wallhaven `toplist` + `topRange`). | M | v0.1.0 |
| FR-EXPLORE-008 | "Random" is offered where supported; the seed persists for the lifetime of the query so pages do not repeat; an explicit "shuffle again" creates a new seed and query generation. | M | v0.1.0 |
| FR-EXPLORE-009 | Provider categories are offered as chips/filters where the provider declares them. | M | v0.1.0 |
| FR-EXPLORE-010 | The list of sorts is exactly the active provider's declared sorts, with the provider's default preselected. | M | v0.1.0 |
| FR-EXPLORE-011 | Manual refresh (pull-to-refresh and an explicit action) starts a new query generation; current results stay visible until the new first page arrives or fails. | M | v0.1.0 |
| FR-EXPLORE-012 | Explicit loading, empty, no-results, error (typed: offline, rate limited, auth required/unauthorized, server, invalid query) and offline states exist for every list, each with a clear message and, where meaningful, a retry action. | M | v0.1.0 |
| FR-EXPLORE-013 | The Explore app bar always shows the active provider's name and visual id; where the provider requires credit, attribution is shown in detail (FR-DETAIL-007) and in settings (FR-SETTINGS-009). | M | v0.1.0 |

## FR-PAGINATION

Mechanics are specified in [pagination](../architecture/pagination.md) and ADR-0017; this section fixes the user-visible behaviour.

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-PAGINATION-001 | Pagination state (cursor/page/offset/seed, loaded items, end state) is independent per provider and per normalized query; switching provider or query never resets another's pagination. | M | v0.1.0 |
| FR-PAGINATION-002 | Infinite scroll loads the next page when the user nears the end of the loaded items; at most one request per (provider, query generation, page) is in flight and scroll events are coalesced. | M | v0.1.0 |
| FR-PAGINATION-003 | Responses belonging to an outdated query generation are discarded and never rendered. | M | v0.1.0 |
| FR-PAGINATION-004 | Items are deduplicated by `(provider_id, external_id)` across pages of the same query. | M | v0.1.0 |
| FR-PAGINATION-005 | A page failure keeps already visible items; an inline retry targets only the failed page with backoff; `Retry-After`/429 and provider quotas are respected with no tight retry loop. | M | v0.1.0 |
| FR-PAGINATION-006 | When local refinement leaves a page empty, loading continues with a bounded look-ahead, then shows "no more matching in loaded results" (never "end of catalogue"). | M | v0.1.0 |
| FR-PAGINATION-007 | End-of-results is communicated using the provider's model: known (`last_page`/total), inferred (short or empty page), or capped (e.g. Alpha Coders 200-page personal cap, shown as a limit, not as the end of the catalogue). | M | v0.1.0 (capped: v0.2.0) |
| FR-PAGINATION-008 | Providers without paging (static, none) show their full list or capped list in one load, without a loading-more affordance. | S | v0.3.0 |
| FR-PAGINATION-009 | Scroll position and loaded pages of a query are retained while the user stays in the app session (see FR-PROVIDER-008). | M | v0.1.0 |

## FR-DETAIL

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-DETAIL-001 | A detail screen shows a large preview, with the thumbnail displayed first and the better preview replacing it. | M | v0.1.0 |
| FR-DETAIL-002 | Fullscreen view hides system chrome/app bars, toggled by tap; back returns to detail. | M | v0.1.0 |
| FR-DETAIL-003 | Zoom: pinch and double-tap zoom with pan inside bounds, in fullscreen (InteractiveViewer). | M | v0.1.0 |
| FR-DETAIL-004 | Detail shows resolution, aspect ratio, file format and file size when the provider supplies them, and says "unknown" otherwise. | M | v0.1.0 |
| FR-DETAIL-005 | Detail shows the provider of origin (name + visual id) for every item, remote or local. | M | v0.1.0 |
| FR-DETAIL-006 | Detail offers "Open original post" opening the provider's page in the browser/app. | M | v0.1.0 |
| FR-DETAIL-007 | Detail shows attribution/credit required by the provider (author, licence, credit link) when available; v0.1.0 shows what Wallhaven exposes; per-item attribution for per-item licensed providers is [v0.3.0](../roadmap/v0.3.0.md). | M | v0.1.0 / v0.3.0 |
| FR-DETAIL-008 | Detail shows the item's tags (when exposed) as tappable chips that start a search on the same provider. | S | v0.1.0 |
| FR-DETAIL-009 | Detail shows the dominant/provider colours as chips that start a colour search (FR-COLOR-009). | S | v0.1.0 |
| FR-DETAIL-010 | Detail exposes the actions: download (FR-DOWNLOAD-001), favorite, add to folder, related wallpapers (FR-SEARCH-012), open original post. | M | v0.1.0 |
| FR-DETAIL-011 | Detail shows the "fit my screen" badge and crop preview (FR-DEVICE-004, FR-DEVICE-005). | M | v0.1.0 |

## FR-SEARCH

| ID | Requirement | Cap. used | Pri | Target |
|---|---|---|---|---|
| FR-SEARCH-001 | Free-text search using the provider's native query where supported. | text search | M | v0.1.0 |
| FR-SEARCH-002 | Search by tags; tapping a tag anywhere starts a tag search on the active provider. | text/tag | M | v0.1.0 |
| FR-SEARCH-003 | Include and exclude terms (e.g. Wallhaven `+tag`, `-tag`) where supported; hidden otherwise. | include/exclude | M | v0.1.0 |
| FR-SEARCH-004 | Minimum resolution filter. | min resolution | M | v0.1.0 |
| FR-SEARCH-005 | Exact resolution filter (one or more). | exact resolution | M | v0.1.0 |
| FR-SEARCH-006 | Orientation filter (portrait / landscape / square). | orientation | M | v0.1.0 |
| FR-SEARCH-007 | Aspect-ratio filter. | aspect ratio | M | v0.1.0 |
| FR-SEARCH-008 | File-format filter (e.g. jpg, png). | file format | M | v0.1.0 |
| FR-SEARCH-009 | Colour filter (details FR-COLOR). | colour | M | v0.1.0 |
| FR-SEARCH-010 | Category filter using the provider's own categories. | categories | M | v0.1.0 |
| FR-SEARCH-011 | Sensitive-content (purity) filter per provider availability and configuration: off by default, NSFW only when the provider allows it and credentials are configured. | sensitive | M | v0.1.0 |
| FR-SEARCH-012 | Related wallpapers from the detail screen where supported (Wallhaven `like:<id>`). | related | M | v0.1.0 |
| FR-SEARCH-013 | Search history per provider, with delete-one and clear-all; stored locally. | local | M | v0.1.0 |
| FR-SEARCH-014 | Saved searches (query + filters + sort) per provider, with rename and delete. | local | S | v0.2.0 |
| FR-SEARCH-015 | Each active filter is a removable chip; removing one re-runs the query once. | all | M | v0.1.0 |
| FR-SEARCH-016 | "Reset all" clears query, filters and sort back to provider defaults in one action. | all | M | v0.1.0 |
| FR-SEARCH-017 | Search state (query, filters, sort, seed) is independent per provider; nothing is translated or carried between providers. | - | M | v0.1.0 |
| FR-SEARCH-018 | Controls are rendered only from the provider's declared capabilities; a `LocalRefinement` control is labelled as refining loaded results, never as searching the whole catalogue; an `Unsupported` control is not shown; a `RequiresAuth` control is shown disabled with the reason when credentials are missing. | - | M | v0.1.0 |
| FR-SEARCH-019 | Searches that change the result set always start a new query generation (FR-PAGINATION-003). | - | M | v0.1.0 |

Detailed provider mapping of each filter is in [provider capabilities](../providers/capabilities.md).

## FR-PROVIDER

The "provider selection drawer" is the navigation drawer listing available providers. State-preservation values are product-level expectations (hypotheses to validate in M9, see [v0.1.0](../roadmap/v0.1.0.md)); mechanics belong to [provider-system](../architecture/provider-system.md) and [pagination](../architecture/pagination.md).

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-PROVIDER-001 | A navigation drawer lists every released provider with its name and a visual identifier (icon/monogram). | M | v0.1.0 |
| FR-PROVIDER-002 | The drawer shows which provider is currently selected. | M | v0.1.0 |
| FR-PROVIDER-003 | The drawer shows whether a provider is configured (credentials present when optional/required). | M | v0.1.0 |
| FR-PROVIDER-004 | The drawer indicates when a provider requires authentication/credentials to work or to unlock features (e.g. Alpha Coders: required; Wallhaven: optional for sensitive content). | M | v0.1.0 |
| FR-PROVIDER-005 | Each drawer entry gives access to that provider's settings (credentials, content preferences). | M | v0.1.0 |
| FR-PROVIDER-006 | Exactly one remote provider is active in the exploration context; there is no "All providers" entry. | M | v0.1.0 |
| FR-PROVIDER-007 | On switch, the screen updates: content, search field, chips, filters, sorts, categories, pagination, authentication info, available actions, and empty/error states, all from the new provider's capabilities. | M | v0.1.0 |
| FR-PROVIDER-008 | Per-provider state is preserved while switching: query, filters, sort, results, page/offset/cursor, seed, scroll position, load/error state, last-refresh info. | M | v0.1.0 (in-memory) / v0.2.0 (restore after process death) |
| FR-PROVIDER-009 | Preserved state has expiry and memory limits (product expectations below). | M | v0.1.0 |
| FR-PROVIDER-010 | The default provider (Wallhaven initially) is user-configurable and is selected at launch. | M | v0.1.0 |
| FR-PROVIDER-011 | Only released, approved providers appear; conditional providers stay hidden until their gating decisions are closed. | M | v0.1.0 |
| FR-PROVIDER-012 | A provider that is unavailable (offline, auth invalid, API change, domain migration) shows a typed error state in its own context and never affects other providers' state. | M | v0.1.0 |
| FR-PROVIDER-013 | Adding a provider requires no change to generic UI features; only a provider module, its descriptor and fixtures (NFR-MAINTAINABILITY-001). | M | v0.2.0 (validated) |

**Preservation expectations (FR-PROVIDER-008 / 009)**

- Per provider, the app keeps the active query snapshot in memory: query, filters, sort, seed, page cursor, scroll anchor, load/error state, last-refresh timestamp and the loaded items metadata (not full images; thumbnails are in the disk cache).
- Up to **5** query snapshots per provider (LRU) and at most **500 loaded items** per snapshot; beyond that, the oldest loaded pages are dropped from memory and re-fetched on scroll-back (hypothesis).
- A snapshot older than **30 minutes** is shown with an "updated N min ago" hint and is refreshed on the user's pull-to-refresh; it is never silently replaced while the user is looking at it (hypothesis).
- Under memory pressure the app drops loaded pages first and keeps query/filters/sort/seed.
- v0.1.0: state lives for the app session. v0.2.0 adds restoration of query, filters, sort, seed and scroll anchor after process death (results are refetched).

## FR-LIBRARY

The library is the only place where items from several providers appear in one list ([ADR-0003](../architecture/decisions/0003-single-active-provider.md) §5). Mechanics: [local-library](../architecture/local-library.md), [schema](../data/schema.md).

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-LIBRARY-001 | Add/remove a wallpaper to favorites from grid and detail. | M | v0.1.0 |
| FR-LIBRARY-002 | Create, rename, delete custom folders; deleting a folder never deletes the wallpapers or files. | M | v0.1.0 |
| FR-LIBRARY-003 | A wallpaper can be in several folders and in favorites at once. | M | v0.1.0 |
| FR-LIBRARY-004 | Library sorting (date added, name/id, provider, resolution) chosen by the user. | M | v0.1.0 |
| FR-LIBRARY-005 | Local queries: filter the library by provider of origin, folder, favorites, downloaded state, orientation/resolution, and text over stored metadata; always labelled as local. | M | v0.1.0 |
| FR-LIBRARY-006 | Download history lists past downloads with date, origin and result, and can be cleared. | M | v0.1.0 |
| FR-LIBRARY-007 | Every library item displays its provider of origin (visual id + name in detail). | M | v0.1.0 |
| FR-LIBRARY-008 | Unavailable content (removed at origin, provider disabled, offline) keeps its stored metadata and cached thumbnail, is marked "unavailable at origin" and never crashes or silently disappears. | M | v0.1.0 |
| FR-LIBRARY-009 | The library works fully offline for local data (browse, sort, query, open downloaded files, manage folders). | M | v0.1.0 |
| FR-LIBRARY-010 | Library stores a snapshot of each item's metadata (title/id, source URL, dimensions, tags where available, attribution) when it is saved. | M | v0.1.0 |
| FR-LIBRARY-011 | Duplicate detection within the library by `(provider_id, external_id)` (prevents double entries). | M | v0.1.0 |
| FR-LIBRARY-012 | Cross-provider duplicate hints by content checksum for downloaded files (shown, never auto-merged). | S | v0.2.0 |
| FR-LIBRARY-013 | Empty library and empty folder states explain how to add items. | M | v0.1.0 |

## FR-DOWNLOAD

Mechanics: [downloads](../architecture/downloads.md).

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-DOWNLOAD-001 | Download the original file when the provider offers it and authorizes it; otherwise offer the best authorized variant and say so. | M | v0.1.0 |
| FR-DOWNLOAD-002 | Show progress (bytes/percent when known) for each active download. | M | v0.1.0 |
| FR-DOWNLOAD-003 | The user can cancel an active download; partial data is removed. | M | v0.1.0 |
| FR-DOWNLOAD-004 | The user can retry a failed or cancelled download. | M | v0.1.0 |
| FR-DOWNLOAD-005 | Duplicate detection before download: warn if the same `(provider_id, external_id)` is already downloaded and let the user cancel or download again. | M | v0.1.0 |
| FR-DOWNLOAD-006 | The destination is compatible with Android's storage rules, needs no broad storage permission, and is visible to the user's gallery/file manager. | M | v0.1.0 |
| FR-DOWNLOAD-007 | File type validation: content must be an image whose detected type matches the expected type; mismatches are rejected. | M | v0.1.0 |
| FR-DOWNLOAD-008 | Size validation: received bytes equal the announced length; and are within sane limits; otherwise the download fails and is cleaned. | M | v0.1.0 |
| FR-DOWNLOAD-009 | Out-of-space is detected and reported with a specific message; no partial files remain. | M | v0.1.0 |
| FR-DOWNLOAD-010 | Safe write: data goes to a temporary file and is moved into place only after validation succeeds. | M | v0.1.0 |
| FR-DOWNLOAD-011 | Incomplete or orphaned temporary files are cleaned on next start and on cache clear. | M | v0.1.0 |
| FR-DOWNLOAD-012 | Download metadata is kept in SQLite: provider, external id, source URL, resolution, format, size, checksum, attribution/licence text if any, timestamp, destination reference. | M | v0.1.0 |
| FR-DOWNLOAD-013 | Downloads are always user-initiated and one wallpaper at a time (queue of user taps allowed); no catalogue/bulk download feature exists. | M | v0.1.0 |
| FR-DOWNLOAD-014 | Download preferences: destination folder name, file-name template (provider-id-based), Wi-Fi-only toggle. | S | v0.1.0 |
| FR-DOWNLOAD-015 | Per-item download rights validation (`PerItem` licences, `is_downloadable`) blocks or warns before download. | M | v0.4.0 (earlier for providers that need it) |

## FR-SETTINGS

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-SETTINGS-001 | Choose the default provider (FR-PROVIDER-010). | M | v0.1.0 |
| FR-SETTINGS-002 | Per-provider credentials: enter, replace, remove, test; stored in Keystore-backed secure storage; never shown in full after saving. | M | v0.1.0 |
| FR-SETTINGS-003 | Content preferences per provider (e.g. sensitive-content toggle, off by default; shown only if the provider supports it). | M | v0.1.0 |
| FR-SETTINGS-004 | Appearance: light, dark, system. | M | v0.1.0 |
| FR-SETTINGS-005 | Grid density. | M | v0.1.0 |
| FR-SETTINGS-006 | Download preferences (FR-DOWNLOAD-014). | S | v0.1.0 |
| FR-SETTINGS-007 | Cache management: show cache size, clear thumbnail cache, set a size cap. | M | v0.1.0 |
| FR-SETTINGS-008 | Privacy section: states that there is no account, no telemetry and what is stored locally; clear search history, clear download history, clear all local data. | M | v0.1.0 |
| FR-SETTINGS-009 | About: app version, build, open-source licences, provider attributions and credits. | M | v0.1.0 |
| FR-SETTINGS-010 | Language selector (FR-L10N-003). | M | v0.1.0 |
| FR-SETTINGS-011 | Fit-my-screen device override (FR-DEVICE-002). | S | v0.1.0 |

## FR-COLOR

Engine mechanics: [color-engine](../architecture/color-engine.md) (written in WallHub, ADR-0021). Exactness legend: **Exact** = deterministic, fully specified; **Heuristic** = deterministic but dependent on tunable thresholds or extraction algorithm; **Provider** = depends on the provider's own colour data.

| ID | Requirement | Exactness | Pri | Target |
|---|---|---|---|---|
| FR-COLOR-001 | Enter a colour as HEX (`#RRGGBB`, `RRGGBB`, with validation). | Exact | M | v0.1.0 |
| FR-COLOR-002 | Enter a colour as RGB (three 0-255 fields). | Exact | M | v0.1.0 |
| FR-COLOR-003 | Visual picker: swatch row plus a colour wheel (hue ring, saturation/value square, brightness slider; built in-app). | - | M | v0.1.0 |
| FR-COLOR-004 | Recent colours (last 12, local). | Exact | M | v0.1.0 |
| FR-COLOR-005 | Saved palettes (named lists of colours), local. | - | S | v0.3.0 |
| FR-COLOR-006 | Dominant-colour extraction from cached thumbnails/previews, in Rust, off the UI isolate. | Heuristic | S | v0.2.0 |
| FR-COLOR-007 | Perceptual similarity: distance between colours in a perceptual space (metric fixed in color-engine doc); used for nearest-colour mapping and local refinement. | Exact (metric) | M | v0.1.0 |
| FR-COLOR-008 | Provider colour adaptation: for providers with a closed colour set (Wallhaven's 29 values) the chosen colour is mapped to the nearest allowed value; the UI shows the mapped colour and says "nearest available colour". | Exact mapping, approximate result | M | v0.1.0 |
| FR-COLOR-009 | Local refinement: results loaded from the provider are re-ranked/filtered by distance between the chosen colour and the item's colours (Wallhaven `colors[]`), labelled as refining loaded results. | Provider + Exact metric | M | v0.1.0 |
| FR-COLOR-010 | Classification AMOLED (mostly near-black pixels, pure-black share above threshold). | Heuristic | S | v0.3.0 |
| FR-COLOR-011 | Classification dark / light (luminance distribution). | Heuristic | S | v0.3.0 |
| FR-COLOR-012 | Classification vibrant / pastel (chroma and lightness bands). | Heuristic | S | v0.3.0 |
| FR-COLOR-013 | Classification monochrome (hue spread below threshold). | Heuristic | S | v0.3.0 |
| FR-COLOR-014 | Classification warm / cool (hue of dominant colours). | Heuristic | S | v0.3.0 |
| FR-COLOR-015 | Classification high contrast (luminance spread). | Heuristic | S | v0.3.0 |
| FR-COLOR-016 | "Similar colours": items whose palettes are close to the selected item's palette (within the current local set or one provider's loaded results; never cross-provider remote). | Heuristic | S | v0.3.0 |
| FR-COLOR-017 | Precomputed palettes for static catalogues (CalyxOS, SVS) used for instant colour search in those providers. | Heuristic | S | v0.3.0 |

Classification thresholds are hypotheses to be calibrated on a sample set in v0.3.0 and documented in the colour-engine doc before shipping. Classifications are shown as "tags computed on your device", never as provider data.

## FR-DEVICE (fit my screen)

"Fit my screen" estimates how well a wallpaper suits the user's device. It is advisory: it never modifies, crops or re-encodes the downloaded file (X11).

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-DEVICE-001 | Read the device's screen resolution (physical pixels, portrait orientation) and aspect ratio at start. | M | v0.1.0 |
| FR-DEVICE-002 | Manual override of the device resolution (for foldables, split use or preference). | S | v0.1.0 |
| FR-DEVICE-003 | Compute for each item with known dimensions: crop %, upscaling factor and resulting quality, using the formulas in the specification below. | M | v0.1.0 |
| FR-DEVICE-004 | Classify as Perfect / Excellent / Compatible / Flexible / Any using the crop thresholds below. | M | v0.1.0 |
| FR-DEVICE-005 | Show the class badge in detail with a visual crop preview (what remains visible on the screen) and the upscaling/quality note. | M | v0.1.0 |
| FR-DEVICE-006 | A "Fits my screen" filter with selectable tolerance: sent to the provider natively when it supports minimum resolution/ratio (Wallhaven `atleast`; `ratios` only for verified ratios, portrait ratios are local until verified), refined locally on loaded results otherwise and labelled accordingly. | M | v0.1.0 |
| FR-DEVICE-007 | The computation considers original resolution, device resolution, aspect ratio, upscaling need, crop percentage, orientation and resulting quality. | M | v0.1.0 |
| FR-DEVICE-008 | The result is never persisted as provider data; it is recomputed from dimensions (local cache of the result is allowed). | S | v0.1.0 |

### Specification (hypotheses to validate on real devices in M6/M9)

Notation: device display `Wd x Hd` in physical pixels, portrait (Wd < Hd); image `Wi x Hi`; aspect `a = W/H`.
The wallpaper is assumed shown as a static, centre-cropped "cover" fit (the usual launcher behaviour; scrolling-wallpaper launchers are out of scope for the estimate).

1. Cover scale: `s = max(Wd/Wi, Hd/Hi)`. The scaled image is `s*Wi x s*Hi` and always covers the display.
2. Visible fraction: `v = (Wd*Hd) / (s^2 * Wi * Hi)`. Crop fraction: `c = 1 - v`.
3. Closed form, independent of resolution: `c = 1 - min(ai, ad) / max(ai, ad)`, with `ai = Wi/Hi`, `ad = Wd/Hd`. Orientation mismatches (landscape image on a portrait device) fall out of the same formula as a large crop.
4. Upscale need: `s > 1` means the image must be enlarged by `s`; `s <= 1` means it is downscaled (sharp).
5. Effective pixels shown: `Wd*Hd / s^2` of the source pixels (the source resolution actually used).
6. Quality note from `s` (hypothesis): `s <= 1.00` sharp; `1.00 < s <= 1.25` very slight softening; `1.25 < s <= 2.00` visibly soft; `s > 2.00` poor.
7a. Exact arithmetic: compute `c` with exact integer/rational arithmetic (cross-multiplication of `Wi*Hd` against `Hi*Wd`), never with floating-point equality. Class boundaries are inclusive at exactly 3%, 10%, 25% and 40% (the lower class wins).
7. Class from `c` (hypothesis): Perfect `c <= 3%`; Excellent `3% < c <= 10%`; Compatible `10% < c <= 25%`; Flexible `25% < c <= 40%`; Any `c > 40%`.
8. Ranking inside "Fits my screen": by class, then by quality note, then by provider order. Upscale never changes the class, only the quality note (an `s > 2` item in class Perfect is shown as Perfect with a "low resolution" warning).

**Worked example A: device 1080x2400 (ad = 0.45, 9:20)**

| Image | ai | s | Visible v | Crop c | Upscale | Class | Quality |
|---|---|---|---|---|---|---|---|
| 1920x1080 (16:9) | 1.778 | 2.222 | 25.3% | 74.7% | 2.22x | Any | poor |
| 3840x2160 (16:9) | 1.778 | 1.111 | 25.3% | 74.7% | 1.11x | Any | very slight softening |
| 1080x1920 (9:16) | 0.5625 | 1.250 | 80.0% | 20.0% | 1.25x | Compatible | very slight softening |
| 1440x2560 (9:16) | 0.5625 | 0.9375 | 80.0% | 20.0% | none (0.94x) | Compatible | sharp |
| 2160x3840 (9:16) | 0.5625 | 0.625 | 80.0% | 20.0% | none | Compatible | sharp |
| 1080x2400 (9:20) | 0.45 | 1.000 | 100% | 0% | none | Perfect | sharp |

Derivation for 1440x2560: `s = max(1080/1440, 2400/2560) = max(0.75, 0.9375) = 0.9375`; scaled `1350x2400`; `v = 2,592,000 / (0.8789 * 3,686,400) = 0.80`; `c = 20%`. Equivalent: `1 - 0.45/0.5625 = 0.20`.

**Worked example B: crop % between common portrait ratios (image aspect x device aspect)**

| Image \ Device | 9:16 | 9:18 | 9:19.5 | 9:20 |
|---|---|---|---|---|
| 9:16 (0.5625) | 0% Perfect | 11.1% Compatible | 17.9% Compatible | 20.0% Compatible |
| 9:18 (0.5000) | 11.1% Compatible | 0% Perfect | 7.7% Excellent | 10.0% Excellent |
| 9:19.5 (0.4615) | 17.9% Compatible | 7.7% Excellent | 0% Perfect | 2.5% Perfect |
| 9:20 (0.4500) | 20.0% Compatible | 10.0% Excellent | 2.5% Perfect | 0% Perfect |

(Boundary: exactly 10.0% is Excellent because the upper bound is inclusive.)

Planned boundary tests (group `T-RU-FIT-TABLE`, [traceability](traceability.md)); each uses exact rational arithmetic:

| Image | Device | Exact c | Expected class |
|---|---|---|---|
| 9:18 | 9:20 | 1/10 | Excellent |
| 970x1000 | 1000x1000 | 3/100 | Perfect |
| 3:4 | 9:16 | 1/4 | Compatible |
| 1:1 | 3:5 | 2/5 | Flexible |
| 1080x2160 | 1080x2400 | 1/10 | Excellent (same class at any scale) |
| 901x1800 | 900x2000 | 1 - 810/901 = 91/901 (just above 1/10) | Compatible |

Open points: whether to expose thresholds as user setting (default no); whether to consider the Android launcher's parallax/scrolling mode; how foldables report display metrics. Tracked in [open questions](../project/open-questions.md).

## FR-L10N

| ID | Requirement | Pri | Target |
|---|---|---|---|
| FR-L10N-001 | UI strings are localized through Android string resources with English (default) and Spanish; no hard-coded user-visible strings. | M | v0.1.0 |
| FR-L10N-002 | The app detects the system language at start and uses it when supported; otherwise English. | M | v0.1.0 |
| FR-L10N-003 | Manual selector: System default / English / Espanol; the choice persists and applies immediately without restart. | M | v0.1.0 |
| FR-L10N-004 | Numbers, dates, byte sizes and plurals follow the selected locale. | M | v0.1.0 |
| FR-L10N-005 | Provider-supplied text (titles, tags, credits) is shown as received and not machine-translated. | M | v0.1.0 |

## Deprecated

None.

## Related

[Traceability](traceability.md) - [User stories](user-stories.md) - [NFRs](non-functional-requirements.md) - [Provider capabilities](../providers/capabilities.md) - [Roadmap](../roadmap/overview.md)
