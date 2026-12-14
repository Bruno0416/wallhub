# WallHub shape kit

The graphic language is **derived from the symbol, never redrawn**. Every shape here is computed from
the path data of `design/brand/logos/symbol.svg` (read-only) by `design/tools/graphics_lib.py`:
the same swatch geometry (end radius 8.74, 2.0 fillets), rotation about the hub (pivot), constant
gaps and the 24 degree step between swatches. Colours are the exact brand colours; tints, shades and
controlled ramps are allowed in promotional graphics (never on the logo itself).

The idea in one sentence: **a swatch is a petal of colour that turns about a single point**. Repeat
it at 24 degree steps and you get the fan; keep the gap constant and the rhythm is recognisable
without the logo.

![overview](shapes-overview.png)

| File | What it is | Use it for |
|---|---|---|
| `swatch.svg` | The tapered swatch (swatches 1-3 of the logo are this one shape rotated). | The unit of every pattern and composition. Rotate in 24 degree steps about the pivot when building fans; free rotation is fine for single accents. |
| `swatch-pair.svg` | Two neighbours 24 degrees apart with the constant gap (about 2.8 units at logo scale). | Small corner accents, bullets, dividers. |
| `swatch-capsule.svg` | The front card (swatch 4): a full capsule, both ends radius 8.74. | The "chosen" accent (lavender). Chips, progress, highlights. |
| `arc-segment.svg` | A curved capsule following the circle through the big-end centres, same cap radius. | Orbits, rings, sweeping bands (AMOLED Orbits and Tide wallpapers). |
| `fan-rays.svg` | Five swatches in one tonal family, 24 degree steps. | Rhythm strips, section headers, a quieter alternative to the full logo. |
| `fan-bloom.svg` | The full rosette: 15 swatches x 24 degrees = 360 degrees, hub dot in spark. | Hero graphics, wallpapers, the cell of the patterns. Ramps loop mint, azure, violet, lavender. |
| `gap-strip.svg` | The negative space between two swatches, as a positive rounded strip of constant width. | Hairline dividers and radial "light rays" between petals. The gap is part of the identity: keep it constant. |
| `hub-dot.svg` | The hub: a circle of radius 4.97 in spark white. | The focal point. One per composition, never decorative confetti. |

## Rules of use

- **Constant gap.** Adjacent swatches scale their gap with them (about 2.8 / 8.74 of the end radius).
  Overlap only to create depth, and then dim the lower layer.
- **One pivot.** Fans and blooms turn about one point; a hub dot sits on the pivot.
- **Colour.** Full-strength brand colours in promotional graphics only; in UI use tonal roles. Ramps
  follow the swatch order mint, azure, violet, lavender; lavender is the accent.
- **No effects on shapes.** No shadows, strokes or outlines. Colour changes between swatches, not
  inside a swatch.
- **Provider neutrality.** The kit never carries provider branding.
- Shapes are on a transparent canvas, except `hub-dot`, `gap-strip` and `fan-bloom`, which ship on
  Night so their white parts are visible.

## Regenerating

`design/tools/graphics_build.py` builds the SVGs and `design/tools/graphics_render.sh` runs it and
rasterises the PNGs. Do not edit the generated SVGs by hand.
