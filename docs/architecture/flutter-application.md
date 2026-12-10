# Flutter application architecture

How the Flutter app in `app/` is structured: folders, app shell, theming, navigation wiring, image display and
performance rules. Rules live in [`.agents/rules/flutter.md`](../../.agents/rules/flutter.md); state design is in
[state-management.md](state-management.md). Nothing here is implemented yet: the app is created in v0.1.0.

## Responsibilities

Flutter renders, navigates, holds presentation state and does minimal platform integration. Business logic, HTTP,
normalization, pagination, caching, persistence, downloads and colour processing are in Rust
([ADR-0002](decisions/0002-flutter-ui-rust-core.md)). There is no Dart `domain/` or `data/` layer.

```mermaid
flowchart TD
    W["presentation/ widgets"] --> A["application/ Riverpod notifiers"]
    A --> F["shared/bridge facade (abstract)"]
    F --> G["app/lib/src/rust/ FRB generated"]
    G --> R["Rust core"]
    W --> S["shared/ui (Morph-based widgets)"]
    W --> M["morph_expressive + material_ui"]
```

## Folder structure

```
app/lib/
  main.dart                      init bridge, ProviderScope, runApp
  app/                           app shell: WallHubApp, router, theme, l10n setup, bootstrap
  features/
    explore/        {presentation,application}   browse feed of the active provider
    search/         {presentation,application}   query entry, suggestions/history UI, sort/filter sheet
    provider_selection/ {presentation,application}   navigation drawer, active-provider state
    wallpaper_details/  {presentation,application}   detail screen, fullscreen viewer, download action
    collections/    {presentation,application}   folders (local library)
    favorites/      {presentation,application}
    downloads/      {presentation,application}   progress + history
    color_discovery/ {presentation,application}  colour picker, wallpaper palette, colour-driven discovery
    settings/       {presentation,application}   language, theme, density, API keys, storage
  shared/
    bridge/         facade over the generated API (the only importer of src/rust besides feature application/)
    ui/             widgets built on Morph tokens: wallpaper grid/tile, colour swatch picker, viewer, states
    format/         number, size, date formatting helpers (intl)
  l10n/             ARB files (app_en.arb template, app_es.arb) and generated localizations
  src/rust/         FRB generated Dart (committed, CI-verified; never edited)
```

Rules for the tree:

- `presentation/` never imports `src/rust/`; `application/` and `shared/bridge/` may.
- Features do not import each other's `presentation/`. Cross-feature needs go through `shared/` or through a
  provider exposed by the owning feature's `application/` (e.g. `activeProviderProvider` from
  `provider_selection`).
- Generic widgets in `shared/ui/` contain no provider-specific code; they receive view models built from bridge DTOs.
- Soft limit ~400 lines per Dart file ([architecture rules](../../.agents/rules/architecture.md)).

### Feature scope

| Feature | Owns | Requirement areas |
|---|---|---|
| explore | Feed of the active provider, grid, infinite scroll, pull to refresh | FR-EXPLORE, FR-PAGINATION |
| search | Search bar, query/filter/sort model from capabilities, chips row | FR-SEARCH |
| provider_selection | Drawer, active provider, per-provider auth-required entry | FR-PROVIDER |
| wallpaper_details | Metadata, related, fullscreen zoom, set-aside actions (favorite, folder, download) | FR-DETAIL, FR-DEVICE |
| collections / favorites | Local library views, folder CRUD, item provenance | FR-LIBRARY |
| downloads | Queue, progress, completed list, open/share | FR-DOWNLOAD |
| color_discovery | Colour picker, palettes, colour filter (capability-gated remotely, local in library) | FR-COLOR |
| settings | Language, theme, density, grid options, credentials entry, cache size/clear | FR-SETTINGS, FR-L10N |

Exact requirement ids are in [`docs/product/requirements.md`](../product/requirements.md).

## App shell (`app/lib/app/`)

### Theme and router integration (verified from Morph Expressive v1.0.0 source)

`MorphMaterialApp` (`lib/foundations/theme/morph_material_app.dart`) has a single constructor that takes
`home`, `routes`, `onGenerateRoute`, `navigatorObservers`, `locale`, `localizationsDelegates`, `supportedLocales`,
`appBuilder` and so on. It has **no `.router` variant**, so it cannot take `routerConfig` from go_router. Morph
documents the alternative in its `doc/GETTING_STARTED.md` ("Option 2 - keep your `MaterialApp`"): the app owns
`MaterialApp.router` (from `package:material_ui`), converts the Morph theme with `toThemeData()` and installs `MorphTheme`
in `builder` so it also reaches modal routes. WallHub uses that approach:

```dart
// Conceptual, not final code.
MaterialApp.router(
  routerConfig: router,
  theme: lightMorph.toThemeData(),
  darkTheme: darkMorph.toThemeData(),
  themeMode: settings.themeMode,
  locale: settings.localeOverride,            // null = follow system
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  supportedLocales: AppLocalizations.supportedLocales,
  builder: (context, child) => MorphTheme(
    data: resolvedMorphThemeFor(context),      // light/dark MorphThemeData
    child: child ?? const SizedBox.shrink(),
  ),
);
```

