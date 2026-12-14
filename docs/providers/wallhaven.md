# Wallhaven

Wallhaven is WallHub's default provider: a large community wallpaper site with an official, documented REST API whose key is optional. This document records the verified API facts, uncertainties, limits, licensing posture and the mapping to WallHub capability levels. Status: **planned for [v0.1.0](../roadmap/v0.1.0.md)**, default provider; nothing is implemented yet. Research access date: 2026-12-10, anonymous, no key used.

## Verified facts

### Authentication
- Optional. Either `?apikey=<KEY>` or header `X-API-Key: <KEY>`; no OAuth. WallHub will use the header (keys must not appear in URLs/logs).
- Without a key: SFW and sketchy browsing; "NSFW requires a valid API key". With a key, search uses that user's saved browsing settings and default filters.
- An invalid key returns `401 Unauthorized` even on SFW calls: never send a stale or unverified key.
- Users get their key from their account settings; the FAQ says the key suffices to access settings, so WallHub never asks for passwords.

### Endpoints (base `https://wallhaven.cc/api/v1/`)
| Endpoint | Use in WallHub | Notes |
|---|---|---|
| `GET /search` | Explore, search, related, random, toplist | See parameters |
| `GET /w/<ID>` | Detail | Adds `uploader{username, group, avatar}` and `tags[]{id,name,alias,category_id,category,purity,created_at}`; NSFW blocked to guests |
| `GET /tag/<ID>` | Tag info by numeric id | No tag-name search endpoint documented |
| `GET /settings` | Not used initially | Key required; returns user defaults (`thumb_size, per_page, purity, categories, resolutions, aspect_ratios, toplist_range, tag_blacklist, user_blacklist`) |
| `GET /collections`, `/collections/USERNAME[/ID]` | Not planned | Listing a collection only supports the `purity` filter; private ones need a key |

