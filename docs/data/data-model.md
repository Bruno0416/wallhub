# Data model

Conceptual model of WallHub's local data: what the entities are, how they relate and which rules
keep them consistent. Column-level detail is in [schema](schema.md). SQLite is the source of truth
for personal data and is opened only by the Rust core. Planned for v0.1.0 (schema version 1).

## Principles

1. **One identity for a remote wallpaper**: `(provider_id, external_id)`, unique. Everything local
   (favorites, folders, downloads, colours, cached pages) references the surrogate `wallpapers.id`.
2. **Personal data vs cache data**: favorites, folders, folder items, downloads, history, saved
   searches, palettes, preferences are personal and kept until the user deletes them. Cached queries,
   colour analyses and unreferenced wallpaper rows are rebuildable and collected
   ([retention](retention.md)).
3. **No secrets, no image bytes**: credentials never reach SQLite; images live on disk or in
   MediaStore; SQLite stores paths/URIs and metadata only.
4. **Provider-neutral library**: one shared library across providers; each row shows its provider.
5. **Time**: Unix epoch milliseconds, UTC, `INTEGER`. **Ids**: SQLite `INTEGER PRIMARY KEY` for
   local rows; provider ids are text.
6. **JSON columns** only for opaque, versioned structures that are never queried by field
   (`query_json`, `tags_json`, `colors_json`); anything filtered or joined is a real column.

## Entity-relationship diagram

```mermaid
erDiagram
    providers ||--o{ wallpapers : "has"
    providers ||--o{ search_history : "scopes"
    providers ||--o{ saved_searches : "scopes"
    providers ||--o{ provider_preferences : "configures"
    providers ||--o{ cached_queries : "caches"
    wallpapers ||--o| favorites : "is"
    wallpapers ||--o{ folder_items : "belongs"
    folders ||--o{ folder_items : "contains"
    wallpapers ||--o{ downloads : "downloaded as"
    wallpapers ||--o{ wallpaper_colors : "has colours"
    wallpapers ||--o| wallpaper_color_profiles : "has profile"
    cached_queries ||--o{ cached_query_items : "lists"
    wallpapers ||--o{ cached_query_items : "appears in"
    color_palettes
    recent_colors
    app_preferences
```

`color_palettes`, `recent_colors` and `app_preferences` stand alone.

## Entities

| Entity | Meaning | Kind | Notes |
|---|---|---|---|
| `providers` | Registry of known providers (ids from code descriptors) | reference | Rows inserted at startup for descriptors; never deleted: a provider removed from the code is marked `status = 'retired'` so foreign keys from `wallpapers.provider_id` stay valid |
| `wallpapers` | Normalised metadata of any wallpaper the app has seen | shared (cache + library) | Identity unique; thumbnails/original are URLs, not bytes |
| `favorites` | Wallpapers the user starred | personal | 0..1 per wallpaper |
| `folders`, `folder_items` | User collections and membership with order | personal | A wallpaper can be in many folders |
| `downloads` | Download jobs and results | personal | Stores final `content_uri`, hash, status |
| `search_history` | Recent queries per provider | personal, capped | Deduplicated by `query_key` |
| `saved_searches` | Named queries per provider | personal | Opening one explores that provider only |
| `provider_preferences` | Per-provider key/value settings (not credentials) | personal | Whitelisted keys |
| `app_preferences` | Global key/value settings | personal | Whitelisted keys |
| `color_palettes`, `recent_colors` | Saved palettes, recently used colours | personal | Recents capped at 12 |
| `wallpaper_colors`, `wallpaper_color_profiles` | Dominant colours and classification flags | derived | Recomputable; versioned |
| `cached_queries`, `cached_query_items` | Search pages as ordered wallpaper ids | cache | TTL and size bounded |

## Invariants

- A `folder_items`, `favorites` or `downloads` row always references an existing wallpaper
  (foreign keys with `RESTRICT`); the collector never deletes a referenced wallpaper.
- `(provider_id, external_id)` is unique; upserts update metadata and `last_seen_at`.
- At most one active (`queued|running|committing`) download per wallpaper.
- Folder names are unique ignoring case; membership order is contiguous or at least strictly ordered by `position`.
- `wallpapers.provider_id` must exist in `providers`; unknown provider ids in old data (a provider
  removed in a later version) keep their rows and are shown read-only.
- Persisted URLs never contain credentials; the writer rejects URLs with `apikey|key|token` query
  parameters.

## Related

[schema](schema.md) · [migrations](migrations.md) · [retention](retention.md) · [integrity](integrity.md) ·
[local-library](../architecture/local-library.md)
