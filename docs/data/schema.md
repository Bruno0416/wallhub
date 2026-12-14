# Logical schema (version 3)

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
drawer; its library items stay readable), so `wallpapers.provider_id` always resolves. Retired so
far: `calyxos` (schema v4) and `nasa-svs`, `wallpapers-com`, `artpexels`, `nexwall` (schema v5).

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
`saf_tree_uri`, `cache_limit_mb`, `cache_version`, `onboarding_done`, `show_restricted_content`. (Theme mode, language, density, duplicate policy and device colours are stored in the engine
`Preferences` record, read and written with `get_preferences` / `set_preferences`; the Kotlin app applies them.)

### `hidden_tags` (schema v6, v0.7.0)
`id` INTEGER PK; `name` TEXT NOT NULL (display form, 1..=64 chars); `normalized` TEXT NOT NULL
(trimmed, single spaces, lowercase; the matching form); `provider_id` TEXT NULL (null = every
provider); `tag_id` TEXT NULL (provider tag id, only for provider-scoped rows); `enabled` INTEGER
NOT NULL DEFAULT 1 (0/1); `created_at`, `updated_at` INTEGER NOT NULL. Unique index
`idx_hidden_tags_scope (normalized, coalesce(provider_id, ''))`; `idx_hidden_tags_created`.
At most 200 rows (enforced by the engine). The master switch is the `Preferences` field
`hidden_tags_enabled`. Rules: [ADR-0029](../architecture/decisions/0029-hidden-tags.md).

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

The executable schema is `rust/crates/engine/src/storage/migrations/0001_initial.sql`
(`user_version` = 1). It implements a subset of this document; everything else below is
**planned, not in migration 1** and will arrive as additive migrations.

In migration 1: `providers`, `wallpapers`, `favorites`, `folders`, `folder_items`, `downloads`,
`search_history`, `provider_preferences`, `app_preferences`.
Planned, not in migration 1 (`saved_searches` arrived in migration 2): `color_palettes`, `recent_colors`,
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
  `duplicate_policy` (`skip|keep_both`), `dynamic_color` (`1|0`), `default_orientation`
  (`portrait|landscape|square|any|fit_screen`, unknown falls back to `portrait`),
  `download_explained` (`1|0`, default `0`). `provider_preferences` key in use: `enabled_ratings`
  (comma-separated codes, always containing `safe`). Absent or unparsable values fall back to defaults.
- The favourites/folder lists use `LIMIT/OFFSET` (page size capped at 200) over the covering
  indexes; the keyset form described below is a later optimisation. A 10,000-favourite first page
  measures well under 1 ms.
- Provider rows are created lazily by upsert when first referenced.

## Migration 2 as implemented (schema v2, v0.2.0)

`rust/crates/engine/src/data/storage/migrations/0002_v0_2_0.sql` (`user_version` = 2). Forward-only;
existing rows keep NULL checksums (unknown, never guessed).

- `wallpapers.md5` TEXT NULL, `CHECK (md5 IS NULL OR length(md5) = 32)`: MD5 of the original as
  declared by the provider (Alpha Coders `md5_checksum`), lowercase hex. Partial index
  `idx_wallpapers_md5 (md5) WHERE md5 IS NOT NULL`. Upsert normalises to lowercase 32-hex (a
  malformed value is stored as NULL) and an incoming NULL never erases a stored value
  (`COALESCE(excluded.md5, wallpapers.md5)`).
- `downloads.md5` TEXT NULL, same check: MD5 of the downloaded bytes, computed by the engine next
  to `sha256`. Partial index `idx_downloads_md5`.
- `saved_searches` (`id` PK, `provider_id` FK providers RESTRICT, `name` TEXT NOT NULL with
  `length(trim(name)) BETWEEN 1 AND 80`, `query_json` TEXT NOT NULL json_valid, `created_at`;
  UNIQUE (`provider_id`, `name`), case-sensitive). The stored `SearchQuery` always has `seed`
  cleared. Listed per provider, newest first (`idx_saved_searches_provider`). Deviation from the
  logical table above: no `sort_order`, no NOCASE collation. Errors: `InvalidInput` (name),
  `AlreadyExists` (same provider and name), `NotFound` (delete of a missing id).
