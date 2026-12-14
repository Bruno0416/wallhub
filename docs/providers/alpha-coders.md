# Alpha Coders

Alpha Coders (API 4.0) is a large wallpaper community with an official JSON API that requires a personal key on every call and restricts use to personal and open-source projects. This document records the verified API facts, quotas, licensing constraints and uncertainties. Status: **implemented in [v0.2.0](../roadmap/v0.2.0.md)** with bring-your-own personal keys (code: `rust/crates/engine/src/data/providers/alpha_coders/`). The Terms of Service page is still unread ([R-02](../roadmap/risks.md) stays open until the owner reads it). Research dates: 2026-12-10 (documentation), 2026-12-11 (live checks).

## Verified facts

Checked live on 2026-12-11 with the keyless demo URLs only (no personal key used):

- A missing or wrong key answers **HTTP 200** with `{"error":"invalid_auth","success":false}`, not 401/403. The client therefore reads the `success` envelope of every 2xx body.
- `https://alphacoders.com/site/tos` answers HTTP 403 to automated clients; the Terms of Service were **not read**.
- Wallpaper listings can contain video items (`file_type: "mp4"`, `thumb_1920` pointing to an `.mp4`) even for `content_type=mobile_wallpaper` (1 of 30 in the captured mobile page). WallHub shows still images only and drops them.
- `thumb` is a 350 px WebP; `thumb_350/800/1920` keep the original format; `content_id` differs from the id in `url_page`. Hosts: `mfiles.alphacoders.com` (mobile), `images*.alphacoders.com` (desktop).
- `tags?term=` returns `id, name, slug, url, wallpaper_count, mobile_wallpaper_count, avatar_count, gif_count`; many tags exist only for one catalogue.
- `query-count` returns `count, day_count, day_limit, day_remaining, max_page, minute_count, minute_limit, minute_remaining, success, tier`.
- Real captures used as test fixtures: `rust/crates/engine/tests/fixtures/alpha_coders/{mobile,desktop,tags}.json`; the other fixtures there (last page, empty, detail, errors, query-count) are hand-made from the documented shapes.

### Authentication and key policy
- Base `https://api.alphacoders.com/4.0`; GET only; JSON. Every response has `success` and `query_time`; failures carry a short `error` (e.g. `invalid_auth`, `rate_limit` with `window`, `invalid_page`).
- Key passed as the `auth` query parameter on every call; header auth is not documented. Up to 5 keys per account for rotation, all sharing one limit. Keys are created by logging in to an Alpha Coders account.
- Exceptions: five exact keyless URLs: `/4.0/contents?content_type={wallpaper|mobile_wallpaper|avatar|gif}&sort=highest_rated` and `/4.0/tags?term=naruto`.
- "Personal and Premium keys are for personal use and open source projects. Monetized commercial projects need to email admin@alphacoders.com to negotiate a commercial or enterprise key." "One Alpha Coders account per person. Multi accounting is abuse."
- Consequence for WallHub: shipping one embedded key would share a 500/day budget across all users and contradicts the per-user intent. WallHub therefore uses **bring-your-own personal key** only (NFR-COMPLIANCE-005). A free, non-monetized, private app may or may not count as "personal/open source"; unverified.

### Endpoints
`GET /contents/{id}`, `GET /contents`, `GET /query-count`, `GET /random` (up to 30, not paged), `GET /search?term=` (required, max 128 chars; an approved tag match returns tagged content plus `tag`, else searches alt text), `GET /tags/{id}` (content for a tag), `GET /tags?term=`.

### Parameters and enums
| Parameter | Values |
|---|---|
| `content_type` | `all` (default), `wallpaper` (desktop), `mobile_wallpaper` (phone), `avatar`, `gif` |
| `sort` | `newest`, `highest_rated` (contents and search default `newest`; tag default `highest_rated`) |
| `width`, `height` | Both required together |
| `operator` | `max`, `equal` (default), `min` |
| `min_ratio`, `max_ratio` | Floats, both together |
| `page` | Default 1 |

"Results are family-friendly only, skip duplicates, and skip items that are not ready to display." No NSFW content is available.

