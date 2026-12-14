# Android design system (Kotlin + Compose, Material 3 Expressive)

Status: native migration, session 04. Applies to `android/app`. The approved Figma prototype is the
visual source of truth; `design/system/tokens/wallhub.tokens.json` is the cross-check (all Material
colour roles in both match exactly). Brand assets (logo, wordmark) are never recoloured by the
theme.

## Theme

`AppTheme(themeMode, useDeviceColors, content)` in `app/theme/AppTheme.kt` wraps
`MaterialExpressiveTheme(colorScheme, motionScheme = MotionScheme.expressive(), typography, shapes)`.
The experimental opt-in (`ExperimentalMaterial3ExpressiveApi`) is contained in the theme and in the
few components that need it (`AppLoadingIndicator`, `WallpaperTile`).

| Piece | File | Notes |
|---|---|---|
| `ThemeMode { System, Light, Dark }`, `resolveDarkTheme`, `supportsDynamicColor` | `ThemeMode.kt` | Pure, unit-tested |
| `AppPalette.lightScheme / darkScheme` | `AppColors.kt` | Approved palette |
| `AppColors` (extended) | `AppColors.kt` | Read with `AppTheme.colors` |
| `AppTypography`, `GoogleSansFlex` | `AppTypography.kt` | See below |
| `AppShapes`, `Radii`, `GroupPosition` | `AppShapes.kt` | Radius tokens and grouped-list shapes |
| `Dimens` | `Dimens.kt` | Space, margin, gutter and size tokens |

### Material You

`useDeviceColors = true` and API >= 31 selects `dynamicLightColorScheme` / `dynamicDarkColorScheme`
(chosen or system dark mode respected). On API 29-30 or when off, the approved palette is used.
`AppColors.forDynamic` keeps the status and image colours, and derives `selected` /
`onSelected` (secondary container), `focused` (primary), `skeleton` (surfaceContainerHigh) and
`shimmer` (surfaceBright) from the dynamic scheme.

### System bars

The activity enables edge-to-edge; `AppTheme` sets status/navigation bar icon appearance from the
resolved dark flag (`WindowCompat.getInsetsController`).

## Token mapping (Figma variables to Compose)

| Figma collection / token | Compose |
|---|---|
| `Color/primary|secondary|tertiary|error/*`, `surface/*`, `outline/*`, `surface/scrim`, `primary/inversePrimary` | `MaterialTheme.colorScheme.*` |
| `surface/inverseSurface`, `onInverseSurface` | `colorScheme.inverseSurface`, `inverseOnSurface` (snackbar: inverseSurface + inversePrimary action) |
| `status/success|warning|info` (+ `Container`, `onContainer`) | `AppTheme.colors.success` ... |
| `favourite` (v0.7.0; not in the Figma export) | `AppTheme.colors.favourite` = `#E8335A` coral red, identical in light and dark, never dynamic. Filled heart of a favourited wallpaper; ≥ 3.39:1 on surface … surfaceContainerHigh in both schemes. Over pictures the heart keeps a white outline, so state is shown by outline vs filled, never by colour alone |
| `image/onImage`, `image/imageScrim` | `AppTheme.colors.onImage`, `imageScrim` |
| `interaction/selected|onSelected|focused|disabled|pressed|scrim|skeleton|shimmer` | `AppTheme.colors.*` |
| `Dimension/space/N` | `Dimens.spaceN` |
| `margin/screen` (16) | `Dimens.screenMargin` |
| `grid/gutter-comfortable|standard|compact` (8/6/4) | `Dimens.gutterComfortable|Standard|Compact` |
| `radius/xs..xxl` (4, 8, 12, 16, 20, 28, 32, 48) | `Radii.*` and `MaterialTheme.shapes.*` |
| `radius/group-outer` 24 / `group-inner` 4 | `GroupPosition.shape` |
| `radius/full` (999) | `FullShape` (`CircleShape`) |
| `size/touch-target` 48, `icon` 24, `icon-small` 20, `list-item` 72, `button` 56, `search-bar` 56 | `Dimens.touchTarget`, `icon`, `iconSmall`, `listItemMinHeight`, `buttonHeight`, `searchBarHeight` |
| `Motion/*` | Motion library `MotionTokens` (`io.github.bruno0416:motion`, not duplicated here) |

