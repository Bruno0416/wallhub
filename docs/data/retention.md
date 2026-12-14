# Retention and cleanup

What data is kept, for how long, and how cleanup runs. Caches and their bounds:
[cache](../architecture/cache.md). Planned for v0.1.0. There is no WallHub server, so retention only
concerns the device.

## Retention table

| Data | Kept until | Cleanup rule |
|---|---|---|
| Favorites, folders, folder items | User deletes | Never automatic |
| Downloads: `succeeded` | User removes the history entry | Never automatic; rows for files deleted outside the app are flagged `file_missing` |
| Downloads: `failed`, `cancelled` | 30 days | Deleted by the collector |
| Search history | Cap 100 rows per provider | Oldest `last_used_at` removed on insert; "Clear history" deletes all |
| Saved searches, palettes | User deletes | - |
| Recent colours | Cap 12 | Oldest removed on insert |
| Provider/app preferences | Until reset | "Reset local data" |
| `wallpapers` referenced by favorites, folders, downloads or a cached page | While referenced | Not collected |
| `wallpapers` unreferenced | 30 days after `last_seen_at` | Collected (cascades colour rows) |
| `cached_queries` + items | `expires_at + 24 h` stale window, max 2,000 rows | Expired rows then oldest `fetched_at` deleted |
| `wallpaper_colors` / profiles | With their wallpaper; replaced on `algo_version` change | Cascade |
| Thumbnails, previews | LRU within size bounds | [cache](../architecture/cache.md) |
| Temp download files | Until the job ends | Deleted at job end and at startup |
| Logs | In-memory ring buffer (2,000 events); no log file in release builds | Lost at process exit unless the user exports |
| Credentials | In Keystore-backed storage until the user removes them | Not in SQLite; removing a key also purges that provider's cache |

## Collector

- Runs once per process, 10 s after startup, in `spawn_blocking`, and after "Clear cache" /
  credential changes. No timers or background services.
- Works in batches of at most 500 rows per transaction so it never blocks writers for long
  ([integrity](integrity.md)); stops early when its cancel token fires (for example at shutdown) and
  resumes at the next run.
- Order: expired `cached_queries` (cascade items) then unreferenced `wallpapers` older than 30
  days (a `NOT EXISTS` check on `favorites`, `folder_items`, `downloads`, `cached_query_items`) then
  old failed/cancelled downloads then stale colour rows.
- Logs counts at info level (no content).

## User-initiated deletion

| Action | Effect |
|---|---|
| Clear cache | Thumbnails, previews, `cached_queries`; library untouched |
| Clear history | `search_history` |
| Remove download entry | Deletes the row only; the gallery file stays (stated in the UI) |
| Reset local data | Closes the DB, deletes the database files and caches, clears preferences; credentials in Keystore storage are removed separately by the Kotlin `SecretStore`; confirmation required |

## Related

[integrity](integrity.md) · [schema](schema.md) · [security](../architecture/security.md)
