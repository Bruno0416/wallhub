# WallHub colour

Values are quoted from [`design/system/tokens/wallhub.tokens.json`](../../system/tokens/wallhub.tokens.json), the only source. Overview sheet:
[`colors-overview.png`](../../system/tokens/colors-overview.png). Contrast evidence:
[`contrast-report.md`](../../system/accessibility/contrast-report.md). Mapping to Morph:
[`tokens/README.md`](../../system/tokens/README.md).

![Colour overview](../../system/tokens/colors-overview.png)

## Principle

Wallpapers are the protagonists. The interface is a quiet, night-tinted neutral stage; expressive colour (violet/lavender, azure, mint) is
reserved for actions and selection. Brand colour is a different thing from colours extracted from wallpapers, and neither restyles the other.

## The five colour layers

Layers are decoupled: each has its own data, owner and storage, and none writes into another.

| # | Layer | What it is | Lives in | May change at runtime | Constraint |
|---|---|---|---|---|---|
| 1 | **Brand colours** | The six fills of the symbol | `brand.*` tokens, `symbol.svg` | Never | Immutable. Full strength only in the mark and promotional graphics |
| 2 | **Default UI theme** | Tonal roles derived from the brand (`palette.*` → `color.light` / `color.dark` → `MorphColorScheme`) | `wallhub.tokens.json` | Light / dark / system | Passes the contrast tool; no raw brand colour as text |
| 3 | **User custom palettes** (future, not MVP) | A user-chosen seed or palette that replaces layer 2 for the UI | Local settings (Rust/SQLite), never in the repo | Yes, by the user | Generated through the same HCT method and **validated by the same contrast rules** before applying; falls back to layer 2 if any required pair fails |
| 4 | **Colours extracted from wallpapers** | Dominant colours, accent, dark/light tag of an image already fetched legitimately | Rust colour engine ([color-engine](../../../docs/architecture/color-engine.md)); stored in SQLite | Per image | Informational (tags, filters, swatches on the detail screen). Never restyles the app, never brand |
| 5 | **Colours used for colour search** | The provider's own palette (e.g. Wallhaven's 29 colours) and the free colour picker with tolerance | Provider capability descriptor, Rust | Per provider/query | Rendered as swatches, not as UI roles. A swatch always shows its name or hex and a check mark when selected; never reused as a theme colour |

### Seeding a MorphColorScheme later (layers 3 and 4) without touching the brand

The brand layer is read-only and no later layer can write to it. If WallHub offers personalisation, the flow is:

