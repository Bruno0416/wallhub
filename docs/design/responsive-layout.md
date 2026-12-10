# Responsive layout

How WallHub adapts to phones, foldables, tablets and landscape. Android only; breakpoints follow Material 3 window size
classes (width in dp, not device type).

## Window size classes

| Class | Width | Navigation | Explore grid | Detail |
|---|---|---|---|---|
| Compact | < 600 | Bottom `MorphNavigationBar`; modal drawer | 2 columns (default), 1-3 selectable | Full screen |
| Medium | 600-839 | `MorphNavigationRail`; modal drawer | 3 columns | Full screen; actions in a side column in landscape |
| Expanded | >= 840 | Rail + permanent provider drawer (`MorphNavigationDrawerType`) | 4-5 columns | Optional list-detail: grid left, detail pane right (v0.1.0 may ship full-screen only) |

Layout is chosen from `MediaQuery`/`LayoutBuilder` width of the app window, so split-screen and foldable unfolded
states switch classes live without losing state (state is per provider, not per layout:
[state-management](../architecture/state-management.md)).

## Grid density options

Setting "Grid density" (also in the Explore overflow menu), persisted:

| Option | Compact columns | Tile |
|---|---|---|
| Comfortable | 2 | Rounded tiles with gaps from a spacing token |
| Compact | 3 | Smaller gaps, no per-tile text |
| Dense | 4 | Image only; badges collapse to a dot |

Columns scale up by size class (add one per class step). Tile aspect: uses the wallpaper's own aspect ratio when the DTO
carries it (staggered columns) or a fixed 9:16 portrait tile crop otherwise; the setting "Tile shape" (original ratio /
uniform) is a candidate and not committed. Decision on staggered vs uniform is validated in v0.1.0 against 120 Hz
profiling ([flutter-application](../architecture/flutter-application.md#performance-rules-target-6090120-hz)).

## Orientation

- Landscape phones (compact height < 480): navigation bar becomes a rail; search bar stays but chips row scrolls
  horizontally; detail uses two columns (image left, metadata right); viewer is the natural landscape case.
- Portrait is the design baseline; the app does not lock orientation.
- Grid column count is derived from available width and min tile width (about 150 dp for Comfortable) to avoid
  stretched tiles, then clamped to the options above.

## Foldables and tablets (basic)

Fold posture is not a feature in v0.1.0. The app must not break across fold/unfold (no state reset, no overflow) and uses
window-size classes. Hinge-aware layouts are out of scope.

## Insets and system UI

Edge-to-edge with system bars transparent; content padded by `MediaQuery.padding`/safe-area tokens; navigation
bar and FAB-like actions respect gesture-navigation insets; viewer uses immersive mode.

## Text scale and density

Layouts must hold at 200% text scale ([accessibility](accessibility.md)); chips wrap to a second row (chips row switches
from scroll to `Wrap` above 150% scale). Morph's density (`compact|standard|comfortable`) is fixed to `standard` for
touch and follows the 48 dp target rule; not exposed as a user setting in v0.1.0.

## Related

[information-architecture.md](information-architecture.md) · [design-system.md](design-system.md)
