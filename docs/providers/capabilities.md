# Provider capabilities matrix

This document defines the WallHub capability levels and maps each provider's verified features onto them, so the UI, the query builders and the tests all derive from one table. The matrix reflects the provider research of 2026-12-10; cells marked "?" are uncertain and carried over from the provider documents. The authoritative runtime definition is each provider's `ProviderDescriptor` ([provider system](../architecture/provider-system.md)).

## Support levels

| Level | Meaning | UI behaviour |
|---|---|---|
| Native | The provider API honours it server-side over the whole catalogue | Control shown, sent to the API |
| LocalRefinement | WallHub applies it to already-fetched results only | Control shown with label "Refining loaded results"; never presented as whole-catalogue search; bounded look-ahead ([FR-PAGINATION-006](../product/requirements.md#fr-pagination)) |
| RequiresAuth | Available only with credentials | Shown disabled with a reason when credentials are missing |
| PerItem | Depends on each item (licence, downloadability, mature flag) | Evaluated per item at display and download time |
| Unsupported | Not available and not emulated | Control not shown |

`Indexed` (filters over a complete local index of a curated catalogue) existed from v0.3.0 to v0.4.x and was removed in v0.5.0 with the last curated catalogue (D-0501). A feature may combine levels, e.g. `Native + RequiresAuth` (Wallhaven NSFW) or `LocalRefinement` after a native partial filter.

## Search and filter capabilities

As implemented in v0.7.0 (2026-12-12), from the descriptors in code. Only Wallhaven and Alpha
Coders are active; NASA SVS, Wallpapers.com, ArtPexels and NexWall were retired in v0.5.0
(D-0501, see their documents) and CalyxOS in v0.4.0.

| Capability | Wallhaven | Alpha Coders |
|---|---|---|
| Free text | Native | Native |
| Min resolution / ratios | Native | Native |
| Orientation | Native | Native |
| Fit my screen | LocalRefinement | LocalRefinement |
| Colour / palette | Native / LocalRefinement | LocalRefinement / LocalRefinement |
| Sorts | see below | see below |
| Tag search (`tag_id_filter`) / suggestions | Native (`id:N`) / Native | Native (`/tags/{id}`) / Native (`/tags?term=`) |
| Hidden tags (`tag_exclusion`, v0.7.0) | Native (`-tag`, first 30; not with `id:N`) | LocalRefinement (listing tags) |
| Pagination | Page (24) | Page (30, a raw page with fewer than 30 items ends the list), 200-page cap |
| Authentication | Optional key | Required key |
| Download (`DownloadAuthorization`) | Authorized | Authorized |
| Attribution | Source page | Source page |

`DownloadAuthorization` keeps its `PendingPermission` and `DisplayOnly` variants for future
providers (DeviantArt). Capability fields that only retired providers declared were removed in
v0.5.0: `tone_classes`, `collections`, `curated_catalog`, `keyword_search`, `result_limit`,
`daily_pick`, `keyless_preview`, `min_query_chars` (serde ignores them in older JSON). The sorts
`Downloads` and `Oldest` stay in `SortKey` because stored searches and sessions may name them.

The table below is the original research matrix (2026-12-10, history); the table above and the
provider documents are current.

| Capability | Wallhaven (v0.1.0) | Alpha Coders (v0.2.0) | CalyxOS (v0.3.0) | NASA SVS (v0.3.0) | Wallpapers.com (v0.4.0, cond.) | DeviantArt (v0.5.0, cond.) |
|---|---|---|---|---|---|---|
| Free text | Native (`q`) | Native (`/search?term=`, max 128 chars) | LocalRefinement (local index) | Native (`search=`) then curated | Unsupported (keyword slug only) | Native via tag (`browse/tags`, `tag` required) |
| Tags | Native (tag names, `id:` exact) | Native (`/tags/{id}`, `/tags?term=`) | LocalRefinement (`tags` field) | LocalRefinement (curated keywords) | Native as keyword slug | Native (tag browse) |
| Include/exclude terms | Native (`+tag`, `-tag`) | Unsupported | Unsupported | Unsupported | Unsupported | Unsupported |
| Minimum resolution | Native (`atleast`) | Native (`width`+`height`, `operator=min`) | LocalRefinement (dimensions missing in JSON, ? known after index) | LocalRefinement (curated file sizes) | Unsupported | LocalRefinement (from `content` dimensions) |
| Exact resolution | Native (`resolutions` list) | Native (`operator=equal`) | LocalRefinement | LocalRefinement | Unsupported | LocalRefinement |
| Orientation | LocalRefinement (no parameter; Native through a `ratios` list only if portrait ratios are verified) | Native (`content_type` wallpaper vs mobile_wallpaper, plus ratio range) | LocalRefinement | PerItem (desktop vs phone file pairs) | Unsupported (? `q=mobile`) | LocalRefinement |
| Aspect ratio | Native (`ratios` list; portrait ratios `LocalRefinement` until verified) | Native (`min_ratio`+`max_ratio`) | LocalRefinement | LocalRefinement | Unsupported | LocalRefinement |
| File format | Native (`type:` in `q`, png/jpg) | LocalRefinement (`file_type` per item) | LocalRefinement | LocalRefinement | Unsupported | LocalRefinement |
| Colour | Native (single value of 29) + LocalRefinement (item `colors[]`) | LocalRefinement (extraction, v0.2.0) | LocalRefinement (precomputed palettes, v0.3.0) | LocalRefinement (precomputed palettes) | Unsupported | LocalRefinement |
| Categories | Native (bitmask general/anime/people) | Unsupported (tags only; no category listing endpoint) | Unsupported (tags) | Unsupported | Unsupported (`type` enum is content type, not category) | Unsupported (topics endpoints exist, not planned) |
| Sensitive content | Native purity bitmask; NSFW = RequiresAuth | Unsupported (family-friendly only) | Unsupported (none) | Unsupported (none) | Unsupported (nothing documented) | PerItem (`is_mature`) + RequiresAuth |
| Related | Native (`like:<id>`) | Unsupported | Unsupported | Unsupported (`related` field in page JSON, ? usable) | Unsupported | Native (`browse/morelikethis_preview`, ? not read in detail) |

## Sort and feed capabilities

| Capability | Wallhaven | Alpha Coders | CalyxOS | NASA SVS | Wallpapers.com | DeviantArt |
|---|---|---|---|---|---|---|
| Latest | Native `date_added` | Native `newest` | LocalRefinement (index order) | Native `release_date` (?) | Daily wallpaper only | Native (? newest endpoint not read) |
| Popular | Native `views`, `favorites` | Unsupported (see rating) | Unsupported | Unsupported | Unsupported | ? (not read) |
| Top rated / toplist | Native `toplist` + `topRange` 1d,3d,1w,1M,3M,6M,1y | Native `highest_rated` (no time range) | Unsupported | Unsupported | Unsupported | ? |
| Relevance | Native `relevance` (with query) | ? (search default newest) | LocalRefinement | Native (`hits`) | Unsupported | ? |
| Random | Native `random` + `seed` | Native `/random` (up to 30, not paged) | Unsupported | Unsupported | Native `/random?type=&q=` | Unsupported |
| Daily pick | Unsupported | Unsupported | Unsupported | Unsupported | Native `daily-wallpaper` | Native `browse/dailydeviations` (? not read) |
| Direction (`order`) | Native `asc`/`desc` | Unsupported | Unsupported | ? | Unsupported | ? |

## Platform capabilities

| Capability | Wallhaven | Alpha Coders | CalyxOS | NASA SVS | Wallpapers.com | DeviantArt |
|---|---|---|---|---|---|---|
| Detail endpoint | Native `/w/<id>` (tags, uploader) | Native `/contents/{id}` | Index only | Native page API `/api/{id}/` | Unsupported (list items only) | Native (deviation) |
| Original download | Native (`path`, public; NSFW needs key) | Native (`src`) | Native from original host (per-item licence) | Native (public-domain files, credit) | PerItem + conditional (`high`, rights unclear) | PerItem + RequiresAuth (`/deviation/download`, only if `is_downloadable`) |
| Authentication | Optional key (header `X-API-Key` or `apikey`) | Required personal key (`auth` query param) | None | None | Optional key | Required OAuth 2.1 + PKCE |
| Pagination model | Page (24), totals known | Page (30), no totals, cap 200 (personal) | Static | Offset (`limit` up to 2000, `count`) | None (`limit` max 60) | Offset (0-50000) or cursor, `has_more`, limit 1-50 |
| Rate limit | 45/min | 30/min, 500/day (personal) | n/a | undocumented | 30/min anon, 60/min key | adaptive, 429 backoff |
| Per-item licence/attribution | Unknown (uploader name in detail; rules ask to attribute authors) | Unknown (personal non-commercial footer) | PerItem (`license`, `author`) | Public domain + credit lines | PerItem (credit_url required) | PerItem + Schedule 1 attribution (text unknown) |
| Totals known | Yes | No | Yes (index) | Yes (`count`) | No | No |

## Fit my screen and colour mapping per provider

| Provider | Native part of "Fits my screen" | Local part | Colour mapping |
|---|---|---|---|
| Wallhaven | `atleast=<device>`; `ratios=<list>` only for ratios verified as accepted (landscape examples only are documented; portrait ratios stay `LocalRefinement` until verified) | crop %, class, upscaling, and every portrait ratio until verified | Nearest of the 29 allowed values + item `colors[]` refinement |
| Alpha Coders | `width`/`height` with `operator=min`; `min_ratio`/`max_ratio` | crop %, class | Local extraction only (v0.2.0) |
| CalyxOS, NASA SVS (retired) | none (no remote search) | all Indexed over the local index (until v0.4.x) | Precomputed weighted palettes and tones (v0.3.0 to v0.4.x) |
| Others | none | all local | Precomputed palettes (planned) |

## Rules for using this matrix

1. A new provider adds a column in the same PR that adds its provider document ([integration guide](integration-guide.md)).
2. UI code must read capabilities from descriptors; if a control needs a capability not in this model, extend the model, not the widget.
3. Changing a level (e.g. LocalRefinement to Native) requires updating the descriptor, tests, this file and the provider document together.

## Related

[Providers overview](overview.md) - [Curated catalogues (retired)](../architecture/catalogs.md) - [Requirements: FR-SEARCH](../product/requirements.md#fr-search) - [Provider system](../architecture/provider-system.md)
