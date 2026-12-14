# Interactions

Gestures, transitions and micro-flows. Motion uses the motion library's spring/token system ([motion](../libraries/motion.md), [design-system](design-system.md));
under reduced motion all transitions resolve to their end state ([accessibility](accessibility.md#reduced-motion)).

## Grid

| Input | Result |
|---|---|
| Tap tile | Open details (container transform from tile) |
| Long press tile | Selection mode with the tile selected (contextual app bar) or a quick-action menu (dropdown menu): favourite, add to folder, download, share link |
| Double tap tile | None (avoids accidental favourites) |
| Tap heart on tile | Toggle favourite in place; haptic tick; animated state change; error rolls back |
| Pull down at top | pull-to-refresh indicator, starts a new generation of the same query |
| Scroll to end region | Next page loads ([visual pagination](../architecture/state-management.md#visual-pagination)) |
| Pinch on grid | Not used. Density is a setting and a quick toggle in the Explore overflow menu |

## Drawer

Menu button or edge swipe opens the modal navigation drawer. Selecting a provider closes it and cross-fades the feed to that
provider's remembered state (no reload). Dragging closed is allowed. Predictive back closes the drawer first.
The trailing settings icon on a provider row (only for providers with settings) opens that provider's settings as a pushed
route without changing the active provider; back returns to the drawer's Explore context.

## Search, chips and filters

- Search bar (search bar) collapses on scroll down and returns on scroll up. Tapping
  opens the search view (search view) with recent queries (local, clearable) and provider-supplied suggestions
  only if the provider declares them. Submit starts a new generation.
- **Chips row** under the bar shows active filters as removable chips (filter chips) and a
  leading "Filters" chip. Tapping a chip with a bounded option set (sort, order, a category, a resolution) **transforms**
  it into a compact menu of options anchored to the chip (dropdown menu); choosing applies instantly
  and the chip shows its new value. Removing a chip (trailing icon) resets that filter only.
- **Filters sheet** (bottom sheet): for many or dependent controls, grouped by capability; "Apply"/"Reset";
  `LocalRefinement` group separated and labelled. Changes made in the sheet are applied on Apply, chip changes immediately.
- Chips and sheet contain only what the provider declares ([dynamic filters](../architecture/state-management.md#dynamic-filters-from-capabilities)).
  A disabled `RequiresAuth` chip is visible, announces why, and opens Settings on tap.
- Dependent control example: a top-range chip appears only while sort = toplist.

## Colour picker

Native app: a colour wheel sheet (hue ring, saturation/value square, brightness slider, HEX as an advanced row; `features/colors`) plus a swatch row. A swatch grid (`Wrap` of circular swatches with check mark for selected, 48 dp
touch targets) fed from the provider's allowed palette (Wallhaven: 29 fixed values) or, for library/local use, a free
colour with hue ring and a tolerance slider (slider). Selected colour appears as a chip in the chips row. Swatches
carry semantic names ("Red", "Dark blue") derived from a localized colour-name table, never hex alone. Single selection
if the provider supports one colour; the UI never allows more than the capability states.

## Favourite

Heart toggle on tile and detail. Optimistic; adding shows a snackbar only in selection mode; removing from the library view
shows "Removed · Undo" for 5 s. Favourites are local (no account).

## Folder creation and organisation

"Add to folder" opens a bottom sheet: folder list with checkboxes (an item can be in several), "New folder" row at top
opens a small dialog with a text field (name, required, unique). Creating from the sheet adds the item to
the new folder directly. Rename and delete in the folder screen overflow; delete asks confirmation and offers no undo
because only the folder (not the files) is removed; the dialog says so. Reorder is out of v0.1.0 unless required.

## Download

Download button on detail and menus. Flow: tap, snackbar "Downloading" with progress in Library > Downloads;
detail button becomes a progress ring (circular progress indicator, determinate when size is known) with cancel on
tap. Completion: snackbar "Saved to Pictures/WallHub" with Open action; button becomes "Downloaded" (tap to open).
Failures: retry affordance; 429 shows countdown. Downloads are always user-initiated, one wallpaper per tap (FR-DOWNLOAD-013); no bulk download action exists (provider policy). No automatic wallpaper setting; "Open with" hands the
file to the system.

## Fullscreen viewer

- Tap toggles chrome (back, favourite, download, info) with fade; chrome auto-hides after 3 s.
- Pinch to zoom up to 5x, double tap toggles between fit and 2.5x centred on the tap, pan with inertia
  (`InteractiveViewer`).
- Opens on the preview file, crossfades to full resolution when ready.
- System bars hidden with edge-to-edge immersive mode; restored on exit. Scrim behind chrome icons for contrast.
- Device fit (FR-DEVICE-004, FR-DEVICE-005): an overlay toggle shows how the wallpaper crops on this device's screen aspect ratio.
- Swipe up on the image (fitted, not zoomed) opens the information panel partially expanded:
  72 dp of upward travel or an upward fling of 1000 dp/s, with the image following the finger at
  a quarter of the drag (48 dp at most). While zoomed the drag pans the image and never opens
  the panel. The Info button and a "Show details" accessibility action open the same panel;
  swipe down, Back or a tap outside closes it, and the viewer keeps its image and zoom.
- Horizontal swipe (fitted) pages through the wallpapers of the session that opened the viewer
  (Explore feed, results, favourites, a collection or downloads), same provider and query, no
  wrap-around. Neighbours show their preview; the original loads for the settled page only. Near
  the end the next page is requested; a failure shows a retry chip at the last page. Accessibility
  actions "previous" and "next" page without gestures.
- Gesture priority: info sheet > zoomed (pan and pinch only; no paging, no swipe up) > fitted
  (horizontal = pager, swipe up = details, double tap = zoom). Screen edges are the system
  predictive back; in immersive mode an edge swipe never pages.
- Back order in the viewer: an open panel closes first, then a zoom resets, then the screen
  leaves. Predictive back is proportional to the finger: the viewer shrinks toward the grid tile
  of the current wallpaper (backdrop fades with `1 - progress`, chrome fades in the first 40 %),
  and cancelling springs the viewer back from wherever the finger left it (no snap, zoom and page
  kept). When the system reports no gesture progress (for example ColorOS on a OnePlus 15, which
  keeps edge touches in its own gesture window), the viewer instead peeks a third of the way
  toward the tile within 140 ms of the gesture starting, springs back on cancel and continues from
  there on commit; it does not follow the finger on those devices. Releasing past the threshold continues from the current position into the tile in the
  rest of a 300 ms flight, without replaying the animation. If that tile is not on screen, the
  viewer scales to 0.85 and fades. Contract: [SharedImageFlight](../libraries/motion.md#sharedimageflight-tile-to-viewer).

## Motion

Shared-element transition for tile to detail, spring-based chip and drawer motion from the motion tokens, no decorative loops.
Skeleton shimmer only for first load. All durations/curves come from the motion library, none hard-coded.
Each animation is chosen by its semantic role (Press, Selection, Enter, Exit, Spatial, Emphasized,
Playful, Gesture): press feedback on cards, tiles, pills and swatches; list and grid items fade in
and out and reflow; notices and the bottom bar enter and exit with emphasized curves; only spatial
values overshoot, never alpha or colour. Roles table: [motion](../libraries/motion.md#semantic-motion-roles-how-the-app-picks-motion).

## Related

[screen-inventory.md](screen-inventory.md) · [accessibility.md](accessibility.md)