### Content object
`alt_text, content_id, content_type, created, favorite_count, file_size (bytes), file_type, height, width, md5_checksum, name, src (original), submitted_by{id,name,url}, tags[{id,name,slug}], thumb (always a still), thumb_350, thumb_800, thumb_1920, upvote_count, url_page, view_count`. Hosts such as `images8.alphacoders.com`. `md5_checksum` can support duplicate detection (FR-LIBRARY-012).

### Pagination model
Page-based, 30 items per page, no total or `last_page`; end = a raw page that is empty or has fewer than 30 items, or `invalid_page`. The API documentation states this rule explicitly ("Request the next `page` until `contents` or `tags` is empty, or has fewer than 30 items. That is the end of the list.", consulted 2026-12-12); until v0.6.0 the engine waited for an empty page, which cost one extra request per list. The count is the raw provider count, before the client drops items it cannot show. Page cap: 200 (personal) / 500 (premium and above); beyond returns `invalid_page`. A personal key reaches at most 6,000 items per listing. Mapped to `Page{n}` with `has_more` unknown until a short or empty page; the cap is shown as a limit, not as the end of the catalogue (FR-PAGINATION-007).

### Limits
Per user (not per key), UTC day, every method counts including `query-count`: Personal 30/min, 500/day, 200 pages; Premium 60/min, 2,000/day, 500 pages; Premium 2 60/min, 4,000/day; Premium 3 90/min, 6,000/day; Premium 4 90/min, 8,000/day. Over cap: HTTP 429 with `Retry-After`; authenticated responses carry `X-RateLimit-Limit` and remaining headers. WallHub assumes the Personal tier and reads the headers to adapt.

### Attribution and licensing
The API page states no attribution rule. Footer: "All submitted content remains copyright its original copyright holder. Images are for private personal, non commercial use." WallHub shows `submitted_by` and links to `url_page`.

## Uncertain
- Terms of Service / API terms page (linked as `alphacoders.com/site/...`) was **not read**: redistribution, caching, hotlinking and app-embedding rules unknown.
- Whether image downloads from `images*.alphacoders.com` count against the quota (docs imply only API calls).
- Exact names of the quota response headers (only "`X-RateLimit-Limit` and remaining headers" is documented); see the assumption below.
- Shape of the error for an unknown `contents/{id}` (mapped to `InvalidResponse`).
- Whether `random` accepts the resolution and ratio filters (they are sent; unverified).
- No category listing endpoint documented (only tags).
- Older v3 APIs (`api.alphacoders.com`, `mobile.alphacoders.com`) not checked.
- Whether a free private app qualifies as "open source" use and how it is enforced.

## Capability mapping (as implemented)

Provider id `alpha-coders`, display name "Alpha Coders", `AuthMode::RequiredApiKey`, quota policy 30/min and 500/day, key help `https://api.alphacoders.com/api/instructions`, content notice "Images are for private personal, non commercial use. All content remains copyright its original holder."

| Capability | Mapping |
|---|---|
| Catalogues | `Catalog::Mobile` -> `content_type=mobile_wallpaper` (default), `Catalog::Desktop` -> `wallpaper` |
| Endpoint | sort Random -> `random` (one batch, no paging; page > 1 returns an empty page with `last_page = 1` without a request); `tag_id` -> `tags/{id}` (digits only); non-empty text -> `search?term=` (trimmed, max 128 characters); otherwise `contents` |
| Sorts | DateAdded -> `newest`, HighestRated -> `highest_rated`, Random; no sort order, no seed |
| Minimum resolution | `width`, `height`, `operator=min` |
| Ratios / orientation | `min_ratio`/`max_ratio`: envelope of the requested ratios +-1 %, else Portrait 0.1..0.99, Landscape 1.01..10, Square 0.99..1.01, Any none |
| Colour, fit my screen | `LocalRefinement`: ignored by the provider, applied by the feed |
| Tag suggestions | `tags?term=` (1..64 characters); the count is `mobile_wallpaper_count` or `wallpaper_count` of the catalogue; tags with 0 are dropped; terms under 2 characters return empty without a request; results are cached (64 entries LRU, 5 min, keyed by catalogue and lowercase trimmed term) |
| Pagination | `Page`, 30 per page, `last_page = page` when the raw page has fewer than 30 items (v0.7.0; a full raw page whose items were all dropped locally, e.g. mp4, does not end the feed), no total; page cap 200 shown as a cap; `invalid_page` becomes an empty page |
| Listing tags (v0.7.0) | every listing item's `tags[{id,name}]` -> `WallpaperSummary.tags` (`TagRef`); used to hide items locally ([hidden tags](../product/hidden-tags.md), `tag_exclusion = LocalRefinement`) and to make detail tags searchable by id |
| Rejected with `UnsupportedCapability` | required/excluded tags, uploader, similar, file type, categories, non-Safe ratings, exact resolutions, time range, sorts other than the three above |
| Rating | always Safe (the API is family-friendly only) |