`surfaceVariant` and `background` have no Figma variable: they reuse `surfaceContainerHighest` and
`surface`. A unit test (`ThemeTokensTest`) compares every colour and dimension with a copy of the
Figma export in `app/src/test/resources/design/figma-variables.json`; refresh that file when the
Figma variables change.

## Typography

Identical to Prism Mobile: display/headline/title use Google Sans Flex (variable font in
`res/font/google_sans_flex.ttf`, weights 400/500/600 pinned), body/label use the system sans
(Roboto). Licence: SIL OFL 1.1, `android/licenses/GoogleSansFlex-OFL.txt`. The scale
(`AppTypography`) is the Prism scale: displayMedium 45/52, headlineLarge 32/40, headlineMedium
28/36, headlineSmall 24/32, titleLarge 22/28, titleMedium 16/24, titleSmall 14/20, bodyLarge
16/24, bodyMedium 14/20, bodySmall 12/16, labelLarge 14/20, labelMedium 12/16, labelSmall 11/16.
The repo token file still names Plus Jakarta Sans; for Android the Figma/Prism choice wins.

## Shared components (`shared/components`)

| Component | Purpose |
|---|---|
| `WallpaperTile`, `wallpaperTileAspectRatio`, `wallpaperTileDescription`, `FavouriteState` | Grid tile, 16dp corners, image slot, press scale (`pressFeedback` of the motion library, 0.97, none under reduced motion), selection, favourite overlay (`FavouriteToggle`, 40dp circle, 8dp inset), provider badge on frosted glass tinted at `Opacity.BadgeBackdrop` (0.62, 4.5:1 for the label on a white image). Aspect ratio clamped to 0.4..1.8. `wallpaperTileDescription` ("3840 × 2160, General") names the tiles of every grid (Explore, results, library). `FavouriteState.onToggle` returns whether the screen accepted the tap. Explore keeps its own shimmering `ExploreTileSkeleton` |
| `FavouriteToggle`, `FavouriteHeart`, `rememberFavouriteTapFeedback`, `animateFavouriteProgress`, `animateFavouriteColor` | The one favourite heart. `FavouriteToggle` (tiles over pictures): 48dp touch target centred on a 40dp circle in both states; off = frosted dark glass + white outline heart, on = on-image white disc fading over the glass + fixed red (`AppPalette.lightScheme.error`, 6.1:1 on the disc) filled heart; checkbox semantics with one stable name ("Favourite"), TalkBack reads on/off (the Detail toolbar toggle uses the same model). The callback returns whether the screen accepted the tap: only an accepted tap plays the toggle-on/off haptic, and only an accepted tap that turns it on pulses; a value that changes because data loaded never pulses or buzzes. `FavouriteHeart` (also used by the Detail toolbar toggle): outline and filled glyphs stacked at one size and crossfaded (effects spec of `Smooth`: 150ms, 100ms reduced), a pulse to 1.1 (snappy rise, smooth settle, never below 1) on `pulseKey` changes, none under reduced motion. No optical compensation: both Fluent glyphs share one contour and their ink bounds match |
| `ExpressiveListSection`, `GroupedListItem`, `SwitchSpec`, `GroupedListTrailingValue`, `GroupedListTrailingIcon` | Settings-style grouped list: primary title, 24/4dp position shapes, 2dp gap, 72dp min height, tonal icon circle, trailing value / chevron / switch |
| `SheetHeader` | Drag handle + title (+ action) for bottom sheets |
| `SectionHeader` | Heading for non-list content blocks |
| `EmptyState`, `ErrorState`, `ErrorUiKind` | Centered tonal icon, title, body, optional action; error kinds: Offline, RateLimited, AuthRequired, Generic, NotFound with default copy in `strings_common.xml` |
| `AppLoadingIndicator` | Expressive `LoadingIndicator`; `CircularProgressIndicator` when reduced motion is on |
| `CountBadge` | Capped count pill ("99+") |
| `SegmentedPills` | Single-choice pills (tonal; selected = primary with check). One primary indicator slides between pills (`SelectionMotion`), stretching toward the target; labels turn on-primary exactly where it covers them. Value overload (filters, Expressive spring) and position overload (Library tabs, follows a pager); `role` = radio button by default, tab for Library |
| `Modifier.fullWidthButton()` | 56dp full-width primary action on a Material `Button` |

