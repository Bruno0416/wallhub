# Components sheet

[`components-light.png`](components-light.png) and [`components-dark.png`](components-dark.png): the Morph Expressive 1.0.0
components WallHub will use, drawn under their real Morph class names with WallHub token roles
([`../tokens/`](../tokens/)). Every class named here was found in `morph_expressive-1.0.0/lib/components/` (and, for enums, in the
component `enums/` folders). Nothing is invented: if Morph lacks something, it is listed under "Not in Morph" and not drawn as if
it existed.

The sheet is a visual specification drawn in SVG from the tokens (colours from `colors-data.json`, radii and heights from
`wallhub.tokens.json`, text in Plus Jakarta Sans, icons from `fluent_icons_kit`). It is **not** a screenshot of Flutter widgets:
the real evidence is the golden tests of v0.1.0. Regenerate with `design/tools/system_render.sh`.

## Component map

| Sheet block | Morph classes (verified) | Token roles and shapes | WallHub usage |
|---|---|---|---|
| Buttons | `MorphButton`, `MorphButtonStyle` (filled, outlined, text, elevated, tonal), `MorphButtonShape`, `MorphButtonSize` | filled `primary`/`onPrimary`; tonal `secondaryContainer`/`onSecondaryContainer`; outlined `outline`; danger `error`; heights `component.button.*` (xs 32, sm 40, md 56) | Download (filled, md), Add to folder (tonal), dialog actions (text), destructive confirm (danger) |
| Icon buttons, async button | `MorphIconButton`, `MorphIconButtonShapes`, `MorphAsyncButton` | `onSurfaceVariant` icons, tonal container for toggled state; 48 dp target | Favourite, share, more; download button that becomes progress |
| FABs | `MorphFab`, `MorphFabColor`, `MorphFabSize`, `MorphExtendedFab`, `MorphFabMenu` | `primaryContainer`/`onPrimaryContainer`, `shape.large`, elevation level 3 | Optional: refresh or scroll-to-top; none required in v0.1.0 |
| Chips | `MorphChip` with `MorphChipType` (assist, filter, input, suggestion), `MorphChipGroup`, `MorphChipToggle` | height `component.chip.height` 32, `shape.large`; selected `secondaryContainer`; outline `outlineVariant` | Provider-declared filters: categories, purity, sort, resolution, ratio; applied input chips |
| Segmented controls | `MorphSegmentedToggle`, `MorphSegmentedButton` | `surfaceContainerHigh` track, `secondaryContainer` selected | Library switch (Favourites, Collections, Downloads); grid density |
| Selection controls | `MorphSwitch`, `MorphCheckbox`, `MorphRadio`, `MorphSlider` | `primary`, `onPrimary`, `outline`, `secondaryContainer` track | Settings, filter sheet, tolerance of colour matching (local) |
| Text field | `MorphTextField` | `outline`, `primary` label, `onSurfaceVariant` supporting | Folder name, API key (Settings only) |
| Badge, tooltip, divider | `MorphBadge`, `MorphTooltip`, `MorphDivider` | `error` badge, `inverseSurface` tooltip, `outlineVariant` | Download count, icon-only hints; provider badge is an app-level component |
| App bars | `MorphAppBar`, `MorphSelectionAppBar`, `MorphToolbar` | `surface`, selection `secondaryContainer`, titleLarge | Explore bar with provider name and menu; selection mode in grids |
| Search | `MorphSearchBar`, `MorphSliverSearchBar`, `MorphSearchAnchor`, `MorphSearchController` | `surfaceContainerHigh`, full shape, 56 dp | "Search Wallhaven" (always names the active provider) |
| Navigation | `MorphNavigationBar` (+ `Destination`, host), `MorphNavigationRail`, `MorphNavigationDrawer` (+ `Destination`, `Section`) | `surfaceContainer` bar, `secondaryContainer` indicator, filled icon when active | Bar with Explore, Library, Colours (compact); rail on wider screens; provider drawer |
| Menus | `MorphMenu`, `MorphDropdownMenu` | `surfaceContainer`, `shape.extraSmall`, level 2 | Sort and option menus from chips, tile long-press |
| Cards | `MorphCard`, `MorphCardType` (elevated, filled, outlined), `MorphCardContainerTransform` | `surfaceContainerHighest`, `outlineVariant`, `shape.medium` | Folder cards, settings groups; container transform for tile to detail |
| Lists | `MorphList`, `MorphListItem`, `MorphListAvatar`, `MorphListImage` | `onSurface` / `onSurfaceVariant`, 72 dp rows | Downloads, settings, provider list, recent searches |
| Dialog | `MorphDialog`, `MorphDialogActions`, `MorphAdaptiveDialog` | `surfaceContainerHigh`, `shape.extraLarge` 28, scrim | Confirmations (clear cache, delete folder) |
| Bottom sheet | `MorphBottomSheet`, `MorphBottomSheetHeader`, `MorphBottomSheetDragHandle` | `surfaceContainerLow`, top radius `shape.extraLarge` | Filters sheet; add to folder |
| Snackbar | `MorphSnackbar`, `MorphSnackbarHost` | `inverseSurface`, `onInverseSurface`, `inversePrimary` action, `shape.small` | Undo, download started, errors that are not blocking |
| Progress and loading | `MorphProgressIndicator` (linear, circular, wavy), `MorphLoadingIndicator`, `MorphExpressiveLoadingIndicator`, `MorphSkeleton`, `MorphRefreshIndicator` | `primary` over `secondaryContainer` | Download progress, first page loading, pull to refresh |
| Other | `MorphPageIndicator`, `MorphCarousel`, `MorphSideSheet`, `MorphTabs` | n/a | Not used in v0.1.0 beyond what the sheet notes |

## Not in Morph (must be built in `app/lib/shared/ui/` on Morph tokens)

`WallpaperGrid` / `WallpaperTile`, `ProviderBadge`, `ColorSwatchPicker`, `StateView`, `PagedFooter`, `WallpaperViewer`
(see [`docs/design/design-system.md`](../../../docs/design/design-system.md)). The product studies draw them as concepts only.

## Notes

- Icons: Fluent System Icons via `fluent_icons_kit` (see [`../iconography/`](../iconography/README.md)); active = filled.
- Where the drawn proportions come from Material 3 Expressive defaults rather than a Morph constant (for example the 80 dp
  navigation bar, 56 dp search bar), the Flutter goldens of v0.1.0 are the authority; adjust this sheet when they differ.
- No glassmorphism, no heavy borders, no gradients on components; wallpapers are the protagonists.
