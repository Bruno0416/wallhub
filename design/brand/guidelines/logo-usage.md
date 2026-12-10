# WallHub logo usage

Binding source: [`design/README.md`](../../README.md). The master is `design/brand/logos/symbol.svg`; it is never
edited, and every file below is generated from it by `design/tools/brand_export.sh`.

## Concept

Four wallpaper swatches fan out from one pivot, and the hub dot is the point where your own collection starts:
WallHub is a fan of choices with you at the centre, the lavender "chosen" card in front.

## Construction and proportions

- Master canvas 108 x 108 (Android adaptive icon); the mark (foreground) occupies ink box 55.5 x 50.8 inside it.
- Swatches are rounded capsules (end radius 8.74, so swatch width = 17.48) rotated about a common pivot with
  constant gaps; every corner carries a 2.0 fillet. Hub dot radius 4.97 (diameter 9.94).
- Order, back to front: mint `#3DDBB5`, azure `#4F8BF0`, violet `#6F4DD1`, lavender `#B8A1FF` (front). Hub: white
  `#FFFFFF` on dark, Night `#0E1A2B` on light. Tile: Night `#0E1A2B`.
- Transparent symbols are cropped to a square viewBox `25.95 24.95 60 60` (ink centred; padding 2.25 left/right,
  4.6 top/bottom because the mark is wider than tall). This is a canvas, not clear space.
- Wordmark: Plus Jakarta Sans Bold outlines with capsule "l" (see `brand/logos/wordmark-construction.md`).

## Clear space

Unit **X = one swatch width of the symbol as drawn in that artwork** (about 0.31 x symbol ink width; in the
horizontal lockup about 0.58 x cap height). Keep X free of text, edges and other graphics on all four sides, for
every file. For the symbol alone X = 17.48/55.5 of its width. Exception: app-icon tiles and avatars follow the
platform mask, not X.

## Lockup proportions (fixed; use the files, do not rebuild)

| Lockup | Rule |
|---|---|
| horizontal | symbol ink height = 1.7 x wordmark cap height; symbol vertically centred on the cap height; gap = 1.5 x hub diameter |
| vertical | symbol ink width = 62 % of wordmark width, centred above; gap = 1 swatch width |
| compact | rounded Night tile (height 1.7 x cap height, corner radius 22 %) with the mark at 1.25 x; gap to wordmark = 0.5 x cap height |

## Minimum sizes

| Asset | Screen | Print |
|---|---|---|
| Symbol (transparent / light) | 24 px wide (see small-size note) | 6 mm |
| Symbol on a tile (favicon, avatar) | 16 px | 4 mm |
| Wordmark | 64 px wide | 16 mm |
| Horizontal lockup | 120 px wide | 28 mm |
| Vertical lockup | 96 px wide | 24 mm |
| Compact lockup | 96 px wide | 24 mm |

Small-size note: at 16 px the gaps between swatches (about 0.4 px) close and the fan reads as a colour block with a
dot. At 24 px and above the four swatches separate. A dedicated small cut was evaluated (extra rotation, bigger hub):
the gain at 16 px was marginal and it would change the approved geometry, so it was **not** made. Below 24 px use
the symbol on its Night tile (`exports/web/favicon-*.png`), where the colour contrast carries the shape.

## Variants and when to use them (`design/brand/logos/`)

| File | Use |
|---|---|
| `symbol.svg` | Master with the Night tile (adaptive icon source). Read-only |
| `symbol-transparent.svg` | Foreground only, white hub: dark and mid-dark surfaces (this is the "dark" symbol) |
| `symbol-light.svg` | Light surfaces: same swatches, hub Night |
| `symbol-grayscale.svg` | Greyscale print/docs on light paper (luma of each swatch, hub Night) |
| `symbol-mono-black.svg`, `symbol-mono-white.svg` | One colour: stamps, fax, embroidery, single-ink; hub is a same-colour dot, the gaps keep the swatches apart |
| `wordmark.svg`, `wordmark-white.svg` | Wordmark only, for light / dark surfaces |
| `lockup-horizontal-light/-dark.svg` | Default signature: headers, README, store listing, splash text |
| `lockup-vertical-light/-dark.svg` | Square or portrait spaces, posters, onboarding |
| `lockup-compact.svg` | Tile + wordmark for docs headers and light surfaces (Night tile, Night wordmark) |
| `lockup-mono-black.svg`, `lockup-mono-white.svg` | One-colour signature |

Surface rules: dark surfaces (Night or darker) use the `-dark` / `symbol-transparent` / white versions; light
surfaces use `-light` / `symbol-light`. Photographs and wallpapers: use the compact lockup or the symbol on its Night
tile; never place the loose swatches on a busy image.

## Contrast (honest numbers)

| Swatch | on white | on Night |
|---|---|---|
| mint `#3DDBB5` | 1.75 : 1 | 9.99 : 1 |
| azure `#4F8BF0` | 3.34 : 1 | 5.23 : 1 |
| violet `#6F4DD1` | 5.74 : 1 | 3.05 : 1 |
| lavender `#B8A1FF` | 2.19 : 1 | 7.97 : 1 |

The mark is designed for Night: on white, mint (1.75) and lavender (2.19) are below the 3:1 graphical-object
guideline. They stay readable because they are large filled shapes separated by white gaps and the Night hub
anchors the mark, but on white the logo is weaker than on Night. Prefer the compact lockup (Night tile) on white
when brand presence matters, and the mono versions where legibility is critical. The mark is a logo, so it is exempt
from WCAG 1.4.11, but the UI never relies on its colours alone to convey information.

## Correct and incorrect uses

See `design/brand/exports/wallhub-logo-misuse-sheet.png` (rendered by `design/tools/brand_misuse.py`). Rules:

- Do not stretch, squash, rotate, skew or mirror.
- Do not reorder or recolour swatches, or recolour the hub (only white or Night as listed).
- Do not add shadows, glows, outlines, gradients, strokes or effects.
- Do not use `symbol-transparent` on light surfaces (the hub vanishes) or the coloured mark on lavender/mint/violet
  fields of similar value; use mono-white on violet.
- Do not retype the wordmark, change its font, weight or spacing; use the outlined files.
- Do not break the clear space or put the symbol on busy imagery.
- Do not recreate the lockups by hand: the ratios above are baked into the files.

## Exports

`design/brand/exports/` (all transparent except web icon tiles): `wallhub-<asset>-<px>.png`, `web/` favicon set
(favicon.ico, favicon-16/32/48.png, favicon.svg, apple-touch-icon, icon-192/512, maskable-512, webmanifest, head
snippet). Regenerate everything with `design/tools/brand_export.sh`. Checks: `svg_audit.py` of the logo-design skill on
every SVG (no errors; warnings are the approved palette/angles) and `exports/wallhub-logo-test-sheet.png`.
