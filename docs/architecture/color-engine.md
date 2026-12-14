# Colour engine

Design of colour discovery in Rust: the maths, the classifications
(with formulas, thresholds and limits), and how colour search maps onto each provider. Rules:
[`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Colour engine. Decision:
[ADR-0021](decisions/0021-independent-colour-engine.md) (supersedes ADR-0014). Requirement area FR-COLOR
([requirements](../product/requirements.md#fr-color)). Planned; scope per version in section 9.

## 1. Principles

- Colour maths in **OKLab/OKLCH**; sRGB only at the edges (input/output).
- **Exact** results are computed values (hex, distances, luminance, contrast). **Heuristic**
  results are classifications and clustering; they are labelled as estimates in the DTO
  (`confidence`, `is_estimate=true`) and in the UI.
- Only images already fetched legitimately are analysed: thumbnails and previews the user viewed,
  originals the user downloaded. No crawling of a catalogue to build colour indexes; no analysis of
  unseen items; analysis never triggers extra provider requests.
- Provider-native colour filters are used when the provider has them; everything else is
  `LocalRefinement` over loaded results and labelled so
  ([provider-system](provider-system.md#capability-support-levels)).

## 2. Huegen reuse analysis (historical, superseded)

> **Superseded by [ADR-0021](decisions/0021-independent-colour-engine.md).** WallHub and Huegen are
> independent projects: nothing below is vendored or used. v0.1.0 implements only HEX parsing,
> sRGB→OKLab, OKLab distance, nearest palette colour and palette distance in
> `engine::domain::colors`, written in WallHub. The table is kept only as a record of the earlier plan.

Source: `Bruno0416/huegen` (private, MIT, copyright 2026 Bruno0416), `origin/main` at commit
`6911b80ceaf7bbaf91ce5d3b1d605033ebad4560` (v0.6.0, 2026-11-15). Read-only audit on 2026-12-10;
line counts are from that commit.

| Huegen module (`crates/core/src`) | Lines | Decision | Notes |
|---|---|---|---|
| `color/mod.rs` | 302 | **Vendor, adapt** | Hex parse, OKLab/OKLCH conversion, perceptual distance (Euclid in OKLab), WCAG luminance/contrast, hue helpers. Replace `palette::Oklab` by in-file conversions (Ottosson matrices, section 3); fix WCAG sRGB threshold 0.03928 to 0.04045 |
| `quant/mod.rs` | 464 | **Vendor, adapt** | Deterministic OKLab K-means++ (fixed seed). Drop `rayon`; operate on a weighted 5-bit histogram instead of every pixel; `runs=1`, `max_iter<=12` |
| `scoring/mod.rs` | 373 | **Vendor subset** | Cluster scoring (weight/chroma/lightness) to pick an accent and rank clusters; chromatic profile for neutral images |
| `theme_mode.rs` | 269 | **Vendor, adapt** | Edge/corner-weighted lightness gives "dark/light background" with confidence; reused for the dark/light tag |
| `types.rs` | 455 | **Subset** | `RgbColor`, `ColorCluster` only; no UI/syntax/terminal palette types |
| `image/mod.rs` | 209 | **Adapt** | Pattern "decode, downscale with a fast filter, extract" kept; reimplemented on `image::DynamicImage::thumbnail` with `Limits`, taking bytes/paths from the cache |
| `error.rs` | small | **Rewrite** | `ColorError` (thiserror) |
| `engine.rs`, `generation.rs`, `palette/*`, `scheme/*`, `theme/*`, `compat.rs`, `optimize/*` | - | **Not used** | UI scheme generation: Material 3 handles UI colours; only a seed colour might be derived |
| `media/*` (ffmpeg subprocess, Wallpaper Engine packages) | - | **Never** | Unusable on Android and unwanted |
| Crates `theme-export`, `huegen` CLI | - | **Not used** | Editor/terminal exporters |

Total vendored: about 1,200-1,400 lines after trimming, into `engine/src/colors/vendored/`
with a header per file (`Adapted from huegen@6911b80, MIT, (c) 2026 Bruno0416`) and the licence
text in `THIRD_PARTY.md`. No git dependency (private repository, CI access, ffmpeg baggage). Newer
design lives on `origin/feature/huegen-v1-rust-engine` (rc, in flux); it is not used. The only
dependency the engine needs is `image` (jpeg/png/webp decoders, default features off); `palette` and
`rayon` are **not** added.

WallHub-specific code on top (own, not vendored): hue/neutral classifier, feature extraction,
classification tags, Wallhaven nearest-colour mapping, palette distance, recent colours and saved
palettes.

## 3. Maths

sRGB 8-bit to linear: `c = v/255`; `lin = c/12.92` if `c <= 0.04045` else `((c+0.055)/1.055)^2.4`
(inverse for output).

Linear sRGB to OKLab (Ottosson, <https://bottosson.github.io/posts/oklab/>, accessed 2026-12-10,
public domain/MIT):

```
l = 0.4122214708 r + 0.5363325363 g + 0.0514459929 b
m = 0.2119034982 r + 0.6806995451 g + 0.1073969566 b
s = 0.0883024619 r + 0.2817188376 g + 0.6299787005 b
l' = cbrt(l)  m' = cbrt(m)  s' = cbrt(s)
L =  0.2104542553 l' + 0.7936177850 m' - 0.0040720468 s'
a =  1.9779984951 l' - 2.4285922050 m' + 0.4505937099 s'
b =  0.0259040371 l' + 0.7827717662 m' - 0.8086757660 s'
C = sqrt(a^2 + b^2)      h = atan2(b, a) in degrees, normalised to [0, 360)
```

Distance: `dE = sqrt(dL^2 + da^2 + db^2)` (Euclidean in OKLab, called `dE_ok`; not CIEDE2000; adequate for
ranking). Hue difference uses the circular distance.

WCAG relative luminance `Y = 0.2126 R + 0.7152 G + 0.0722 B` on linear values; contrast ratio
`(Y1 + 0.05) / (Y2 + 0.05)` with the lighter on top, range 1-21. Used for text-over-wallpaper
legibility hints, not for classification.

Reference values (computed with the formulas above, for unit tests): white `L = 1.0`, black
`L = 0`; sRGB grey `#0c0c0c` has `L ~ 0.154`; `#666666` `L ~ 0.510`; `#c0c0c0` `L ~ 0.808`.

Input formats: `#RRGGBB`, `RRGGBB`, `#RGB` (expanded), `rgb(r,g,b)` and three integers 0-255.
The picker (Kotlin UI, HSV wheel/sliders) produces sRGB u8; Rust normalises it to canonical
lowercase `rrggbb`. Alpha is ignored.

### Distance constants (working values, to be validated)

| Constant | Value (`dE_ok`) | Used for |
|---|---|---|
| `SAME` | <= 0.02 | treat two colours as equal (dedupe palette entries, cache key rounding) |
| `SIMILAR` | <= 0.06 | "similar colour" search and palette merge threshold (0.04 for cluster merge) |
| `CLOSE` | <= 0.10 | acceptable match for local refinement against a user colour |
| `APPROX` | <= 0.20 | worst accepted when mapping to a provider's fixed colour set; beyond this the UI warns |

These are engineering constants chosen from the spacing of Wallhaven's 29 colours (nearest-neighbour
distances 0.04-0.35 in OKLab, recomputed 2026-12-10 from the computation below) and ordinary perceptual-difference intuition; they are
calibrated with a labelled sample before v0.1.0 ships and recorded in tests. Some gaps between Wallhaven's palette
colours exceed `APPROX` (0.20), so a colour falling in such a gap cannot be mapped within the accepted distance:
mapping quality labels must be calibrated against the real palette ([OQ-012](../project/open-questions.md)).

## 4. Extraction pipeline

```mermaid
flowchart LR
    File["Cached thumbnail file"] --> Dec["Decode (image, Limits)"]
    Dec --> Down["thumbnail() to <= 128 px"]
    Down --> Feat["Per-pixel OKLab/OKLCH features"]
    Down --> Hist["5-bit RGB histogram, weighted points <= ~4k"]
    Hist --> KM["K-means++ OKLab, k=5, seed 42"]
    KM --> Pal["Merge clusters closer than 0.04, weight >= 3 %, sort by weight"]
    Feat --> Cls["Classification tags"]
    Pal --> Store[("wallpaper_colors + profile")]
    Cls --> Store
```

- Runs in the colour worker (2 permits) via `spawn_blocking`; budget in [performance](performance.md).
- Deterministic: fixed seed, stable ordering; same bytes give same output (cache and tests rely on it).
- Output: up to 5 dominant colours `{hex, weight, L, C, h}` and a profile `{mean_L, mean_C, flags, algo_version}`.
- Re-analysis only when `algo_version` changes and the item is shown again.
- For Wallhaven the provider also supplies `colors[]` per item (values from its 29-colour palette).
  That is stored with `source='provider'` and used for refinement without any image work; our own
  clusters (`source='thumb'`) refine further and drive tags.

## 5. Classifications

**Retired in v0.5.0 (D-0501).** Implemented in v0.3.0 as `tones-v1`, classes were computed at
catalogue build time from each item's thumbnail and stored in the curated index (`tones`); they
were never computed for remote providers. With the last curated catalogue (NASA SVS) the
classifier (`domain/tones.rs`), the `tone_classes` capability and the `SearchQuery.tones` filter
were removed. `ToneClass` and `WallpaperSummary.tones` remain only so saved items of the retired
catalogues keep showing their classes from the library snapshot (`wallpapers.tones_json`). The
rules below are kept as the record of what those saved classes mean.

Features over every opaque pixel (alpha >= 128) of the decoded thumbnail sample, in OKLab
(`L, C, h`): `meanL`, `stdL`; linearly interpolated percentiles `L05`, `L50`, `L95`; near-black
share `fb` = pixels with `L < 0.10`; chromatic share `fc` = pixels with `C >= 0.04` (neutral share
`1 - fc`); `Cc` = mean chroma of chromatic pixels; chroma-weighted hue resultant `R` (0..1, 1 means
a single hue) over chromatic pixels; warm balance and cool balance = chroma-weighted share of
chromatic pixels whose hue is warm (`[350, 360) U [0, 120]` degrees) or cool (`[170, 290]`).

| Class | Rule (all must hold) | Limitations |
|---|---|---|
| `Amoled` | `fb >= 0.50` and `L50 < 0.10` | JPEG noise lifts pure blacks; mostly-black images with a bright subject still qualify on purpose |
| `Dark` | `L50 < 0.35` and `meanL < 0.40` | Whole-image statistics ignore where the subject sits |
| `Light` | `L50 > 0.75` and `meanL > 0.72` | Snow or sky photos with dark subjects can still be light |
| `Vibrant` | `fc >= 0.50` and `Cc >= 0.12` | Chroma depends on JPEG encoding and the sRGB gamut |
| `Pastel` | `meanL >= 0.75` and `fc >= 0.50` and `Cc <= 0.10` | Border with washed-out photos is subjective |
| `Monochrome` | `1 - fc >= 0.97` (greyscale) **or** (`fc >= 0.30` and `R >= 0.97`: one hue) | Muted landscapes with a dominant blue/grey cast qualify (96 of 207 CalyxOS items); duotones do not |
| `Warm` | `fc >= 0.25` and warm balance `>= 0.65` | Hue boundaries are conventions; greens and purples are neither |
| `Cool` | `fc >= 0.25` and cool balance `>= 0.65` (only when not warm) | Same |
| `HighContrast` | `L95 - L05 >= 0.70` and `stdL >= 0.22` | Thumbnails soften extremes |

Classes are not exclusive. The thresholds are engineering values checked against synthetic test
images (solid colours, gradients, mixes; 11 unit tests) and a visual review of the two bundled
catalogues, **not** a hand-labelled sample with measured precision: the UI presents them as
estimates. Any threshold change bumps `TONES_ALGORITHM`, which makes the next catalogue refresh
re-analyse every item instead of reusing it (historical: no catalogue is refreshed since v0.5.0).

Distribution in the bundled snapshots (2026-12-11):

| Catalogue | Amoled | Dark | Light | Vibrant | Pastel | Monochrome | Warm | Cool | HighContrast |
|---|---|---|---|---|---|---|---|---|---|
| CalyxOS (207) | 5 | 48 | 20 | 26 | 3 | 96 | 58 | 39 | 24 |
| NASA SVS (60) | 9 | 38 | 0 | 7 | 0 | 16 | 13 | 13 | 5 |

## 6. Palette similarity

For palettes `A = {(c_i, w_i)}` and `B = {(d_j, v_j)}` (weights normalised): 

```
dist(A, B) = 0.5 * sum_i w_i * min_j dE(c_i, d_j) + 0.5 * sum_j v_j * min_i dE(d_j, c_i)
```

A symmetric nearest-colour distance (cheap EMD approximation). `similar` when `dist <= 0.06`;
ranking uses the raw distance. Colour-to-palette match for a user colour `q`:
`match(q, P) = min_i dE(q, c_i)` counting only clusters with `w_i >= 0.08`.

### Palette search (v0.3.0, `palette-v1`)

A palette query has 2 to 5 target colours and a mode, `Any` or `All`
(`domain::colors::palette_score`). For an item palette `P = {(c_j, w_j)}` (weights summing to 1;
equal weights when only colours are known):

```
coverage(t, P) = sum over j with dE(t, c_j) <= CLOSE of w_j * (1 - dE(t, c_j) / CLOSE)
Any: matches when at least one target has a colour within CLOSE; score = mean coverage over targets
All: matches when every target has a colour within CLOSE;       score = mean coverage over targets
```

`CLOSE` is 0.10 (section 3), the same bound as single-colour refinement. Ties are broken by the
best distance (Any) or the worst per-target distance (All). A single colour (`color`) is the
one-target case of `Any`. Query validation (`domain::query::validate_color_query`): `palette`
must have 2..=5 colours in `0x000000..=0xFFFFFF` and cannot be combined with `color`
(`InvalidQuery`); a provider must declare `palette_search`, and every requested tone must be among
its declared support (`UnsupportedCapability`).

- Curated catalogues (until v0.4.x, retired): `Indexed`, scored over the precomputed weighted
  palette of every item, relevance-sorted by score.
- Wallhaven and Alpha Coders: `LocalRefinement` over loaded pages, using the provider colours or
  extracted thumbnail colours with equal weights, with the same look-ahead budget and
  "refining loaded results" status as single-colour refinement.

Catalogue palettes were extracted by the builder (removed in v0.5.0) from the thumbnail (same `palette-v1` k-means as
section 4) and stored as `["rrggbb", weight in thousandths]`, at most 5 entries.

## 7. Colour search per provider

### Wallhaven (v0.1.0)

Capability: `colors` is `Native` for the 29 allowed values and a single value per query
([provider-system](provider-system.md#2-wallhaven-descriptor-v010)).

Allowed set (hex, from <https://wallhaven.cc/help/api>, accessed 2026-12-10):
`660000 990000 cc0000 cc3333 ea4c88 993399 663399 333399 0066cc 0099cc 66cccc 77cc33 669900 336600 666600 999900 cccc33 ffff00 ffcc33 ff9900 ff6600 cc6633 996633 663300 000000 999999 cccccc ffffff 424153`.

1. **Nearest allowed colour**: for a user colour `q`, choose `argmin dE(q, allowed_k)`; tie-break by
   lower hue distance. The query sent is that value; the UI shows the mapped chip and, when
   `dE > CLOSE`, says the colour is approximate. Computed examples (OKLab distance): `#1e90ff`
   to `0099cc` 0.086; `#ff0000` to `cc3333` 0.097; `#ff69b4` to `ea4c88` 0.083; `#808080` to
   `999999` 0.083; `#f5f5dc` to `ffffff` 0.049; `#101010` to `000000` 0.173 (dark colours map
   coarsely, the UI warns above `CLOSE`).
2. **Local refinement over loaded results**: keep items for which `min(match over provider colors[],
   match over own clusters) <= CLOSE` of the exact user colour; labelled "refines loaded results"
   and subject to [look-ahead rules](pagination.md#case-8-local-filter-empties-a-page).
3. Multiple colours: Wallhaven accepts one; additional colours are `LocalRefinement` only.

### Other providers

If a provider has no colour filter (`Unsupported`), colour controls offer only local refinement of
the loaded results using colour data computed from the thumbnails already fetched for those results
(budget: analysis runs for visible and recently loaded items, 2 at a time). The control states it
works on loaded results only. Providers with their own colour filter declare it in the descriptor
like Wallhaven.

## 8. Library integration

- Recent colours (max 12) and saved palettes live in SQLite ([schema](../data/schema.md)). A
  saved palette (v0.3.0, `saved_palettes`) has a name of 1 to 80 characters after trimming,
  unique case-insensitively (`AlreadyExists`), and 1 to 5 colours (`InvalidInput` otherwise). A colour from a wallpaper's dominant palette can be sent to the
  picker or saved.
- A wallpaper's dominant colours are stored with its row so favorites/library can filter by colour
  and tag offline.

## 9. MVP and later

Targets follow [`requirements.md`](../product/requirements.md); the roadmap owns dates.

| Version | Scope | Requirement ids |
|---|---|---|
| v0.1.0 | HEX and RGB input, picker, recent colours (12), perceptual metric, Wallhaven nearest-colour native filter, local refinement via provider `colors[]`, provider colour chips on the detail screen | FR-COLOR-001..004, 007, 008, 009; FR-DETAIL-009 |
| v0.2.0 | Dominant-colour extraction from cached thumbnails (own clusters stored with `source='thumb'`, colour worker, `wallpaper_colors`) | FR-COLOR-006 |
| v0.3.0 | Classification tags with filters over loaded results and the library (`amoled`, `dark`, `light`, `vibrant`, `pastel`, `monochrome`, `warm`, `cool`, `high_contrast`), saved palettes, "similar colours", precomputed palettes for static catalogues | FR-COLOR-005, 010..017 |
| Later | Contrast hints for lock/home screen text; theme seed from the dominant colour; calibration with user feedback | none yet |

## Related

[catalogs](catalogs.md) · [provider-system](provider-system.md) · [performance](performance.md) · [`docs/data/schema.md`](../data/schema.md) · [dependency-strategy](dependency-strategy.md)
