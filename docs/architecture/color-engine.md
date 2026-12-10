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
> `wallhub_core::colors`, written in WallHub. The table is kept only as a record of the earlier plan.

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
| `engine.rs`, `generation.rs`, `palette/*`, `scheme/*`, `theme/*`, `compat.rs`, `optimize/*` | - | **Not used** | UI scheme generation: Flutter/Morph handle UI colours; only a seed colour might be derived |
| `media/*` (ffmpeg subprocess, Wallpaper Engine packages) | - | **Never** | Unusable on Android and unwanted |
| Crates `theme-export`, `huegen` CLI | - | **Not used** | Editor/terminal exporters |

Total vendored: about 1,200-1,400 lines after trimming, into `wallhub_core/src/colors/vendored/`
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
The picker (Dart UI, HSV wheel/sliders) produces sRGB u8; Rust normalises it to canonical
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

Features over the downscaled pixels (`L, C, h` per pixel): `meanL`; percentiles `L5`, `L95`;
`stdL`; chromatic fraction `fc` = share of pixels with `C >= 0.04` (neutral fraction `fn = 1 - fc`);
mean chroma of chromatic pixels `Cc`; chroma-weighted hue resultant `R = |sum C_i e^{i h_i}| / sum C_i`
over chromatic pixels with mean direction `mu`; near-black share `fb` = pixels whose maximum sRGB
channel is <= 12.

| Tag | Rule (all must hold) | Kind | Limitations |
|---|---|---|---|
| `amoled` | `fb >= 0.50` and `meanL < 0.25` | Feature exact, threshold heuristic | JPEG noise can lift pure blacks above 12; dark gradients not "true black" are rejected on purpose |
| `dark` | `meanL < 0.40` | Heuristic | Whole-image mean ignores subject placement; `theme_mode` edge weighting is used as tie-breaker when `0.35 <= meanL <= 0.45` |
| `light` | `meanL > 0.72` | Heuristic | Snow/sky photos can be "light" yet contain dark subjects |
| `vibrant` | `fc >= 0.60` and `Cc >= 0.12` and `0.25 <= meanL <= 0.85` | Heuristic | Chroma depends on gamut mapping of JPEG encoding |
| `pastel` | `meanL >= 0.75` and `fc >= 0.50` and `0.03 <= Cc <= 0.09` | Heuristic | Border with "washed out" photos is subjective |
| `monochrome` | `fn >= 0.92` (greyscale) **or** (`fc >= 0.30` and `R >= 0.92`: one hue) | Heuristic | Duotone with two hues is not monochrome |
| `warm` | `fc >= 0.25` and `R >= 0.45` and `mu` in `[350, 360) U [0, 120]` degrees | Heuristic | Hue boundaries are cultural conventions; greens and purples are neither |
| `cool` | `fc >= 0.25` and `R >= 0.45` and `mu` in `[170, 290]` degrees | Heuristic | Same |
| `high_contrast` | `L95 - L5 >= 0.70` and `stdL >= 0.22` | Heuristic | Thumbnails after JPEG compression soften extremes |
| `similar(to X)` | palette distance `<= SIMILAR`, section 6 | Heuristic | Based on 5 clusters, ignores layout |

Tags are not mutually exclusive (a wallpaper can be `dark` and `cool` and `high_contrast`) and are
stored as a bitmask. Every tag carries no probability in v0.1.0; the UI says "estimated". Before a
tag ships it needs a hand-labelled sample (at least 60 thumbnails, balanced) with the achieved
precision recorded in the test suite; thresholds change only through `algo_version` bumps.

## 6. Palette similarity

For palettes `A = {(c_i, w_i)}` and `B = {(d_j, v_j)}` (weights normalised): 

```
dist(A, B) = 0.5 * sum_i w_i * min_j dE(c_i, d_j) + 0.5 * sum_j v_j * min_i dE(d_j, c_i)
```

A symmetric nearest-colour distance (cheap EMD approximation). `similar` when `dist <= 0.06`;
ranking uses the raw distance. Colour-to-palette match for a user colour `q`:
`match(q, P) = min_i dE(q, c_i)` counting only clusters with `w_i >= 0.08`.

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

- Recent colours (max 12) and saved palettes (named, up to 12 colours) live in SQLite
  ([schema](../data/schema.md)). A colour from a wallpaper's dominant palette can be sent to the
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
| Later | Contrast hints for lock/home screen text; Morph theme seed from the dominant colour (`ColorScheme.fromSeed`); calibration with user feedback | none yet |

## Related

[provider-system](provider-system.md) · [performance](performance.md) · [`docs/data/schema.md`](../data/schema.md) · [dependency-strategy](dependency-strategy.md)