All previews (light and dark) live next to the components. Accessibility: 48dp targets, headings
marked, switch rows are single toggle targets, decorative icons have no description.

## Icons

Fluent System Icons through `AppIcons` (over the [Fluent Icons library](../libraries/fluent-icons.md)). Three cases (v0.4.0,
owner decision "filled-first" for tonal containers):

1. **Leading icons inside a tonal circle** (Settings rows and their sub-screens: Appearance,
   Search, Providers, Downloads, Storage, About, provider settings panels) use the **filled**
   glyph, applied centrally by `ExpressiveListSection` items (`leadingIcon` takes an `IconPair`), so
   the glyph weight matches its container.
   The **navigation drawer** follows the same rule (owner decision, v0.6.0): the Favourites,
   Collections, Downloads, Settings and About rows and the provider settings button use the
   filled glyph, applied by the drawer's shared row (`DrawerRow` takes an `IconPair` and draws
   `.filled`); provider avatars keep their initials.
2. **State toggles and selected destinations** alternate with `AppIcons.X.resolve(selected)`: line
   when off or unselected, filled when on or selected (bottom navigation, the selected drawer
   destination, the favourite heart, selected chips or segments with an icon, toggle buttons).
3. **Actions and navigation** stay line (`regular`): back, overflow, search, download, info,
   add, delete, chevrons, inline text buttons, status cards, the check mark of a selected chip.
4. **Empty and error states** are filled-first (owner decision, v0.7.0): `StateArtwork`
   (`shared/components/StateViews.kt`) draws the `.filled` glyph on a decorative Material 3
   Expressive shape from `MaterialShapes`, rendered as vector geometry in a theme container colour
   with its matching "on" colour. `StateArt` picks the shape and tone per context: Favourites
   `Cookie9Sided` (primary), Collections `Clover4Leaf` (tertiary), Downloads `Cookie7Sided`,
   no results `SoftBurst`, other empties `Cookie6Sided`, errors `Cookie12Sided` (secondary). The
   artwork adds no semantics; the title (a heading), body and action carry the state. Explore and
   search results use it through `ExploreMessage(icon = …)` for the empty result only; their error
   frames keep the approved illustration-free layout.

Never pick `.filled` ad hoc in a screen: case 1 goes through the shared list component.

Folder/collection glyph sizes are tokens: `Dimens.iconFolderRow` (24 dp, list rows and
thumbnails), `Dimens.iconFolderCard` (40 dp, card cover placeholder and "new collection" tile),
`Dimens.stateArt` (112 dp expressive shape) and `Dimens.iconState` (48 dp glyph on it) for
`EmptyState`/`ErrorState`.

Controls that float over images (tile favourite button and provider badge, detail back/overflow)
use `Modifier.frostedGlass(hazeState, shape)` (Haze, `Dimens.overlayBlur` 16 dp, dark tint, white
content) with `Modifier.hazeSource(hazeState)` on the picture; one `HazeState` per tile. API 29-30
fall back to the translucent scrim.

## Strings

`strings_common.xml` (en and es) holds shared actions, generic state copy and content
descriptions. Features own `strings_<feature>.xml` in `values/` and `values-es/`.

## Formatting (`shared/formatting`)

`formatFileSize` (MB/GB one decimal, locale separator), `formatCompactCount` (12.4k, 1.2M, truncated),
`formatResolution` ("3840 × 2160"), `formatDate` ("3 Dec 2026" / "3 dic 2026"). Pure Kotlin, locale
passed in, covered by `FormattersTest` in en and es.
