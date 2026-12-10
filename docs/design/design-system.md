# Design system

How WallHub uses Morph Expressive (`morph_expressive` 1.0.0, Material 3 Expressive), which WallHub needs it covers, and
what must be built in the app. Distribution decision: [ADR-0015](../architecture/decisions/0015-morph-expressive-distribution.md).
Usage rules: [`.agents/rules/design-system.md`](../../.agents/rules/design-system.md). Class names below were verified
against the `v1.0.0` source; do not use names that are not listed in the package's exports.

## Setup

Imports: `package:morph_expressive/morph_expressive.dart` (exports components and foundations, plus `FluentIcons`) and
`package:material_ui/material_ui.dart`. Theme wiring (`toThemeData()` + `MorphTheme` in `builder`, because
`MorphMaterialApp` has no router constructor) is in
[flutter-application](../architecture/flutter-application.md#theme-and-router-integration-verified-from-morph-expressive-v100-source).

## Inventory mapped to WallHub needs

| WallHub need | Morph component (verified) | Notes |
|---|---|---|
| Provider drawer | `MorphNavigationDrawer`, `MorphNavigationDestination`, `MorphNavigationDrawerSection`, `MorphNavigationDrawerController`, `MorphNavigationDrawerType` | Sections: Providers / Library shortcuts optional / Settings |
| Bottom navigation, rail | `MorphNavigationBar` (+ host), `MorphNavigationRail` | Size-class switch |
| Filter and sort chips | `MorphChip` (`.filter`, `.assist`, `.suggestion`), `MorphChipGroup`, `MorphChipToggle` | Organic chip shader exists; keep to the chips row |
| Option menus from chips | `MorphMenu`, `MorphDropdownMenu` | Chip-to-menu transform |
| Search | `MorphSearchBar`, `MorphSliverSearchBar`, `MorphSearchAnchor`, `MorphSearchController` | Recent queries/suggestions in the anchor view |
| Filters sheet | `MorphBottomSheet` (`show`, `showAdaptive`) | Side sheet (`MorphSideSheet`) for expanded layouts |
| App bars | `MorphAppBar`, `MorphSelectionAppBar`, toolbars | Selection mode |
| Library switch | `MorphSegmentedToggle`, `MorphSegmentedButton`, tabs | |
| Buttons | `MorphButton` (variants primary/secondary/tertiary/muted/danger), `MorphIconButton`, `MorphAsyncButton`, `MorphFab`, `MorphFabMenu` | Download uses `MorphAsyncButton` or custom progress |
| Loading | `MorphSkeleton`, `MorphSkeletonGroup`, `MorphLoadingIndicator`, `MorphProgressIndicator` (linear/circular/wavy), `MorphRefreshIndicator` | |
| Feedback | `MorphSnackbar` (`show`), `MorphDialog`, `MorphTooltip`, `MorphBadge` | Undo snackbars |
| Cards and transitions | `MorphCard`, `MorphCardContainerTransform`, `MorphFabContainerTransform` | Tile to detail transform |
| Forms | `MorphTextField`, `MorphSlider`, switch/checkbox/radio controls | Folder name, tolerance, settings |
| Lists | `MorphList` family | Settings, downloads rows |
| Icons | `FluentIcons` (via `fluent_icons_kit`) | |
| Motion | `MorphMotion`, `MorphSpring`, `MorphMotionScope` | Reduced motion automatic |
| Theme | `MorphThemeData.light/dark`, `MorphTheme`, `MorphThemeController`, `MorphColorScheme`, `MorphVariant`, density, shape (`MorphShapes`) | Tokens for all colour/shape/motion |

## Gaps and upstream candidates

Build in `app/lib/shared/ui/` on Morph tokens, record here, upstream later through the owner's Morph repository.

| Gap | WallHub component | Constraints |
|---|---|---|
| No colour picker (only date/time pickers) | `ColorSwatchPicker` (palette-driven) and `ColorFreePicker` (hue ring + tolerance) | 48 dp targets, semantic names, uses `MorphShape` and colour roles |
| No grid or image widgets | `WallpaperGrid` (sliver, lazy, stable keys) and `WallpaperTile` (`Image.file` + `ResizeImage`, favourite/provider badge, placeholder) | No frosted surfaces, no per-tile shaders; see performance rules |
| No fullscreen/zoom viewer | `WallpaperViewer` over `InteractiveViewer` | Chrome with scrim, reduced-motion aware |
| No standard state screens | `StateView` (empty/error/offline/auth/rate-limited) | Built on Morph typography and buttons |
| No pagination footer | `PagedFooter` | See [visual pagination](../architecture/state-management.md#visual-pagination) |
| No provider badge | `ProviderBadge` (name/short mark; never provider-specific logic) | Uses descriptor display name |

Generic widgets must not import provider code or switch on provider ids.

## Token usage rules

No hard-coded colours, radii, durations, spacing or text styles in feature code: read them from Morph theme extensions
and `Theme`. Anything WallHub needs that Morph tokens do not express (grid gutter, tile radius, scrim opacity) is defined once
as an app-level token file `app/lib/shared/ui/tokens.dart`, derived from Morph's spacing/shape tokens, and referenced
everywhere. **Requirements for future WallHub design tokens** (decided after brand approval):

- Brand seed colour feeding `MorphThemeData.light/dark(seedColor: ...)`; neutral-first palette so wallpapers dominate.
- Typography choice (Morph `typeface` / `fontFamily` configuration) with licence allowing app embedding.
- Grid tokens: gutter, tile corner radius, badge size, scrim gradient stops.
- Iconography choices (FluentIcons line/filled weights) and the app icon.
- Motion set: which Morph springs are used for tile, chip, drawer, viewer.

## Deferred until brand approval

Seed colour and final palette, brand typography, custom iconography, launcher icon and splash, empty-state illustrations,
whether Material You dynamic colour is allowed to override the brand palette. Until then development uses Morph defaults
with a neutral placeholder seed marked `TODO(brand)`; screenshots are not brand-representative ([brand.md](brand.md)).

## Verification

Visual changes need light and dark screenshots plus large text, per
[visual-review checklist](../../.agents/checklists/visual-review.md). A v0.1.0 spike must prove: release build with Morph
shaders on Android (Impeller), coexistence with go_router and `flutter_localizations`.

## Related

[principles.md](principles.md) · [brand.md](brand.md) · [responsive-layout.md](responsive-layout.md)
