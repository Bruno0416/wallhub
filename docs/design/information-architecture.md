# Information architecture

Screens, navigation model and where each product capability lives. Routing mechanics:
[ADR-0006](../architecture/decisions/0006-navigation-go-router.md). Screen states: [screen-inventory](screen-inventory.md).

## Model

WallHub has two spaces:

- **Remote exploration**: browse and search the **one active provider**. Chosen in the provider drawer.
- **Local library**: favourites, folders (collections) and downloads from any provider, with provider of origin shown on
  every item.

```mermaid
flowchart TD
    Shell["App shell"] --> Explore["Explore (active provider)"]
    Shell --> Library["Library"]
    Shell --> Colors["Colours"]
    Explore -->|menu button| Drawer["Provider drawer"]
    Drawer -->|select provider| Explore
    Drawer --> Settings["Settings"]
    Explore --> SearchUI["Search + chips + filters sheet"]
    Explore --> Detail["Wallpaper details"]
    Library --> Fav["Favourites"]
    Library --> Col["Collections / folder"]
    Library --> Dl["Downloads"]
    Col --> Detail
    Fav --> Detail
    Dl --> Detail
    Colors --> Explore
    Detail --> Viewer["Fullscreen viewer"]
    Detail -->|related / tag / colour| Explore
```

## Top-level destinations

Compact width: a bottom navigation bar (`ShortNavigationBar`) with **Explore** and **Library**; colour search is a colour wheel sheet opened from the search form, not a tab (Figma correction A, [session 04](../project/session-04-native-migration.md)). Medium and expanded widths: a
navigation rail instead ([responsive-layout](responsive-layout.md)); the adaptive rail is not implemented in v0.1.0. Settings is reached from the drawer footer.

| Destination | Contains |
|---|---|
| Explore | App bar with provider name and menu button, search bar, chips row, wallpaper grid of the active provider |
| Library | Segmented switch (`SegmentedPills`, role tab): Favourites, Collections, Downloads, over a horizontal pager: tap a tab or swipe between sections; the indicator follows the finger. Local search/filter, labelled as local |
| Colours | Colour picker and palette-driven discovery. For the active provider only if it declares a colour capability; local colour filter over the library otherwise; the screen says which scope is in use |

## Provider drawer

Modal navigation drawer ([design-system](design-system.md)), opened from the Explore app bar (menu button) and by edge swipe.

- Headline: "Providers". One destination per provider **available in this version** (v0.1.0: Wallhaven). Each row:
  provider name, small status line (for example "API key set", "Key required", "Rate limited - 40 s") and a lock/key
  hint only when a capability needs auth. Providers that have settings (credentials, content preferences) show a trailing
  **settings** icon button on the row that opens that provider's settings (pushed route, FR-PROVIDER-005); providers
  without settings show none. Tapping the rest of the row selects the provider.
- Selecting a row sets the active provider and closes the drawer. No "All providers" row, ever.
- Footer section: **Settings** and **About / licences**.
- A provider that needs a key before any use (planned for later versions) opens Explore in the auth-required state
  with a button to Settings; the key flow stays in Settings.
- The drawer is hidden on screens where it makes no sense (details, viewer). In expanded layouts it can be a permanent
  drawer type.

## Navigation behaviour

| Action | Result |
|---|---|
| Switch provider | State change only; Explore shows that provider's last state (same filters, scroll, items); no history entry |
| Open a wallpaper | Detail pushed over the shell; shared-element/container transition from the tile (`heroElement`/`heroBounds` from the [motion library](../libraries/motion.md)) |
| Back from detail | Returns to origin at the same scroll position |
| Back at Explore root | Leaves the app (or returns to the previous shell destination) |
| Tag / related / colour from detail | Returns to Explore of the **same provider as the item** with the query applied; if the item is from the library and its provider is not the active one, the drawer selection changes to it first (the user sees the provider name change) |

## Content placement

| Need | Location |
|---|---|
| Search text, sort, filters, categories, colours | Explore (capabilities of active provider) |
| Favourite, add to folder, download, share link | Tile long-press menu / selection mode, detail screen |
| Provenance, licence, source link, uploader/artist | Detail screen (metadata section) and library item sheet |
| API key, language, theme, grid density, cache | Settings |
| Download queue and progress | Library > Downloads (and a snackbar/notification on completion) |

## Related

[screen-inventory.md](screen-inventory.md) · [interactions.md](interactions.md) · [responsive-layout.md](responsive-layout.md)
