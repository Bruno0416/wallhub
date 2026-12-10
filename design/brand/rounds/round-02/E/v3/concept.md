# Candidate E round 2, v3: Three-blade tonal fan

## Idea
A bold simplification: three wide blades in one violet family (dark, mid, pale) opening 120 deg about a bottom pivot; the outline echoes a W or a scallop.

## Changed vs the original (round-01/E)
Three blades instead of four; one hue (lilac family) instead of four, which removes the busy rainbow and the paint-app reading; wide petals; fully symmetric; no hub.

## Palette
Background #1E1640; #6E56D6, #A78BFA, #E4DBFF (tonal ramp, dark to pale). Colours can later be swapped for dynamic colour roles.

## Construction
All blades are annular sectors about one pivot (inner radius r0, outer radius R, angular width, uniform angular gap), with a large fillet on the outer corners and a small one on the inner corners. Generated analytically: fillets are exact tangent arcs; the whole mark is then scaled and translated so its minimum enclosing circle is centred on (54,54). Parameters: r0 10, R 50, blade 36 deg, step 42 deg, outer fillet 9, inner fillet 2 (scale about 0.83).
Fill-only, no strokes, ~7 nodes per blade, 2-decimal coordinates. Mono layer uses the same paths in #000 with the real gaps.

## Safe zone
Max distance of any foreground point from (54,54): 32.6 (limit 33), measured on densely sampled outlines. Enclosing circle centred, so the mark is optically centred in circular masks.

## Strengths
Simplest and sturdiest at 16-32 px; strong silhouette with only two gaps; tonal ramp stays legible in grayscale (three distinct values) and in mono; calm next to wallpapers.

## Risks
Furthest from the original (loses the 'variety of hues' idea); can read as a lotus, tulip, shell or generic fan; symmetric shape is more generic; dark blade has lower contrast on the indigo background (still about 3:1).
