# Brand

**Status: FINAL.** The WallHub identity was approved by the owner in session 01. It covers the
logo, palette, typography, iconography, Android icon and splash, graphic language and marketing
assets. How it was chosen: [brand-decision-record.md](brand-decision-record.md).

The binding contract (what may and may not change) is [`design/README.md`](../../design/README.md).
This page is the entry point; the detailed guidelines live next to the assets in `design/`.

## The identity in one paragraph

"Swatch Fan": four tapered colour swatches, mint → azure → violet → a lavender front card, fan out
from a white hub dot on a deep night-blue tile. It reads as *choice and variety, gathered in one
place*, without drawing a frame, a mountain or a letter. The wordmark "WallHub" is set in Plus
Jakarta Sans Bold, outlined and kerned by hand. Wallpapers remain the protagonists: brand colour at
full strength appears in the symbol and in promotional graphics, while the app UI uses calm tonal
roles derived from it.

## Where things are

| Topic | Guideline | Assets |
|---|---|---|
| Logo: master, variants, clear space, minimum sizes, misuse | [`logo-usage.md`](../../design/brand/guidelines/logo-usage.md) | `design/brand/logos/`, `design/brand/exports/` |
| Colour: brand palette, tonal ramps, light/dark/AMOLED roles | [`brand-colors.md`](../../design/brand/guidelines/brand-colors.md) | `design/system/tokens/` |
| Typography | [`typography.md`](../../design/brand/guidelines/typography.md) | `design/system/typography/` |
| Voice and tone | [`brand-voice.md`](../../design/brand/guidelines/brand-voice.md) | |
| Graphic language: shapes, patterns, wallpapers | [`shapes.md`](../../design/brand/graphics/shapes/shapes.md), [`patterns.md`](../../design/brand/graphics/patterns/patterns.md), [`wallpapers.md`](../../design/brand/graphics/wallpapers/wallpapers.md) | `design/brand/graphics/` |
| Android: adaptive icon, Play icon, splash | [`design/android/README.md`](../../design/android/README.md) | `design/android/` |
| Iconography | [`iconography/README.md`](../../design/system/iconography/README.md) | Fluent System Icons via `fluent_icons_kit` |
| Motion and logo animation | [`motion/README.md`](../../design/system/motion/README.md), [`logo-animation.md`](../../design/system/motion/logo-animation.md) | `design/system/motion/` |
| GitHub, releases, web | [`marketing/web/README.md`](../../design/marketing/web/README.md) | `design/marketing/` |
| Tokens (canonical) | [`tokens/README.md`](../../design/system/tokens/README.md) | `design/system/tokens/wallhub.tokens.json` |
| Contrast and accessibility | [`accessibility/README.md`](../../design/system/accessibility/README.md) | `design/system/accessibility/contrast-report.md` |
| Asset inventory | | `design/asset-manifest.json` |

## Palette (exact, from the master)

| Token | HEX | Role |
|---|---|---|
| `brand.night` | `#0E1A2B` | Icon tile, neutral hue source |
| `brand.mint` | `#3DDBB5` | Tertiary family |
| `brand.azure` | `#4F8BF0` | Secondary family |
| `brand.violet` | `#6F4DD1` | Primary family (light) |
| `brand.lavender` | `#B8A1FF` | Primary family (dark), front card |
| `brand.spark` | `#FFFFFF` | Hub dot |

The UI never uses these HEX values directly; it uses the tonal roles in the tokens file.
Brand colours, UI roles, user-chosen colours, wallpaper-extracted colours and provider colour-search
palettes are separate systems ([brand-colors.md](../../design/brand/guidelines/brand-colors.md)).

## Rules

- Never change the master `design/brand/logos/symbol.svg` (geometry, HEX, background); never add
  gradients or shadows to the symbol; never propose a new logo.
- On light backgrounds use `symbol-light.svg` (hub in Night) or the Night tile.
- Material You dynamic colour does not override the brand palette in v0.1.0 (owner may revisit).
- Assets used by the app are copied from `design/` with their manifest path recorded.

## Related

[design-system.md](design-system.md) · [principles.md](principles.md) ·
[accessibility.md](accessibility.md) · [`.agents/workflows/visual-design.md`](../../.agents/workflows/visual-design.md)
