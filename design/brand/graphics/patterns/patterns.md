# WallHub patterns

Four tileable patterns built from the `fan-bloom` cell (15 swatches x 24 degrees) in a half-drop
layout. Each SVG is one tile; every element lies fully inside the tile, so there are no seams
(verified by tiling 3 x 3 and inspecting the result). PNG tiles are rendered at 4x.

| File | Tile | Use |
|---|---|---|
| `subtle-light.svg` | 144 | Backgrounds behind content: tonal lavender on `#F4F1FF`. Never reduce text contrast below WCAG AA. |
| `subtle-dark.svg` | 144 | Same on Night `#0E1A2B`, tones `#142439` / `#1B2F4A`. |
| `expressive-light.svg` | 192 | Promotional only: full brand colour ramps on `#F4F1FF`. |
| `expressive-dark.svg` | 192 | Promotional only: full brand colour ramps on Night, spark hubs. |

Expressive patterns are for marketing, empty states and print, not scrolling UI (wallpapers stay the
protagonists of the app). Pattern files are not bundled in the APK.
