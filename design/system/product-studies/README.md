# Product studies

Six conceptual phone screens (412 x 915 dp, each in light and dark; PNGs are 2x), plus [`overview.png`](overview.png). Every
frame is captioned **"Concept, not final UI"**. They explore layout, hierarchy and the single-provider model with the real
Morph components and the WallHub tokens; they are not commitments.

| # | Study | Files | What it shows |
|---|---|---|---|
| 1 | Explore | `1-explore-{light,dark}.png` | App bar with the provider name (Wallhaven), `MorphSearchBar` ("Search Wallhaven"), chips row (sort, categories, resolution), two-column wallpaper grid, `MorphNavigationBar` (Explore, Library, Colours) |
| 2 | Provider drawer | `2-drawer-*.png` | `MorphNavigationDrawer`: provider list with the active provider highlighted and per-provider settings icons, Library shortcuts, Settings, About. No "All providers", no account or login |
| 3 | Search | `3-search-*.png` | Search within the active provider only: "Search Wallhaven", scope line, Wallhaven's own capability chips (categories general/anime/people; purity SFW/sketchy, NSFW locked behind an API key; sorting relevance/date added/views/favorites/toplist/random; resolution, ratio), a note that orientation is a local refinement, local recent searches |
| 4 | Colour selector | `4-colours-*.png` | The provider's fixed palette of 29 colours, labelled as a provider capability, drawn with the provider's own values (kept in [`wallhaven-palette.json`](wallhaven-palette.json), provider data and not a WallHub colour); selection ring uses the UI `primary`, clearly separate from brand colours |
| 5 | Wallpaper detail | `5-detail-*.png` | Full-bleed image with top and bottom scrims, provider of origin, resolution, ratio, type and size, tags, actions: Download, Favourite, Add to folder, Open source, Share link. No "set as wallpaper" button (out of scope) |
| 6 | Library | `6-library-*.png` | Unified local library: segmented toggle (Favourites, Collections, Downloads), folders row, favourites grid where every item carries its provider-of-origin badge |

## Rules followed

- One remote provider per exploration context: the title, search label and chips all say Wallhaven; nothing mixes providers in a
  remote feed. Only the local Library mixes items, and each item shows its origin.
- Controls come from declared capabilities (Wallhaven API enums in
  [`docs/providers/wallhaven.md`](../../../docs/providers/wallhaven.md)); local-only refinements are labelled as local.
- Morph proportions: 48 dp touch targets, 56 dp search bar, 80 dp navigation bar, 32 dp chips, status and gesture bars drawn.
- Thumbnails are the brand's own abstract wallpapers (`design/brand/graphics/wallpapers`), scaled and cropped; no photographs and no
  invented Wallhaven content. Titles, sizes and counts in the frames are placeholders.
- Colours come from the tokens at render time (`design/system/tokens/`); the studies carry no hard-coded hex values.

## Caveats

- Study 2 lists Alpha Coders and NASA SVS to show how a multi-provider drawer would look; v0.1.0 ships Wallhaven only
  ([providers overview](../../../docs/providers/overview.md)), and the drawer lists only providers available in that version.
  Likewise the mixed provider badges in study 6 are a post-v0.1.0 illustration.
- The status bar and gesture bar are drawn for context. Icons are Fluent glyphs from `fluent_icons_kit`.
- Not verified on a device; the Flutter goldens replace these frames.

Regenerate: `design/tools/system_render.sh`.
