# B v2 - Two bold offset S-ribbons

## Idea
Fewer, bolder pieces: two identical fat S-ribbons, one coral and one blue, one offset below the other. Maximum graphic rhythm, almost a single flowing "S" read twice.

## Changes vs round 1 / answer to the feedback
- Three bands become two; thickness 24 vs gap 7, so each piece is a single generous stroke with nothing to wobble.
- Pieces are exact translated copies of one shape. Each is 4 cubic segments: top S edge, cap, bottom S edge (the same cubic, vertically offset), cap. The caps are tangent to the ends of the S, so the outline is G1 everywhere.

## Palette
#14111F background, #FF7A59 top, #5B6CFF bottom. Violet dropped (the coral-to-blue pair carries the transition).

## Construction
S = cubic (0,34) (24,34) (32,6) (56,6); ribbon thickness 24, pitch 31 (gap 7). Uniform scale 0.622. 8 nodes total. Max radius 32.90. Bounds x 29.1-78.9, y 28.2-79.8.

## Strengths
Simplest and most legible at 16-32 px, best monochrome, strongest silhouette, fewest nodes.

## Risks
Loses the "three layers" count and the stepped sliding silhouette; reads as a generic swoosh/yin-yang pair or the "equals" sign; two colours are less ownable.

## Revision 1 - true offset ribbons
Previous ribbons had constant vertical thickness and D-shaped caps wider than the stroke. Now each ribbon is a true parallel stroke: offsets of the S-cubic (0,34)(24,34)(36,16)(60,16) at d = -15.5 / +15.5, each side +/-12 (width 24, gap 7 perpendicular and constant). Each side is 6 cubics (error <= 0.11 unit pre-scale), caps are exact semicircular arcs of radius 12 (cap width equals stroke width). Max slope 0.50, min centreline radius 46.4 vs 27.5 max offset, no pinching. Scale 0.645 (re-fitted after fixing the arc-cap sampling error that under-measured radius), 36 nodes, bounds x 26.9-81.1, y 30.5-77.5. Raster-measured max radius (864 px render): 32.73 colour, 32.69 mono.
