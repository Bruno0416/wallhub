# B v1 - Strata, hand-constructed wave bands

## Idea
Three identical S-wave bands, stacked, with staggered end shelves so the layers read as sliding past each other.

## Changes vs round 1 / answer to the feedback
- No boolean cuts, no morphological rounding, no fitted polylines. Every band is built from one cubic (the S) plus two straight shelves and two cap cubics.
- Both edges of every band are the same S-cubic translated vertically: exact constant thickness (11 pre-scale) and exact constant gap (4.5). No bellies or shoulders are possible.
- All end caps are identical D-shaped caps (one cubic, tangent to the edges because the S ends horizontally). The slide is expressed only by shelf length (top 0/12, middle 10/0, bottom 2/12), not by deformation.

## Palette
#14111F background, #FF7A59 top, #B04DFF middle, #5B6CFF bottom (round-1 palette).

## Construction
S = cubic (0,40) (22,40) (28,18) (50,18). Band = shelf line + S + shelf line + cap cubic (handles 2/3 of thickness) + mirrored return. 8 segments per band, 24 nodes total. Scaled uniformly by 0.698 and centred on the smallest enclosing circle. Max radius from (54,54): 32.90 (safe 33). Bounds x 22.2-80.2, y 31.7-76.3.

## Strengths
Closest to round 1 (same family), clear three-colour rhythm, confident constant-width strokes.

## Risks
Reads like a stylised "waves/menu/equalizer" glyph; wide and short, so it uses the safe circle only along its width; at 16 px the S flattens.

## Revision 1 - true offset bands
Previous bands were vertical translations (constant vertical, not perpendicular, thickness) and their caps looked fatter than the stroke. Now every band is a true parallel stroke: centreline offsets of one S-cubic (0,34)(22,34)(32,18)(54,18) at d = -17, 0, +17, each side +/-6 (width 12, gap 5, both perpendicular and constant). Each offset side is 6 cubics (end-point and tangent exact, handle lengths scaled, error vs true offset <= 0.11 unit pre-scale, about 0.08 dp), joined to flat shelves; caps are exact semicircular arcs of radius 6 (width = stroke). Max slope 0.50 (about 27 degrees), minimum centreline radius 42.9 vs 23 max offset, so no pinching. Scale 0.690 (re-fitted after fixing the arc-cap sampling error that under-measured radius), 54 nodes, bounds x 22.1-80.8, y 32.5-75.2. Raster-measured max radius (864 px render): 32.74 colour, 32.69 mono. Smaller min radius is why the S was flattened.
