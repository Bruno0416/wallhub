# Candidate E round 2, v1: Resolved Swatch Fan

## Idea
The original quarter fan with the hub dot removed: blades converge on an empty pivot, so the exclamation-mark reading disappears. Same four hues.

## Changed vs the original (round-01/E)
Hub dot removed (pivot is implied by the converging blade tips); blades are rounded sectors instead of cut stadiums, with uniform angular gaps; start angle -8 deg, 24 deg step; mark centred by enclosing circle instead of by eye (original was nudged up/left).

## Palette
Background #1E1640; blades #4FD8E8, #FFC24D, #FF6A5C, #B8A1FF (unchanged).

## Construction
All blades are annular sectors about one pivot (inner radius r0, outer radius R, angular width, uniform angular gap), with a large fillet on the outer corners and a small one on the inner corners. Generated analytically: fillets are exact tangent arcs; the whole mark is then scaled and translated so its minimum enclosing circle is centred on (54,54). Parameters: r0 12, R 50, blade 20 deg, step 24 deg, outer fillet 7, inner fillet 1 (before scaling, scale about 1.0).
Fill-only, no strokes, ~7 nodes per blade, 2-decimal coordinates. Mono layer uses the same paths in #000 with the real gaps.

## Safe zone
Max distance of any foreground point from (54,54): 32.6 (limit 33), measured on densely sampled outlines. Enclosing circle centred, so the mark is optically centred in circular masks.

## Strengths
Closest to the owner's chosen original; clean silhouette; no dot to misread; fills the circle better; mono has clear gaps.

## Risks
Still a four-hue colour fan (paint-chip association); blades are slimmer than the original swatches, less 'wallpaper card'; as a quarter fan the mass sits lower-right inside the enclosing circle; tips converge into slivers that fuse at 16 px.
