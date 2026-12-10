# Alpha Coders

Alpha Coders (API 4.0) is a large wallpaper community with an official JSON API that requires a personal key on every call and restricts use to personal and open-source projects. This document records the verified API facts, quotas, licensing constraints and uncertainties. Status: **planned for [v0.2.0](../roadmap/v0.2.0.md)**, blocked until the terms are read and the BYO-key model is confirmed ([R-02](../roadmap/risks.md)). Not implemented. Research access date: 2026-12-10.

## Verified facts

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
Page-based, 30 items per page, no total or `last_page`; end = empty page or fewer than 30 items. Page cap: 200 (personal) / 500 (premium and above); beyond returns `invalid_page`. A personal key reaches at most 6,000 items per listing. Mapped to `Page{n}` with `has_more` unknown until a short page; the cap is shown as a limit, not as the end of the catalogue (FR-PAGINATION-007).

### Limits
Per user (not per key), UTC day, every method counts including `query-count`: Personal 30/min, 500/day, 200 pages; Premium 60/min, 2,000/day, 500 pages; Premium 2 60/min, 4,000/day; Premium 3 90/min, 6,000/day; Premium 4 90/min, 8,000/day. Over cap: HTTP 429 with `Retry-After`; authenticated responses carry `X-RateLimit-Limit` and remaining headers. WallHub assumes the Personal tier and reads the headers to adapt.

### Attribution and licensing
The API page states no attribution rule. Footer: "All submitted content remains copyright its original copyright holder. Images are for private personal, non commercial use." WallHub shows `submitted_by` and links to `url_page`.

## Uncertain
- Terms of Service / API terms page (linked as `alphacoders.com/site/...`) was **not read**: redistribution, caching, hotlinking and app-embedding rules unknown.
- Whether image downloads from `images*.alphacoders.com` count against the quota (docs imply only API calls).
- HTTP status of `invalid_auth` (JSON error documented; 401 vs 403 not stated).
- No category listing endpoint documented (only tags).
- Older v3 APIs (`api.alphacoders.com`, `mobile.alphacoders.com`) not checked.
- Whether a free private app qualifies as "open source" use and how it is enforced.

## Capability mapping
See [capabilities](capabilities.md): Native text search, tags, min/exact resolution (via `width`/`height`/`operator`), ratio range, orientation via `content_type`, newest/highest_rated, random, original download; LocalRefinement file format and colour; Unsupported include/exclude, categories, sensitive content, related, popular, time ranges; RequiresAuth for everything except the five keyless URLs (not used: WallHub requires a key for a consistent experience).

## Status and reconsideration
Planned v0.2.0 with BYO key. Blocking: read and record the terms; confirm acceptability for a private non-commercial app; confirm key-in-query logging policy (never log the URL with `auth`). Reconsider (drop or replace) if terms forbid third-party clients, require a commercial key, or the API changes. Live check with the owner's key to be recorded here.

## Sources (2026-12-10)
https://api.alphacoders.com/api/instructions (Terms of Service link not fetched).

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.2.0](../roadmap/v0.2.0.md)