Existing in v1.0.0: `MorphThemeData.light/dark/fromMaterial`, `MorphTheme`, `MorphThemeController`,
`MorphDynamicColorHost`, `MorphMotionScope`, density (`compact | standard | comfortable`). Consequences of not using
`MorphMaterialApp`: its built-in dynamic colouring, auto theming and system-bar handling are not applied for free;
the app shell reproduces only what WallHub needs. Whether Material You dynamic colour is used at all is deferred to the
brand decision ([brand.md](../design/brand.md)). The spike in v0.1.0 must confirm that `go_router`, `flutter_localizations`
and `material_ui` coexist (see [ADR-0015](decisions/0015-morph-expressive-distribution.md)).

Import convention: use `package:morph_expressive/morph_expressive.dart` and `package:material_ui/material_ui.dart`
(with `show` lists as Morph's example does); do not import `package:flutter/material.dart` in feature code, to avoid
name clashes.

### Bootstrap order

```mermaid
sequenceDiagram
    participant Main as main()
    participant Rust as Rust core (FRB)
    participant Store as secure storage
    participant App as ProviderScope + WallHubApp
    Main->>Rust: init bridge, open core (paths from path_provider if needed)
    Main->>Store: read API keys (per provider, on demand)
    Main->>App: runApp(overrides: bridge facade, initial settings)
    App->>Rust: load provider descriptors, active provider, preferences
    App-->>Main: first frame with skeleton while feed loads
```

A bootstrap failure (core cannot open storage) shows a blocking error screen with retry and a redacted diagnostic,
never a blank app ([screen-inventory](../design/screen-inventory.md#bootstrap-error)).

### Localization

`flutter_localizations` + `gen-l10n` (intl), ARB in `app/lib/l10n/`, `en` template and `es`; CI fails on untranslated
messages. System locale by default, manual override persisted. Details: [localization](../design/localization.md).

### Platform integration (minimal)

- Android only. Edge-to-edge system bars, predictive back enabled (`PopScope`-compatible routes).
- `url_launcher` to open the provider page (attribution/source link). `path_provider` only if Rust needs a base path.
- Download completion uses the Android share/open intents through a thin integration; no WallpaperManager, no
  background services ([scope](../product/scope.md)).
- `flutter_secure_storage` for API keys ([ADR-0009](decisions/0009-credential-storage.md)); keys are passed to Rust in memory.

## Image display

Rust fetches thumbnails and previews into a bounded disk cache and returns local file paths
([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md)). Flutter never makes provider HTTP calls and adds no
`cached_network_image`.

- Grid tile: `Image.file(File(path))` wrapped as `ResizeImage` with `width` = tile pixel width
  (`logicalWidth * devicePixelRatio`, rounded up to a bucket to limit distinct cache keys). Same for detail preview.
- A tile shows a placeholder (solid colour from the item's dominant colour if the DTO carries one, else neutral
  surface) until the file path arrives; path arrival and decode never block the UI isolate beyond Flutter's own
  decode thread.
- Fullscreen viewer: `InteractiveViewer` over `Image.file` of the preview, then crossfades to the full-resolution file
  when Rust finishes fetching it; `ResizeImage` limits decode to a maximum side tied to the device screen to bound memory.
- `gaplessPlayback: true` on tiles that change source (feed refresh) to avoid flashes; `errorBuilder` shows a retry tile.
- Flutter's global `ImageCache` limits are lowered for the grid (`maximumSizeBytes` tuned during profiling, initial
  target about 80 MB per [NFR-PERFORMANCE-005](../product/non-functional-requirements.md)) because decoded bitmaps at tile size are small; tuned with DevTools evidence in v0.1.0.

## Performance rules (target 60/90/120 Hz)

1. Grids use `SliverGrid` / `GridView.builder` lazy builders with stable `ValueKey('<providerId>:<externalId>')`.
2. A tile watches only its own item (`select`) and its favourite/download flag; never the whole list.
3. No JSON, hashing, colour extraction or image decoding in Dart. DTOs arrive ready to render.
4. Bounded precache: when the viewport is within the pagination trigger, precache only the next page's first row of
   thumbnails, never the entire page ([state-management](state-management.md#visual-pagination)).
5. Avoid expensive Morph effects in scrolling content: no frosted/glass surfaces (`MorphSurfaceGlass`, kawase blur)
   over the grid, no per-tile shader effects. Morph's own docs flag frosted blur as costly. Skeleton shimmer is limited
   to initial loading, with a bounded number of cells.
6. Tile corners use one shared `RoundedRectangle`/Morph shape token; no per-tile `ClipPath` with saveLayer; use
   `ClipRRect` with `Clip.hardEdge` where clipping is unavoidable.
7. `RepaintBoundary` per tile only if profiling shows benefit; default `GridView` already provides one.
8. Scroll position, not list data, lives in the widget `ScrollController`; list data in Riverpod state.
9. Profile builds only (`flutter run --profile`); a performance claim needs a DevTools capture
   ([NFR-PERFORMANCE-001](../product/non-functional-requirements.md)). Budget: 8.3 ms/frame at 120 Hz for build+raster in grid scroll.
10. Respect reduced motion: Morph follows `disableAnimations`/`reduceMotion` automatically; custom animations in
    `shared/ui` must read `MediaQuery.disableAnimations`.

## Testing hooks

Every screen is testable with a fake bridge facade through provider overrides; widget tests cover loading, ready,
empty, error, offline, auth-required and rate-limited states ([flutter rules](../../.agents/rules/flutter.md)).

## Related

[state-management.md](state-management.md) · [pagination.md](pagination.md) · [provider-system.md](provider-system.md) ·
[design system](../design/design-system.md) · [ADR-0006](decisions/0006-navigation-go-router.md) ·
[ADR-0015](decisions/0015-morph-expressive-distribution.md)
