# Hidden tags (v0.7.0)

Hidden tags let the user stop seeing wallpapers that carry tags they do not want. Decision record:
[ADR-0029](../architecture/decisions/0029-hidden-tags.md).

## Behaviour

- **Where to manage:** Settings → Hidden tags. Empty state explains the feature with examples; the
  app ships with no hidden tags.
- **Add / edit / delete / undo:** a tag is free text (multi-word allowed, 1–64 characters). Each
  entry applies to every provider or to one provider. Deleting shows Undo. "Clear all" asks for
  confirmation. A master switch turns the whole list off without deleting it.
- **From a wallpaper:** long-press a tag in Detail (or use the TalkBack action) → "Hide this tag",
  with Undo. Tags hidden this way are scoped to that provider and keep its tag id.
- **Matching:** exact, case-insensitive, whitespace-normalised. `model` hides `Model` and
  `  model `, never `model kit` or `supermodel`.
- **Where it applies:** Explore, Search, tag, colour and similar results, saved searches and the
  viewer pager (it pages the same feed). Changing the list reloads open feeds.
- **Where it never applies:** Favourites, Collections and Downloads — the user's own library.
- **Searching a hidden tag on purpose:** the search shows it, with a short notice and a
  "Manage hidden tags" action.

## Per provider

| Provider | How | Notes |
|---|---|---|
| Wallhaven | Native: `-tag` / `-"multi word"` terms added to the search | The first hidden tags that fit 30 terms and 268 characters apply (more → "only some apply" notice). Not applicable to an exact tag search (`id:N` cannot be combined; notice shown) |
| Alpha Coders | Local refinement: listing items carry their tags; matching items are dropped | Bounded look-ahead per request; when many results are hidden the feed pauses with a "scan more" action instead of looping |

## Privacy

The list is stored only on the device (SQLite, schema v6) and is never uploaded anywhere by the
app. For Wallhaven, hidden tags are part of the search request sent to Wallhaven (that is how the
provider excludes them); Alpha Coders never receives them. Clearing app data or uninstalling
removes the list.
