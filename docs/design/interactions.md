# Interactions

Gestures, transitions and micro-flows. Motion uses Morph's spring/token system ([design-system](design-system.md));
under reduced motion all transitions resolve to their end state ([accessibility](accessibility.md#reduced-motion)).

## Grid

| Input | Result |
|---|---|
| Tap tile | Open details (container transform from tile) |
| Long press tile | Selection mode with the tile selected (`MorphSelectionAppBar` exists in Morph for contextual actions) or a quick-action menu (`MorphMenu`): favourite, add to folder, download, share link |
| Double tap tile | None (avoids accidental favourites) |
| Tap heart on tile | Toggle favourite in place; haptic tick; animated state change; error rolls back |
| Pull down at top | `MorphRefreshIndicator`, starts a new generation of the same query |
| Scroll to end region | Next page loads ([visual pagination](../architecture/state-management.md#visual-pagination)) |
| Pinch on grid | Not used. Density is a setting and a quick toggle in the Explore overflow menu |

## Drawer

Menu button or edge swipe opens `MorphNavigationDrawer`. Selecting a provider closes it and cross-fades the feed to that
provider's remembered state (no reload). Dragging closed is allowed. Predictive back closes the drawer first.
The trailing settings icon on a provider row (only for providers with settings) opens that provider's settings as a pushed
route without changing the active provider; back returns to the drawer's Explore context.

## Search, chips and filters

- Search bar (`MorphSearchBar` / `MorphSliverSearchBar`) collapses on scroll down and returns on scroll up. Tapping
  opens the search view (`MorphSearchAnchor`) with recent queries (local, clearable) and provider-supplied suggestions
  only if the provider declares them. Submit starts a new generation.
- **Chips row** under the bar shows active filters as removable chips (`MorphChip.filter`, `MorphChipGroup`) and a
  leading "Filters" chip. Tapping a chip with a bounded option set (sort, order, a category, a resolution) **transforms**
  it into a compact menu of options anchored to the chip (`MorphDropdownMenu` / `MorphMenu`); choosing applies instantly
  and the chip shows its new value. Removing a chip (trailing icon) resets that filter only.
- **Filters sheet** (`MorphBottomSheet`): for many or dependent controls, grouped by capability; "Apply"/"Reset";
  `LocalRefinement` group separated and labelled. Changes made in the sheet are applied on Apply, chip changes immediately.
- Chips and sheet contain only what the provider declares ([dynamic filters](../architecture/state-management.md#dynamic-filters-from-capabilities)).
  A disabled `RequiresAuth` chip is visible, announces why, and opens Settings on tap.
- Dependent control example: a top-range chip appears only while sort = toplist.

## Colour picker

Built in `shared/ui` (Morph has none). A swatch grid (`Wrap` of circular swatches with check mark for selected, 48 dp
touch targets) fed from the provider's allowed palette (Wallhaven: 29 fixed values) or, for library/local use, a free
colour with hue ring and a tolerance slider (`MorphSlider`). Selected colour appears as a chip in the chips row. Swatches
carry semantic names ("Red", "Dark blue") derived from a localized colour-name table, never hex alone. Single selection
if the provider supports one colour; the UI never allows more than the capability states.

## Favourite

Heart toggle on tile and detail. Optimistic; adding shows a snackbar only in selection mode; removing from the library view
shows "Removed · Undo" for 5 s. Favourites are local (no account).

## Folder creation and organisation

"Add to folder" opens a bottom sheet: folder list with checkboxes (an item can be in several), "New folder" row at top
opens a small `MorphDialog` with `MorphTextField` (name, required, unique). Creating from the sheet adds the item to
the new folder directly. Rename and delete in the folder screen overflow; delete asks confirmation and offers no undo
because only the folder (not the files) is removed; the dialog says so. Reorder is out of v0.1.0 unless required.

## Download

Download button on detail and menus. Flow: tap, `MorphSnackbar` "Downloading" with progress in Library > Downloads;
detail button becomes a progress ring (`MorphProgressIndicator` circular, determinate when size is known) with cancel on
tap. Completion: snackbar "Saved to Pictures/WallHub" with Open action; button becomes "Downloaded" (tap to open).
Failures: retry affordance; 429 shows countdown. Downloads are always user-initiated, one wallpaper per tap (FR-DOWNLOAD-013); no bulk download action exists (provider policy). No automatic wallpaper setting; "Open with" hands the
file to the system.

## Fullscreen viewer

- Tap toggles chrome (back, favourite, download, info) with fade; chrome auto-hides after 3 s.
- Pinch to zoom up to 5x, double tap toggles between fit and 2.5x centred on the tap, pan with inertia
  (`InteractiveViewer`); at 1x a vertical swipe down dismisses back to details.
- Opens on the preview file, crossfades to full resolution when ready.
- System bars hidden with edge-to-edge immersive mode; restored on exit. Scrim behind chrome icons for contrast.
- Device fit (FR-DEVICE-004, FR-DEVICE-005): an overlay toggle shows how the wallpaper crops on this device's screen aspect ratio.

## Motion

Container transform for tile to detail, spring-based chip and drawer motion from Morph tokens, no decorative loops.
Skeleton shimmer only for first load. All durations/curves come from Morph (`MorphMotion`), none hard-coded.

## Related

[screen-inventory.md](screen-inventory.md) · [accessibility.md](accessibility.md)
