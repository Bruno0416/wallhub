# Logical schema (version 1)

Tables, keys, constraints, indexes and delete policies for the first migration. Conceptual view:
[data-model](data-model.md). This is the **design**; the executable schema is the migration SQL
(created at v0.1.0, [migrations](migrations.md)) and must match this document in the same PR. Indexes
are documented here (no separate file).

Conventions: `STRICT` tables (SQLite >= 3.37, satisfied by the bundled SQLite of `rusqlite`
0.44); timestamps `INTEGER` epoch ms UTC; booleans `INTEGER` with `CHECK (x IN (0,1))`; text enums
with `CHECK`; names `snake_case`, plural tables. Foreign keys are enabled per connection.
No secrets and no image BLOBs anywhere.

## Tables

### `providers`
| Column | Type | Constraints |
|---|---|---|
| `id` | TEXT | PK (e.g. `wallhaven`) |
| `enabled` | INTEGER | NOT NULL DEFAULT 1, CHECK 0/1 |
| `sort_order` | INTEGER | NOT NULL DEFAULT 0 |
| `status` | TEXT | NOT NULL DEFAULT 'active', CHECK IN ('active','retired') |
| `first_used_at`, `last_used_at` | INTEGER | NULL |

Provider rows are never deleted. A provider no longer present in the code descriptors is set to `retired` (hidden from the
drawer; its library items stay readable), so `wallpapers.provider_id` always resolves.

### `wallpapers`
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | PK |
| `provider_id` | TEXT | NOT NULL, FK `providers(id)` ON DELETE RESTRICT |
| `external_id` | TEXT | NOT NULL |
| `title` | TEXT | NULL |
| `page_url` | TEXT | NOT NULL (provider page; https) |
| `source_url` | TEXT | NULL |
| `thumb_small_url`, `thumb_large_url`, `thumb_original_url` | TEXT | NULL |
| `original_url` | TEXT | NULL (download source; none if not downloadable) |
| `width`, `height` | INTEGER | NULL, CHECK > 0 when set |
| `file_size` | INTEGER | NULL (bytes) |
| `mime` | TEXT | NULL |
| `purity` | TEXT | NOT NULL DEFAULT 'unknown', CHECK IN ('safe','sketchy','nsfw','unknown') |
| `category` | TEXT | NULL |
| `uploader`, `license`, `attribution` | TEXT | NULL |
| `tags_json` | TEXT | NULL, CHECK `json_valid` |
| `remote_created_at` | TEXT | NULL (provider string as received) |
| `first_seen_at`, `last_seen_at` | INTEGER | NOT NULL |
| `detail_fetched_at` | INTEGER | NULL |
| | | UNIQUE (`provider_id`, `external_id`) |

### `favorites`
`wallpaper_id` INTEGER PK, FK `wallpapers(id)` ON DELETE RESTRICT; `added_at` INTEGER NOT NULL.

### `folders`
`id` INTEGER PK; `name` TEXT NOT NULL COLLATE NOCASE UNIQUE, CHECK length 1-80; `sort_order`
INTEGER NOT NULL DEFAULT 0; `created_at`, `updated_at` INTEGER NOT NULL.

### `folder_items`
`folder_id` INTEGER NOT NULL FK `folders(id)` ON DELETE CASCADE; `wallpaper_id` INTEGER NOT NULL
FK `wallpapers(id)` ON DELETE RESTRICT; `position` INTEGER NOT NULL; `added_at` INTEGER NOT NULL;
PK (`folder_id`, `wallpaper_id`). `WITHOUT ROWID`.

### `downloads`
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | PK |
| `wallpaper_id` | INTEGER | NOT NULL, FK `wallpapers(id)` ON DELETE RESTRICT |
| `status` | TEXT | NOT NULL, CHECK IN ('queued','running','committing','succeeded','failed','cancelled') |
| `destination_kind` | TEXT | NOT NULL, CHECK IN ('mediastore','saf') |
| `content_uri` | TEXT | NULL (set on success; `content://...`) |
| `display_name` | TEXT | NOT NULL |
| `mime` | TEXT | NULL |
| `bytes_total`, `bytes_done` | INTEGER | NULL / NOT NULL DEFAULT 0 |
| `sha256` | TEXT | NULL, CHECK length 64 |
| `attempt` | INTEGER | NOT NULL DEFAULT 1 |
| `error_code` | TEXT | NULL (stable code, no free text) |
| `file_missing` | INTEGER | NOT NULL DEFAULT 0, CHECK 0/1 |
| `created_at`, `started_at`, `finished_at` | INTEGER | NOT NULL / NULL / NULL |

