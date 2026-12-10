# WallHub wallpapers

Five original wallpapers made only from the WallHub swatch kit. Masters are SVG at 9:20 portrait
(`viewBox 0 0 900 2000`). Only the SVGs and `wallpapers-overview.png` are tracked; the 1440 x 3200 (QHD+) PNGs are
generated on demand. Intended use: demos, documentation,
screenshots and future publications. **Not bundled in the APK.** They are not ads: no wordmark.

`feTurbulence` grain is used in these wallpaper masters only (never in logos) to prevent banding
in soft gradients; it is generated in-SVG, no rasters. `amoled-orbits` is flat colour on true black
with no grain. The upper third of each wallpaper is kept calm for the clock.

| File | Title | Idea | Palette |
|---|---|---|---|
| `fan-bloom` | Fan Bloom | The full 360 degree rosette in the lower middle, a soft Night glow. Expressive, calm top. | Mint, azure, violet, lavender ramp; spark hub; Night to `#1C2F55` glow |
| `quiet-fan` | Quiet Fan | Tonal fan of Night-blue swatches rising off-screen; only the front swatch is lavender. Dark minimal. | Night tones `#152840` to `#35599A`, lavender, spark |
| `chromatic-burst` | Chromatic Burst | A giant bloom cropped by the frame with a small counter-rotating bloom in its eye. Vibrant. | Full ramp with `#F2EEFF` tint on deep violet-night `#241552` |
| `amoled-orbits` | AMOLED Orbits | Arc capsules orbiting the hub dot; colours dimmed so few pixels are lit. | True black `#000000`, dimmed brand colours, spark |
| `tide` | Tide | Stacked arc capsules with staggered ends, like layers of water. Organic geometry. | Mint to lavender ramp on `#101F36` |

Regenerate with `sh design/tools/graphics_render.sh`; the full-resolution PNGs are written to
`build/design/wallpapers/` (gitignored), the overview to this folder. Colours are exact brand values or tints/shades
of them. Reviewed at full size and as 360 x 800 thumbnails; a 4x levels stretch of the gradient
areas shows grain and no banding.