1. Input: a seed colour chosen by the user (layer 3), or a colour proposed from a wallpaper by the Huegen-derived Rust engine (layer 4: the
   engine's accent pick from clustering and scoring, see [color-engine](../../../docs/architecture/color-engine.md) §2). The engine
   supplies only a seed hex; UI scheme generation stays out of the vendored subset.
2. Rust (or a generated Dart helper using the same HCT constants) expands the seed into ramps with the same method as `tokens_hct.py`
   (primary from the seed hue; secondary and tertiary rotated or taken from the brand ramps; neutrals tinted from Night so surfaces stay
   consistent), then maps tones to roles with the same role ladder as `color.light` / `color.dark`.
3. The result is a `MorphColorScheme` built with the const constructor (not `fromSeed`: see the tokens README) and used by a *second*
   `MorphThemeData` in `MorphThemeController`; `colorScheme.seedColor` records the seed (`morph_color_scheme.dart:314-326`).
4. A contrast gate (the same pair list as `tokens_build.py`) must pass; otherwise the default theme stays. The app icon, wordmark,
   splash and promotional graphics never change.

`MorphColorScheme.harmonized()` (`morph_color_scheme.dart:161-170`) can pull `success` and `warning` toward the seed's primary, which is
acceptable for layers 3-4 only; the default theme uses the fixed ramps.

## Layer 1: brand colours (immutable)

| Token | HEX | HCT (H / C / T) | Role |
|---|---|---|---|
| `brand.night` | `#0E1A2B` | 260 / 17.5 / 9 | Icon tile; tint of every neutral |
| `brand.mint` | `#3DDBB5` | 175 / 53.8 / 79 | Tertiary family seed |
| `brand.azure` | `#4F8BF0` | 265 / 58.3 / 58 | Secondary family seed |
| `brand.violet` | `#6F4DD1` | 297 / 65.2 / 43 | Primary family seed (light) |
| `brand.lavender` | `#B8A1FF` | 298 / 49.1 / 71.5 | Primary family seed (dark), the "chosen" swatch |
| `brand.spark` | `#FFFFFF` | none | Hub dot |

## Layer 2: default UI theme

Hierarchy: **primary** from violet/lavender, **secondary** from azure, **tertiary** from mint, **neutrals** from Night.

| Family | Hue / chroma | Light key tones | Dark key tones |
|---|---|---|---|
| Primary | 297.4 / 60 | 40 `#6649BD` (≈ violet), container 90 `#E8DDFF` | 80 `#CDBDFF` (≈ lavender), container 30 `#4E2EA4` |
| Secondary | 265.2 / 28 | 40 `#4C5E83`, container 90 `#D7E2FF` | 80 `#B4C7F1`, container 30 `#34476A` |
| Tertiary | 175.1 / 40 | 40 `#006B56`, container 90 `#98F4D7` | 80 `#7CD7BB`, container 30 `#005140` |
| Neutral | 259.8 / 8 | surface 98 `#F9F9FF`, onSurface 10 `#181C22` | surface 6 `#10131A`, onSurface 90 `#E0E2EC` (not white) |
| Neutral variant | 259.8 / 13 | outline 50 `#707786`, onSurfaceVariant 30 | outline 60, onSurfaceVariant 80 |
| Error | 25 / 84 | 40 `#BA1A1A` | 80 `#FFB4AB` |
| Success / warning / info | 148 / 68 / 232 | 40 | 80 |

- **Light theme:** calm, slightly cool tinted surfaces (neutral chroma 8 from Night) with a lavender-tinted `surfaceStrong`
  (primary at 6%); personality comes from the violet primary and the lavender/azure containers, never from large coloured areas.
- **Dark theme:** surfaces are night-tinted neutrals (tone 4-24, container ladder 4/10/12/17/22); text is neutral 90, never pure white;
  `primary` is the lavender tone so the dark UI echoes the "chosen card" of the logo.
- **AMOLED (future, not MVP):** `color.amoled` overrides only surfaces: surface tone 2 (near-black, not `#000000`), container ladder
  tones 0/6/10/12/17 so cards, sheets and dialogs stay separated without shadows, and a stronger `outlineVariant` (neutral variant 40).
  Everything else stays `color.dark`. Contrast is already verified in the report; it is not wired to any setting.
- Brand violet itself is `#6F4DD1`; the UI primary `#6649BD` is tone 40 of the same hue, slightly lighter and calmer than the mark. This is
  deliberate: the mark keeps the exact brand value and the UI uses tonal roles ([design/README.md](../../README.md) colour hierarchy).

## Usage proportions

Guideline for any screen (surfaces include wallpapers):

| Share | What | Examples |
|---|---|---|
| ~70% | Surfaces and content | wallpapers, `surface`, `surfaceContainer*` |
| ~20% | Neutrals | `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`, text and icons |
| ~10% | Accent (action and selection only) | filled button, FAB, selected nav indicator and chip, switch on, slider, focus ring, progress |

Rules:

- **Primary** = the one main action per screen (download, apply filter). **Secondary** = selection state (chips, nav indicator via
  `secondaryContainer`). **Tertiary** = rare supportive accents (new, saved-to-folder badge, info), never body text.
- Success / warning / info appear only in feedback surfaces (snackbar, banners, status icons) and always with an icon and a word.
- A screen never carries more than two accent hues at once. No gradients in chrome. No tinted backgrounds behind wallpaper grids.

## Allowed and forbidden combinations

Ratios are WCAG contrast (text needs 4.5, large text and required graphics 3). UI roles are in the contrast report; these are the raw brand
colours for the mark, marketing and store graphics (from `contrast-report.md`, "Brand colour combinations").

| Pairing | Ratio | Verdict |
|---|---|---|
| Spark on Night | 17.48 | Allowed for text and graphics |
| Lavender on Night | 7.97 | Allowed for text and graphics |
| Mint on Night | 9.99 | Allowed for text and graphics |
| Azure on Night | 5.23 | Allowed for text and graphics |
| Violet on Spark (white) | 5.74 | Allowed for text and graphics |
| Violet on Night | 3.05 | Large text and graphics only (the swatch edge needs the logo gap) |
| Azure on Spark | 3.34 | Large text and graphics only |
| Violet on Mint | 3.28 | Graphics only |
| Spark on Mint | 1.75 | **Forbidden** for text and required graphics |
| Spark on Lavender | 2.19 | **Forbidden** for text and required graphics |
| Lavender on Mint | 1.25 | **Forbidden** (decoration inside the mark only) |
| Azure on Mint | 1.91 | **Forbidden** as text; adjacent swatches in the mark are separated by the construction gap |
| Azure on Violet | 1.72 | **Forbidden** as text |
| Lavender on Azure | 1.52 | **Forbidden** as text |
| Lavender on Violet | 2.62 | **Forbidden** as text |

Also forbidden: recolouring the mark; using a brand colour as a UI role at full strength; text over a wallpaper without a scrim (see the
[contrast report](../../system/accessibility/contrast-report.md), wallpaper section); using a wallpaper-extracted or provider search colour
as a theme colour; colour as the only carrier of meaning (selected, favourite, error always add an icon or a label); more than three of
the five brand hues in a single graphic besides the mark.

## Text and icons on wallpapers

Over an image, content uses `onImage` (neutral 98 `#F9F9FE`) on a black scrim gradient. A mid-grey image is *not* the worst case; a bright one is.
Verified against the 4.5:1 text target:

| Image under the text | Min scrim alpha for 4.5 | Token |
|---|---|---|
| mid-grey `#808080` | 0.10 | `opacity.imageScrimMedium` 0.45 covers images up to `#D1D1D1` |
| light grey `#C0C0C0` | 0.40 | same |
| saturated yellow `#FFE066` | 0.49 | `opacity.imageScrimStrong` 0.62 |
| white `#FFFFFF` | 0.55 | `opacity.imageScrimStrong` 0.62 covers every image |

Viewer top bar icons (3:1) use `opacity.imageScrimTop` 0.45; badges over tiles use `opacity.badgeBackdrop` 0.62 behind `onImage`.
Text on images is limited to short labels.

## Provider colour search (layer 5) in the UI

Swatches for Wallhaven's 29 colours (or any provider palette) show the provider's own hex, a visible 2 dp outline in `outline` so light
swatches are visible on `surface`, a check mark when selected (not colour alone) and an accessible name. They are neutral content, not theme.
