# WallHub shapes

Values come from `shape.*` in [`design/system/tokens/wallhub.tokens.json`](../tokens/wallhub.tokens.json), which equals `MorphShapes`
(`morph_shapes.dart:13-42`, `~/.pub-cache/hosted/pub.dev/morph_expressive-1.0.0/lib/foundations/shape/`). Morph already applies the right
shape per component; WallHub overrides almost nothing. Feature code never writes a radius: it uses the component default or a token.

## Scale

| Token | dp | Morph name | Notes |
|---|---|---|---|
| none | 0 | `MorphShapes.none` | Full-bleed images, viewer, bottom sheet bottom edge |
| extraSmall | 4 | `extraSmall` | Dense grid tiles, tiny badges |
| small | 8 | `small` | Compact grid tiles, thumbnails in lists |
| medium | 12 | `medium` | Comfortable grid tiles, cards, menu items |
| large | 16 | `large` | Chips, menus, medium buttons |
| largeIncreased | 20 | `largeIncreased` (expressive) | Medium FAB |
| extraLarge | 28 | `extraLarge` | Dialogs, bottom sheets (top), large FAB, drawer indicator |
| extraLargeIncreased | 32 | `extraLargeIncreased` (expressive) | Reserved for illustrations and empty states |
| extraExtraLarge | 48 | `extraExtraLarge` (expressive) | Reserved; not used on content |
| full | 9999 | `full` / `MorphShapes.stadium` | Round buttons, search bar, switches, badges, pills |

`MorphShapes.roundSet` (xs 999, sm 20, md 28, lg 44, xl 64) and `squareSet` (xs 6, sm 8, md 12, lg 16, xl 20) are the expressive shape
families Morph buttons use for the round and square variants (`morph_shapes.dart:88-103`).

## Usage per component

| Component | Shape | Source |
|---|---|---|
| Buttons (`MorphButton`) | Square family 12 / 12 / 16 / 28 / 28 for xs-xl (pressed 10/10/15/20/20 via morph spring) or round (stadium). WallHub default: **round** for the single primary action, **square** for secondary actions in dense rows | `morph_button_theme.dart:60-80` |
| Icon buttons, FAB | FAB small 16 / regular 16 / medium 20 / large 28 | `morph_fab_theme.dart:100-114,341-350` |
| Chips | 16, label-height 32, 48 hit area | `morph_chip_theme.dart:11-13` |
| Surfaces and cards (`MorphCard`) | 12. Tonal containers, no heavy borders, no card around every item | `morph_card_theme.dart:17` |
| Search bar | full (stadium) | Morph default |
| Navigation drawer | end corners 16, selected indicator 28 | `morph_navigation_drawer_theme.dart:27-28` |
| Bottom sheets | top 28, bottom 0, handle radius 2 | `morph_bottom_sheet_theme.dart:20,32,23` |
| Dialogs | 28 | `morph_dialog_theme.dart:34` |
| Menus | container 16, items 12 | `morph_menu_theme.dart:111-113` |
| Selectable controls (checkbox, radio, switch) | Morph defaults; the state shown by shape plus a check or filled icon, never colour alone | `morph_checkbox_theme.dart` |
| Snackbars, tooltips | Morph defaults | |
| **Wallpaper thumbnails** | `shape.thumbnail`: 12 (Comfortable), 8 (Compact), 4 (Dense) | tokens |
| Wallpaper viewer | 0, edge to edge | |
| Skeleton placeholders | Same radius as the tile they replace (no layout or radius jump) | |

## Rules for wallpapers

- **Modest radius, never expressive cut-outs.** Thumbnails use `shape.thumbnail` (4-12 dp). Do not clip wallpapers into Morph's
  expressive polygon/organic shapes (`morph_shape_view`, `morph_shape_container`), squircles with per-tile corner variation, blobs, or any
  shape that crops content or hides the image edge. The image is the product; the frame should be quiet.
- Tiles share one radius per grid density; only the *press* feedback may change it, using Morph's pressed-radius spring, not a custom one.
- Indicators on tiles (favourite heart, provider badge, selection check) sit inside a **full**-radius circle or pill at least 24 dp,
  inset 8 dp from the tile edge, over `opacity.badgeBackdrop` of the scrim colour so they are legible on any image; their touch area
  is padded to 48 dp.
- Selection mode: a 2 dp primary outline inside the tile edge and a check badge (not colour alone); the radius does not change.
- A scrim gradient over a tile follows the tile's own radius (clip, then paint the gradient).
- No elevation shadow on tiles ([tokens](../tokens/README.md): `elevation.usage.tile = level0`).

## Rules for chrome

- Keep one shape language per surface level: small controls on a surface share the same family (round or square) inside one component group.
- Do not nest large radii inside small ones (an inner radius is never larger than its container's radius minus the padding).
- Expressive steps above 28 dp are for large, sparse surfaces (empty-state illustration frames); not for dense lists or the grid.
