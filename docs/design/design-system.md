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

Build in `app/lib/shared/widgets/` on Morph tokens, record here, upstream later through the owner's Morph repository.

Verified Morph API lookup for the UI team: [morph-usage.md](morph-usage.md).

| Gap | WallHub component | Constraints |
|---|---|---|
| No colour picker (only date/time pickers) | `ColorSwatchPicker` (palette-driven) and `ColorFreePicker` (hue ring + tolerance) | 48 dp targets, semantic names, uses `MorphShape` and colour roles |
| No grid or image widgets | `WallpaperGrid` (sliver, lazy, stable keys) and `WallpaperTile` (`Image.file` + `ResizeImage`, favourite/provider badge, placeholder) | No frosted surfaces, no per-tile shaders; see performance rules |
| No fullscreen/zoom viewer | `WallpaperViewer` over `InteractiveViewer` | Chrome with scrim, reduced-motion aware |
| No standard state screens | `StateView` (empty/error/offline/auth/rate-limited) | Built on Morph typography and buttons |
| No pagination footer | `PagedFooter` | See [visual pagination](../architecture/state-management.md#visual-pagination) |
| No provider badge | `ProviderBadge` (name/short mark; never provider-specific logic) | Uses descriptor display name |
| `MorphMaterialApp` has only a `home:` constructor, no `.router` | `AppTheme.builder` + `MaterialApp.router` | Upstream: a `MorphMaterialApp.router` (or a public builder) so apps need not re-wire `MorphTheme` |
| `MorphTheme` replaces the Material `Theme` of its subtree with `toThemeData()` and drops host styling (snackbar, dialog, bottom sheet, scaffold colour) | `AppTheme.builder` re-installs the app `Theme` inside `MorphTheme` | Upstream: let `MorphThemeData` carry or merge host `ThemeData` overrides (`morph_resolved_theme.dart:50-56`) |
| `MorphSnackbar` paints `surfaceContainerHigh`, not `inverseSurface` / `onInverseSurface` / `inversePrimary`; no theme colour override | `showAppSnackBar` (Material `SnackBar` + theme) | Upstream: colour roles on `MorphSnackbarTheme` (`morph_snackbar_theme.dart:99`) |
| `MorphColorScheme` has no success/warning/info containers, `onImage` or `imageScrim` | `ExtraColorRoles` (`ThemeExtension`) | Upstream candidate: container roles for `info`/`success`/`warning` |
| `MorphSkeleton` needs a fragment shader and has no static mode tied to the shared tokens | `SkeletonBox` / `SkeletonGrid` (colour pulse between two surface roles, static under reduced motion) | Revisit if Morph adds a shader-free, token-driven skeleton |
| `MorphVariableFontConfig` always adds `opsz`/`GRAD` axes unless disabled; Flutter does not map `fontWeight` to `wght` for a single variable asset | `appTextStyle` sets `FontVariation('wght', w)` explicitly | Upstream: a per-font axis allow-list |
| No selectable colour swatch | `ColorSwatchButton` (48 dp target, contrast-aware outline, check + ring + semantic `selected`) | Feeds the palette-driven `ColorSwatchPicker` row above |
| `MorphNavigationBar` / drawer take `IconData` / `Widget` with no filled/regular pair type | `AppIcon` (`regular`/`filled`) and `AppIcons` | Possible upstream `MorphIconPair` |

Generic widgets must not import provider code or switch on provider ids.

## Token usage rules

No hard-coded colours, radii, durations, spacing or text styles in feature code: read them from Morph theme extensions
and `Theme`. The canonical values are in
[`design/system/tokens/wallhub.tokens.json`](../../design/system/tokens/wallhub.tokens.json) (DTCG-compatible), with the
mapping to Dart, Morph and CSS documented in [`design/system/tokens/README.md`](../../design/system/tokens/README.md).
Anything Morph tokens do not express (grid gutter, tile radius, scrim opacity) is defined once in
`app/lib/shared/widgets/tokens.dart`, mirrored from the JSON.

| Area | Decision | Source |
|---|---|---|
| Colour | `MorphColorScheme` built with the const constructor from the token roles (light, dark; AMOLED is a future option). Not `fromSeed`: one seed cannot produce the violet/azure/mint roles. Dynamic colour off in v0.1.0. | [brand-colors.md](../../design/brand/guidelines/brand-colors.md), [contrast report](../../design/system/accessibility/contrast-report.md) |
| Typography | Plus Jakarta Sans (OFL 1.1, variable `wght` 200–800) on the full M3 type scale of `MorphTypography`; `enableOpsz: false` (no optical-size axis) | [typography.md](../../design/brand/guidelines/typography.md), [type-scale.png](../../design/system/typography/type-scale.png) |
| Shape | `MorphShapes` scale; WallHub usage per surface | [shapes/README.md](../../design/system/shapes/README.md) |
| Motion | `MorphMotion` durations, curves and springs per interaction; reduced motion | [motion/README.md](../../design/system/motion/README.md) |
| Icons | Fluent System Icons through `fluent_icons_kit` (already a Morph dependency), line inactive / filled active | [iconography/README.md](../../design/system/iconography/README.md) |
| Components | Real Morph components and the token roles they use | [components/README.md](../../design/system/components/README.md) |

### Anti-divergence

The JSON is the single source. The Dart theme is generated or hand-mirrored from it in v0.1.0, and a unit test
compares the Dart `MorphColorScheme` values with the JSON (follow-up recorded in the tokens README). The CSS file is
generated by `design/tools/tokens_build.py`. `tokens_build.py --check` fails on any required contrast pair below AA.

## Product concept studies

Six conceptual screens (exploration grid, provider drawer, per-provider search with capability chips, colour selector,
wallpaper detail, local library) in light and dark live in
[`design/system/product-studies/`](../../design/system/product-studies/README.md). They are concepts that respect the
product invariants, not final UI; v0.1.0 builds the real screens with Morph components.

## Verification

Visual changes need light and dark screenshots plus large text, per
[visual-review checklist](../../.agents/checklists/visual-review.md). A v0.1.0 spike must prove: release build with Morph
shaders on Android (Impeller), coexistence with go_router and `flutter_localizations`.

## Related

[principles.md](principles.md) · [brand.md](brand.md) · [responsive-layout.md](responsive-layout.md)
