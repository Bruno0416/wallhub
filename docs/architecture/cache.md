# Cache

Which data is cached, where, for how long, with which bounds, and when it is invalidated. Rules:
[`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Cache. Image loading decision:
[ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md). Planned for v0.1.0.

## 1. Caches at a glance

| Cache | Location | Key | Fresh TTL | Stale usable | Bound | Eviction |
|---|---|---|---|---|---|---|
| Thumbnails | `<cache_dir>/thumbs/<hh>/<hash>.<ext>` | `sha256(provider_id + "\0" + thumbnail URL)` | none (URL is content-addressed by the provider; revalidation not needed) | always | share of the disk-cache cap: default 384 MiB of 512 MiB | LRU by last access |
| Previews (originals shown in detail) | `<cache_dir>/previews/<hh>/<hash>.<ext>` | same | none | always | default 128 MiB of the 512 MiB cap | LRU, evicted before thumbnails; may be reused as download source |
| Search pages | SQLite `cached_queries` | `sha256(provider_id, canonical query, page cursor, auth_state, seed)` | 10 min | 24 h when offline or revalidating | 2,000 rows and 20 MiB payload | oldest `fetched_at` first |
| Wallpaper detail | `wallpapers` row (`detail_fetched_at`) | provider + external id | 24 h | 7 days offline | one row per wallpaper | collected with unreferenced wallpapers ([retention](../data/retention.md)) |
| Autocomplete | memory | provider + prefix | 5 min | no | 200 entries | LRU |
| Colour analysis | SQLite `wallpaper_colors` + profile | wallpaper id + `algo_version` | until `algo_version` changes | n/a | tied to `wallpapers` rows | with their wallpaper (see [retention](../data/retention.md)) |
| Feed sessions | memory | `(provider, query_key)` | page TTL for staleness | kept for the app session; "updated N min ago" hint after 30 min | [limits](provider-system.md#expiry-and-memory-limits) | LRU, then pages dropped under memory pressure |

The disk cap follows NFR-PERFORMANCE-006: default **512 MiB** in total (thumbnails and previews split 3:1), user-adjustable from 128 MiB to 2 GiB in settings (`app_preferences.cache_limit_mb`). Other numbers are initial defaults, constants in `cache/config.rs`, adjustable after measurement
([performance](performance.md)). TTLs use the injected clock.

## 2. Thumbnail and preview cache

- Rust fetches ([networking](networking.md)), validates, stores and returns a local path; Coil
  decodes the file at display size (`core/image`).
- **Validation**: magic bytes must be JPEG, PNG or WebP, size within limit, `Content-Type` consistent.
  No decode in the cache; if the image loader reports a decode failure the UI calls `image_failed(key)`,
  which deletes the entry once and refetches once.
- **Atomic writes**: write to `<name>.tmp`, `fsync`, rename. A leftover `.tmp` is deleted at startup.
- **Single-flight** per key: concurrent requests share one fetch. **Concurrency** cap 6 (thumbs),
  2 (previews).
- **Interest counting**: each `image_request` increments interest for `(key, variant)`;
  `image_release` decrements it when the tile is disposed or scrolled far away. A queued fetch with
  zero interest is dropped; an in-flight fetch finishes and is cached. Queue is LIFO so the tiles
  currently on screen load first.
- **Negative cache**: 404/410 recorded in memory for 10 min to avoid repeated requests; other
  failures are not cached.
- **LRU index**: in-memory map `key -> (size, last_access)` built at startup by a directory scan in
  the blocking pool (non-blocking for the UI; first requests are served while the scan runs),
  updated on hit, mtimes flushed lazily (every 5 min, on eviction, on shutdown). Eviction runs
  after inserts when total size exceeds the bound, down to 90 %.
- Thumbnail variants: the provider descriptor lists variants (Wallhaven `small`, `large`,
  `original`); the grid requests the smallest variant that covers the tile at device density, the
  detail screen requests `large` first and the original on demand.
- Privacy: entries for items with auth-gated purity are tracked; removing the credential evicts them
  ([case 13](pagination.md#case-13-api-key-changed-or-removed)). "Clear cache" in settings removes everything in this section.

## 3. Query cache

- Stores normalised summaries' ids and page metadata in `cached_queries`; the summaries themselves
  are upserted into `wallpapers` ([schema](../data/schema.md)). A cached page is therefore a list of
  `wallpaper_id` plus `{next_cursor, has_more, total, seed}`.
- Read path: `FeedSession` asks the cache before the network for `Initial`/`UserMore` loads with a
  fresh row; `Refresh` bypasses it. Stale rows serve offline and stale-while-revalidate only.
- Never cached: error responses, responses to requests that included a rejected credential,
  random queries without a seed.
- Payload contains only normalised public data (no credentials, no response headers).

## 4. Invalidation

| Event | Action |
|---|---|
| Credential set/changed/removed for a provider | Purge that provider's `cached_queries`; evict auth-gated thumbnails; bump `cred_epoch` |
| Cache schema or normaliser change | `cache_version` constant compared with `app_preferences.cache_version` at startup; mismatch purges query cache |
| Colour algorithm change | `algo_version` mismatch triggers lazy re-analysis, rows replaced |
| User "Clear cache" | Deletes thumbnails, previews and `cached_queries`; keeps library data |
| Disk pressure (free space under 200 MiB at startup or on download failure) | Shrink previews then thumbnails to 50 % |
| Provider `since`/descriptor change affecting query semantics | Purge that provider's rows |

## 5. Memory (Kotlin side)

Coil's memory cache is capped in the app `ImageLoader` (about 80 MiB target, NFR-PERFORMANCE-005; every grid tile decodes at its display size) so decoded thumbnails stay
bounded; the disk cache is the source of truth ([performance](performance.md)).

## Related

[networking](networking.md) · [pagination](pagination.md#case-12-stale-cache) · [retention](../data/retention.md) · [integrity](../data/integrity.md)