### `search_history`
`id` PK; `provider_id` FK `providers` RESTRICT; `query_key` TEXT NOT NULL (hash of normalised
query); `query_json` TEXT NOT NULL (json_valid); `label` TEXT NOT NULL (display text);
`use_count` INTEGER NOT NULL DEFAULT 1; `first_used_at`, `last_used_at` INTEGER NOT NULL;
UNIQUE (`provider_id`, `query_key`).

### `saved_searches`
`id` PK; `provider_id` FK RESTRICT; `name` TEXT NOT NULL COLLATE NOCASE; `query_json` TEXT NOT NULL
(json_valid, never contains seed or credentials); `sort_order`, `created_at` INTEGER;
UNIQUE (`provider_id`, `name`).

### `provider_preferences`
`provider_id` FK `providers` ON DELETE CASCADE; `key` TEXT NOT NULL; `value` TEXT NOT NULL;
`updated_at` INTEGER NOT NULL; PK (`provider_id`, `key`). Allowed keys (enforced in code):
`default_filters_json`, `thumb_variant`, `last_query_json`, `credential_configured` (`0|1`, a flag
only), `quota_day`, `quota_used`. **Never a credential.**

### `app_preferences`
`key` TEXT PK; `value` TEXT NOT NULL; `updated_at` INTEGER NOT NULL. Keys: `locale`,
`download_destination`, `download_folder_name`, `download_name_template`, `download_wifi_only`,
`saf_tree_uri`, `cache_limit_mb`, `cache_version`, `onboarding_done`, `show_restricted_content`. (Theme mode and similar UI
preferences are Dart-side per Flutter rules unless they must be shared with Rust.)

### `color_palettes`
`id` PK; `name` TEXT NOT NULL COLLATE NOCASE UNIQUE; `colors_json` TEXT NOT NULL (json array of
`rrggbb`, 1-12 entries); `created_at`, `updated_at`.

### `recent_colors`
`hex` TEXT PK, CHECK length 6 lowercase hex; `last_used_at` INTEGER NOT NULL. Capped at 12 rows.

### `wallpaper_colors`
`wallpaper_id` FK `wallpapers` ON DELETE CASCADE; `source` TEXT CHECK IN ('provider','thumb');
`rank` INTEGER (0-based); `hex` TEXT NOT NULL; `weight` REAL NOT NULL (0-1); `l`, `c`, `h` REAL
NOT NULL (OKLCH); `algo_version` INTEGER NOT NULL; PK (`wallpaper_id`, `source`, `rank`).