- `provider_sessions` (`provider_id` PK FK providers RESTRICT, `query_json` json_valid,
  `anchor_external_id` TEXT NULL, `updated_at`): last explore query and scroll anchor of each
  provider, restored after a provider switch or process death. `updated_at` is set by the engine
  clock. The seed is stored only when `sort = Random`. A row whose `query_json` no longer parses
  reads as absent (logged at warn) and is overwritten by the next write; it never fails app start.
- Duplicate hints are computed, not stored. For a wallpaper with a known checksum (its own
  `wallpapers.md5`, else the `md5` of one of its completed downloads) the engine returns, capped
  at 10 and deduplicated by (key, source), other library entries with the same checksum that are
  favourites, in a folder, or completed downloads (`status = 'succeeded'`, `file_missing = 0`).
  Records are never merged and an unknown checksum yields no hints.
- Search history is unchanged: text only, per provider, no query object and no credential column.

## Migration 3 as implemented (schema v3, v0.3.0)

`rust/crates/engine/src/data/storage/migrations/0003_v0_3_0.sql` (`user_version` = 3).
Forward-only, appended after migration 2 (shipped migrations are never edited). Existing rows keep
NULL attribution and tones (unknown, never guessed); favourites, folders and downloads are
untouched (tested by migrating a populated v2 database).

- `wallpapers.attribution_json` TEXT NULL, `CHECK (attribution_json IS NULL OR
  json_valid(attribution_json))`: the per-item `Attribution` (title, description, author, credit,
  licence `{kind, name, url}`, modifications) of curated catalogues. Read back by
  `summary_from_row`, so favourites, folders and downloads keep the attribution offline even if
  the item later leaves the catalogue.
- `wallpapers.tones_json` TEXT NULL, same check: JSON array of `ToneClass` names; NULL when
  unknown (an empty list is stored as NULL).
- Both columns are appended at the end of the shared column list (`wallpapers::COLUMNS`, now 20
  columns) and upserted with `COALESCE(excluded.x, wallpapers.x)`: a later snapshot without
  attribution or tones never erases stored values.
- `saved_palettes` (`id` PK; `name` TEXT NOT NULL **COLLATE NOCASE UNIQUE** with
  `length(trim(name)) BETWEEN 1 AND 80`; `colors_json` TEXT NOT NULL, json_valid and
  `json_array_length BETWEEN 1 AND 5` (integers `0xRRGGBB`); `created_at`, `updated_at`) STRICT.
  Index `idx_saved_palettes_created (created_at DESC, id DESC)`; listed newest first. The
  repository trims the name and validates 1..=80 characters and 1..=5 colours in
  `0x000000..=0xFFFFFF` (`InvalidInput`); a duplicate name in any case is `AlreadyExists`; update
  or delete of a missing id is `NotFound`. This table implements the planned `color_palettes`
  above with a lower colour limit (5, the palette search maximum); `color_palettes` is not
  created.
- Curated catalogue indexes were **not** stored in SQLite: updated indexes were JSON files under
  `data_dir/catalogs/`, deleted at start-up since v0.5.0
  ([catalogs](../architecture/catalogs.md)).

## Migrations 4 and 5 as implemented (schema v4, v5)

Data-only, non-destructive: `0004_v0_4_0.sql` flags `calyxos` retired and `0005_v0_5_0.sql`
(`user_version` = 5) flags `nasa-svs`, `wallpapers-com`, `artpexels` and `nexwall` retired
(`status = 'retired'`, `enabled = 0`). No table or column changes; no row is deleted. Columns that
only retired providers filled (`attribution_json`, `tones_json`, width/height `0`) stay and are
read back for saved items. Details: [migrations](migrations.md#history).

## Migration 6 as implemented (schema v6, v0.7.0)

Additive: `0006_v0_7_0.sql` creates `hidden_tags` and its two indexes (see the table above) and sets
`user_version` = 6. Nothing else changes. Details: [migrations](migrations.md#history).

## Related

[data-model](data-model.md) · [migrations](migrations.md) · [retention](retention.md) · [integrity](integrity.md)
