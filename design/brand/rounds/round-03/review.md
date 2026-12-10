# Logo round 03 — orchestrator review

The owner chose the original **E "Swatch Fan"** (round 01, safe-zone-fitted version) and asked for two
targeted changes before moving to the visual identity:

1. Soften the hard corners slightly, so they follow the rounded language (noticeable, not very round).
2. Change the colour choice, keeping the lilac of the front card (`#B8A1FF`).

Nothing is approved yet: the owner picks a palette and gives explicit approval (OQ-010).

## Geometry (shared by p1–p3)

Same pivot, angles, swatch sizes, end radius and hub dot as the original. Every hard corner
(cut edge meeting an end cap, tapered tips near the pivot) now has a tangent circular fillet of
r = 2.0 units, built analytically; see [`E/geometry.md`](E/geometry.md). Raster-measured max radius
31.9 dp (limit 33). Comparison sheet: [`E/comparison.png`](E/comparison.png) (original + p1–p3).

## Palettes (front card `#B8A1FF` in all)

| | Background | Swatch 1 | Swatch 2 | Swatch 3 | Character |
|---|---|---|---|---|---|
| p1 analogous cool | `#14123A` | `#4A63F0` | `#86B8FF` | `#6A4FD6` | calm, blue-violet, most restrained |
| p2 warm complement | `#1C1030` | `#C8F169` | `#FF8660` | `#D9468F` | energetic, loudest |
| p3 aurora | `#0E1A2B` | `#3DDBB5` | `#4F8BF0` | `#6F4DD1` | fresh, teal→blue→violet ramp into the lilac |

Notes: swatch 3 in p1 and p3 sits at the 3:1 contrast minimum against the background; the white hub
needs a ring or tint on light surfaces when the symbol is used without its background (to be solved
in P7).