There is no random endpoint (use `sorting=random` + seed), no related endpoint (use `q=like:<id>`) and no download endpoint (GET the item's `path`; no download-tracking requirement).

### Search parameters and exact enums
| Parameter | Values |
|---|---|
| `q` | `tagname` (fuzzy), `-tagname` exclude, `+tag1 +tag2` all required, `+tag1 -tag2`, `@username` uploads, `id:123` exact tag (cannot be combined), `type:{png/jpg}` (jpg = jpeg), `like:<wallpaper ID>` |
| `categories` | 3-char bitmask general/anime/people: `100`, `101`, `111` (default `111`) |
| `purity` | 3-char bitmask sfw/sketchy/nsfw; default `100`; third bit needs a key |
| `sorting` | `date_added` (default), `relevance`, `random`, `views`, `favorites`, `toplist` |
| `order` | `desc` (default), `asc` |
| `topRange` | `1d`, `3d`, `1w`, `1M` (default), `3M`, `6M`, `1y`; only valid when `sorting=toplist` |
| `atleast` | Minimum resolution, e.g. `1920x1080` |
| `resolutions` | Comma list of exact resolutions, e.g. `1920x1080,1920x1200` |
| `ratios` | Comma list, e.g. `16x9,16x10` |
| `colors` | One value, hex without `#`, from exactly these 29: `660000, 990000, cc0000, cc3333, ea4c88, 993399, 663399, 333399, 0066cc, 0099cc, 66cccc, 77cc33, 669900, 336600, 666600, 999900, cccc33, ffff00, ffcc33, ff9900, ff6600, cc6633, 996633, 663300, 000000, 999999, cccccc, ffffff, 424153` |
| `page` | Default 1; documented "Not actually infinite" |
| `seed` | `[a-zA-Z0-9]{6}`; sorting by random produces a seed to pass between pages so there are no repeats |

### Response shape
- `data[]` items: `id, url, short_url, views, favorites, source, purity, category, dimension_x, dimension_y, resolution, ratio, file_size, file_type, created_at, colors[], path, thumbs{large, original, small}`. `path` is the original file (`https://w.wallhaven.cc/full/..` in the info sample; the search sample omits `full`; treat `path` as an opaque URL). Thumbs on `https://th.wallhaven.cc/{lg,orig,small}/..`.
- `meta`: `current_page, last_page, per_page, total, query` (`query` is a string or null; for `id:` searches it carries the resolved tag name). Docs say sorting by random "will produce a seed that can be passed between pages"; the exact field carrying it is not stated in the research (uncertain, verify with a fixture).

### Pagination model
Page-based; "Listings are limited to 24 results per page"; totals and `last_page` are known; seeded for random. Mapped to `PageRequest::Page{n}` and `Seeded{seed,page}` ([pagination](../architecture/pagination.md)).

### Limits
"Limited to 45 per minute"; exceeding returns `429 Too many requests`. WallHub enforces a client-side limiter below this and surfaces 429 as a rate-limited state. `401` for NSFW without a key and for any invalid key.

### Attribution and licensing
- No API-specific attribution requirement in the API docs. Rules page: "Respect copyright. Attribute the author wherever possible." Footer: "All images remain property of their original owners."
- No per-image licence in the API. Images are user uploads whose copyright stays with the owners; downloading for personal use is the implied purpose, but no explicit grant exists. WallHub shows uploader name (from `/w/<id>`) and links to the original post.
- Terms of Service (last updated Aug 3 2016) are generic UGC terms with no app/API clause found.

### Content rules
No AI-generated images; sexual content prohibited by rules (sketchy is borderline; NSFW exists). Sensitive content stays off by default in WallHub and is gated by the key.

### FAQ constraints
"Am I allowed to run scrapper/mass download scripts? We ask that you don't." No official app exists. Consequence: WallHub has no bulk download, user-initiated downloads only, cache bounded, request rate limited.

## Live contract check (2026-12-10, anonymous, 9 requests)

Recorded during v0.1.0 M3 implementation (no API key, 2 s apart):

- `ratios=portrait` returned only portrait items (24/24); `ratios=landscape` only landscape items;
  `ratios=square` is ignored by the API, `ratios=1x1` works. Orientation is therefore **Native**
  (`portrait`, `landscape`, `1x1`).
- `sorting=random` responses carry the seed in `meta.seed` (6 characters); WallHub adopts it.
- `GET /settings` with an invalid key returns **404** `{"error":"Nothing here"}` (not 401);
  `GET /search` with an invalid key returns 401. Key validation treats 401 and 404 as "rejected".
- Item `colors[]` may contain values outside the 29 filter colours; they are kept as data.
- Not verified live: a valid key (none available), NSFW originals on the CDN, quoted multi-word tags.

## Uncertain
- Maximum `page` depth; behaviour of `q` combinations beyond the table; whether `categories=000` or `purity=000` are rejected.
- Whether a third-party app needs permission; no app/API terms exist on the site.
- Hotlinking policy for `th.wallhaven.cc` / `w.wallhaven.cc` (undocumented); WallHub fetches through its disk cache and does not hotlink from the app (Coil reads the engine cache).
- Per-image licence; whether attribution is required beyond the rules page request.
- Rate-limit headers (`Retry-After`, `X-RateLimit-*`): undocumented; the limiter must work without them.
- `colors` multi-value support: docs say single.
- Whether arbitrary `ratios` values (portrait ratios such as `9x20`) are accepted: only landscape examples are documented.
- Whether the key's `per_page` setting changes API page size.
- The website's "Hot" sort is not in the API docs and must not be used.

## Capability mapping
Hidden tags (v0.7.0, [ADR-0029](../architecture/decisions/0029-hidden-tags.md)), verified live 2026-12-12 without a key: 30 exclusion terms (268 characters of `q`) are accepted and combine with `categories`, `purity`, `atleast`, `ratios` and `colors`; `q=id:37 -anime` returns 0 results, so an exact tag search never receives exclusions (status `NotApplicable`); listing items carry no tags (exclusion is only possible server-side); `like:<id>` answered HTTP 403 to a keyless request on that date.

See [capabilities](capabilities.md). Summary: Native text/tags/include-exclude/min and exact resolution/ratios/format/colour(29)/categories/purity/sorts/seed/related/original; LocalRefinement orientation and "fits my screen" crop class and colour distance on `colors[]`; RequiresAuth NSFW.

Query mapping examples (illustrative, final in the provider module): "fits my screen" for a 1080x2400 device -> native `atleast=1080x2400` plus `ratios=9x20` only once the live contract test has verified that the API accepts portrait ratios; until then (default) native `atleast` plus `LocalRefinement` of the crop class on loaded results; chosen colour `#E91E63` -> nearest allowed value as computed by the colour engine -> `colors=<that value>` (the mapping is a deterministic table test, not decided here).

## Status and reconsideration
Planned v0.1.0. Revisit if: the API changes, the owner or site states third-party apps need approval, rate limits change, or the FAQ stance on scripts changes. Live contract check (opt-in) to be run during M3 and its date recorded here.

## Sources (all 2026-12-10)
https://wallhaven.cc/help/api - https://wallhaven.cc/terms - https://wallhaven.cc/rules - https://wallhaven.cc/faq - https://wallhaven.cc/help - https://wallhaven.cc/about (`/privacy` returned 404).

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.1.0](../roadmap/v0.1.0.md) - [Risk R-05](../roadmap/risks.md)
