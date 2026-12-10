# Local library

How favorites, folders ("collections"), downloads, search history and saved searches form one
shared local library. Persistence details are in [`docs/data/`](../data/data-model.md); the
product rules in FR-LIBRARY ([requirements](../product/requirements.md)). Planned for v0.1.0.

## Model in one paragraph

A `wallpapers` row represents one remote wallpaper by identity `(provider_id, external_id)`. Favorites,
folder membership, downloads and colour data reference that row. The library is therefore provider
neutral in storage but **every list item carries its provider** and the UI always shows it. Library
screens may mix providers; remote exploration never does ([ADR-0003](decisions/0003-single-active-provider.md)).

```mermaid
flowchart LR
    Feed["Remote feed (one provider)"] -->|"upsert summaries"| W[("wallpapers")]
    W --- Fav["favorites"]
    W --- Fold["folder_items -> folders"]
    W --- Dl["downloads"]
    W --- Col["wallpaper_colors"]
    Hist["search_history / saved_searches"] -.->|"provider_id + query"| Feed
```

## Use-cases (`library::LibraryService`)

| Use-case | Behaviour |
|---|---|
| Add/remove favorite | Upsert wallpaper row from the summary the user saw, insert/delete `favorites`; idempotent |
| Create/rename/delete folder | Name unique case-insensitively; delete removes memberships, not wallpapers |
| Add/remove/reorder folder items | Many folders per wallpaper; `position` for manual order |
| List with filters | Provider (optional filter, never required), folder, text (title/tags local match), sort by added date; keyset pagination (not offset) over `(added_at, id)` so lists stay stable while editing |
| Item state lookup | `item_states(refs[])` returns `{favorite, folders[], downloaded}` for a page of refs in one query; feeds use it to decorate tiles |
| History | Record query on submit (dedup by `(provider_id, query_key)`, increment `use_count`); capped at 100 per provider, oldest removed; user can clear |
| Saved searches | Named `(provider_id, query_json)`; opening one opens a feed for that provider only |
| Provider preferences | Default filters, thumbnail size, enabled flag, last query per provider |

## Offline behaviour

Library lists read only SQLite plus the thumbnail cache: they work offline for items whose
thumbnails are cached. Missing thumbnails show a placeholder and retry when online; the original
file of a downloaded item opens from its stored `content_uri`. If a file was deleted outside the app,
`exists(uri)` sets `downloads.file_missing = 1` on next view ([downloads](downloads.md)).

## Rules

- Wallpaper rows from browsing are cache-like until referenced; garbage collection and retention are
  in [retention](../data/retention.md). A row referenced by favorites/folders/downloads is never
  collected.
- Removing a favorite does not delete a downloaded file; removing a download record does not delete
  the gallery file (the UI states this).
- Library queries are paginated at the repository level (default page 50) and never load all rows.
- No cross-provider ranking in library: sorts are by local timestamps or title only.
- Library data never leaves the device; there is no export/import in v0.1.0 (planned decision
  tracked in [open questions](../project/open-questions.md)).

## Related

[module-boundaries](module-boundaries.md) · [`docs/data/schema.md`](../data/schema.md) · [downloads](downloads.md)