### `wallpaper_color_profiles`
`wallpaper_id` PK FK `wallpapers` ON DELETE CASCADE; `mean_l`, `mean_c` REAL; `flags` INTEGER NOT NULL
(bitmask, [color-engine](../architecture/color-engine.md#5-classifications)); `algo_version`
INTEGER NOT NULL; `analyzed_at` INTEGER NOT NULL.

### `cached_queries`
`id` PK; `cache_key` TEXT NOT NULL UNIQUE (hex sha256 of provider, canonical query, page cursor,
auth state, seed); `provider_id` FK `providers` ON DELETE CASCADE; `query_key` TEXT NOT NULL;
`auth_state` TEXT CHECK IN ('anon','key'); `page_key` TEXT NOT NULL; `meta_json` TEXT NOT NULL
(`next_cursor`, `has_more`, `total`, `seed`); `fetched_at`, `expires_at`, `last_access` INTEGER
NOT NULL.

### `cached_query_items`
`query_id` FK `cached_queries(id)` ON DELETE CASCADE; `position` INTEGER NOT NULL;
`wallpaper_id` FK `wallpapers(id)` ON DELETE RESTRICT; PK (`query_id`, `position`). `WITHOUT ROWID`.

## Indexes

| Index | On | Serves |
|---|---|---|
| (implicit unique) | `wallpapers(provider_id, external_id)` | identity lookup, upsert |
| `idx_wallpapers_last_seen` | `wallpapers(last_seen_at)` | garbage collection of unreferenced rows |
| `idx_favorites_added` | `favorites(added_at DESC, wallpaper_id)` | keyset-paginated favorites list |
| `idx_folder_items_order` | `folder_items(folder_id, position)` | folder contents in order |
| `idx_folder_items_wallpaper` | `folder_items(wallpaper_id)` | which folders contain a wallpaper; FK checks |
| `idx_downloads_wallpaper` | `downloads(wallpaper_id)` | per-item state; FK checks |
| `idx_downloads_active_unique` | UNIQUE `downloads(wallpaper_id) WHERE status IN ('queued','running','committing')` | one active download per wallpaper |
| `idx_downloads_status` | `downloads(status, created_at DESC)` | queue and history views |
| `idx_downloads_sha256` | `downloads(sha256) WHERE sha256 IS NOT NULL` | content duplicate check |
| `idx_history_recent` | `search_history(provider_id, last_used_at DESC)` | history list and cap trimming |
| `idx_saved_provider` | `saved_searches(provider_id, sort_order)` | saved list |
| `idx_colors_hex` | `wallpaper_colors(hex)` | library colour filter |
| `idx_colors_hue` | `wallpaper_colors(source, h)` | hue-range queries |
| `idx_cached_provider` | `cached_queries(provider_id, query_key)` | purge by provider/query |
| `idx_cached_expiry` | `cached_queries(expires_at)` and `(last_access)` | eviction |
| `idx_cached_items_wallpaper` | `cached_query_items(wallpaper_id)` | collector reference check |

Queries that list the library use keyset pagination `(added_at, id) < (?, ?)`; no `OFFSET`.
Each index must be justified by a query in this table; unused indexes are removed in a migration
after `EXPLAIN QUERY PLAN` review.

## Delete policies (summary)

| Parent deleted | Child | Policy |
|---|---|---|
| `wallpapers` | `favorites`, `folder_items`, `downloads`, `cached_query_items` | RESTRICT (collector skips referenced rows; a violation is a bug) |
| `wallpapers` | `wallpaper_colors`, `wallpaper_color_profiles` | CASCADE |
| `folders` | `folder_items` | CASCADE |
| `cached_queries` | `cached_query_items` | CASCADE |
| `providers` | `provider_preferences`, `cached_queries` | CASCADE; provider rows are never deleted (removed providers become `retired`) |

## Migration 1 as implemented

The executable schema is `rust/crates/wallhub_core/src/storage/migrations/0001_initial.sql`
(`user_version` = 1). It implements a subset of this document; everything else below is
**planned, not in migration 1** and will arrive as additive migrations.

In migration 1: `providers`, `wallpapers`, `favorites`, `folders`, `folder_items`, `downloads`,
`search_history`, `provider_preferences`, `app_preferences`.
Planned, not in migration 1: `saved_searches`, `color_palettes`, `recent_colors`,
`wallpaper_colors`, `wallpaper_color_profiles`, `cached_queries`, `cached_query_items`
(and their indexes).

Deviations from the logical tables above:

- `wallpapers` stores the full `WallpaperSummary` so it can be rebuilt losslessly: `thumb_url`,
  `preview_url`, `original_url`, `page_url` (all NOT NULL), `source_url`, `width`/`height`
  (NOT NULL, `>= 0`), `file_size`, `mime`, `purity` (`safe|sketchy|nsfw`; `Restricted` = `nsfw`),
  `category` (`general|anime|people`), `colors_json` (json array of `0xRRGGBB` integers),
  `remote_favorites`, `remote_views`, `remote_created_at` (INTEGER epoch ms, not TEXT). The columns
  `title`, `thumb_small/large/original_url`, `uploader`, `license`, `attribution`, `tags_json`,
  `detail_fetched_at` are planned, not in migration 1.
- `downloads` adds `updated_at` (NOT NULL). `destination_kind` defaults to `mediastore`.
  `DownloadState` maps: Queued=queued, Running=running, AwaitingCommit=committing,
  Completed=succeeded, Failed=failed, Cancelled=cancelled, Missing=succeeded with `file_missing=1`.
  `error_code` holds the stable snake_case `ErrorKind` string (`storage::error_kind_code`).
- `search_history` has no `query_json` yet (text queries only). `query_key` is the trimmed,
  whitespace-collapsed, lower-cased text (not a hash). Capped at 50 rows per provider.
- `idx_favorites_added` is `(added_at DESC, wallpaper_id DESC)` so both sort directions are index scans.
- `app_preferences` keys in use: `theme`, `locale`, `density`, `search_history_enabled` (`1|0`),
  `duplicate_policy` (`skip|keep_both`). `provider_preferences` key in use: `enabled_ratings`
  (comma-separated codes, always containing `safe`). Absent or unparsable values fall back to defaults.
- The favourites/folder lists use `LIMIT/OFFSET` (page size capped at 200) over the covering
  indexes; the keyset form described below is a later optimisation. A 10,000-favourite first page
  measures well under 1 ms.
- Provider rows are created lazily by upsert when first referenced.

## Related

[data-model](data-model.md) · [migrations](migrations.md) · [retention](retention.md) · [integrity](integrity.md)