Normalisation: `external_id` = `content_id`; thumbnail = `thumb` (fallback `thumb_350`); preview = `thumb_1920`, else `thumb_800`, else `thumb`; original = `src`; page = `url_page`; `md5_checksum` kept when 32 hex characters; `created` read as UTC; mime from `file_type` (jpg, png, webp). Items that are not `wallpaper`/`mobile_wallpaper`, lack `src` or thumbnails, or are not still images are dropped. Detail (`contents/{id}`): tags and `submitted_by.name` as uploader. Image hosts: HTTPS `*.alphacoders.com` except `api.alphacoders.com`.

## Credential handling

The key lives only in the engine `CredentialStore` (Keystore-backed on Android). It is sent only as the `auth` query parameter, attached by the HTTP client to the exact API host; redirects to another host are refused so it is never forwarded, and it is never part of a URL the provider builds, a log line, an error message, a cache key or an image request. Without a key no request is made (`AuthenticationRequired`). Tests cover this with a tracing capture and a cross-host redirect.

## Quota behaviour

- The client limits the API host to 28 requests per 60 s (documented limit: 30/min).
- Error mapping: `invalid_auth` (HTTP 200) -> `InvalidApiKey`; `rate_limit` with `window: "day"` -> `QuotaExhausted`; `window: "minute"` -> `RateLimited` (`Retry-After` if present, else 60 s); HTTP 429 is never retried: the provider reads body and headers (`window: "day"`, day-remaining 0 or `Retry-After` over 1 h -> `QuotaExhausted` and the day is marked spent; otherwise `RateLimited` with `Retry-After`, else 60 s), and later calls during a long penalty window fail fast with `RateLimited` instead of waiting; the quota tracker trusts a day value only on the UTC day it was observed, is reset when the key changes, and ignores keys under validation; `invalid_page` -> end of results; any other `error` -> `InvalidResponse`.
- An in-memory `QuotaStatus` is updated from response headers on every authenticated call and from `query-count`. **Header assumption** (names undocumented): `x-ratelimit-limit` and `x-ratelimit-remaining` describe the per-minute window; `x-ratelimit-limit-day` / `x-ratelimit-remaining-day` (also `x-ratelimit-day-*`) describe the day; explicit `-minute` variants win. `query-count` is authoritative and overwrites inferred values.
- When the stored day budget is 0 and was observed on the current UTC day, every call returns `QuotaExhausted` without a request (including `refresh_quota`, which returns the stored snapshot). A `rate_limit` day error stores the same state.
- `validate_credential` calls `query-count` with the candidate key: success -> true (and the quota is stored), `invalid_auth` -> false, other failures are errors. Malformed keys (spaces, control characters) are rejected locally with false.
- Local smoke: `cargo run -p engine --example fixture_server` serves the Alpha Coders routes under `/4.0/` (key `fixture-key`).

## Status and reconsideration
Implemented in v0.2.0 with BYO key. Open: read and record the Terms of Service (R-02); confirm acceptability for a private non-commercial app; a live check with the owner's personal key (header names, `random` filters) is still to be recorded here. Reconsider (drop or replace) if terms forbid third-party clients, require a commercial key, or the API changes.

## Sources
https://api.alphacoders.com/api/instructions (2026-12-10); keyless demo URLs (2026-12-11). Terms of Service not fetched (HTTP 403 to automated clients).

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.2.0](../roadmap/v0.2.0.md)
