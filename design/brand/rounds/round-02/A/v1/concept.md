# A round 2 / v1: "Open Panels" (lighter strokes, defined reveal)

## Idea
Same Two Panels W (pink V + amber V crossing, teal reveal at the crossing), rebuilt with lighter arms and a wider stance so the valleys stay open and the overlap is a clean, single rhombus.

## What changed vs round 1 and how it answers the feedback
- Arm width 7 (horizontal) instead of about 9.8: about 30 percent lighter. Valleys are about 2x wider.
- Offset between the V's 15.5 (was 18 scaled to 13.5) with wider V's (half width 18.5), so the four arm tops are clearly separated (pink, amber, pink, amber) and the W reads as four strokes, not a blob.
- Valley bottoms rounded with a small radius (2.6) instead of a soft U that closed at small size.
- Teal rhombus is now 7 wide by 17.5 tall (computed intersection of the two crossing arms), larger and taller than round 1, with rounded tips (r 0.5) instead of hairline points.
- Mark spans x 28.5-79.5, y 33-75: wider than round 1 (49 x 42), using the safe circle better.

## Palette (provisional)
Background #1B1340, left panel #FF5C8A, right panel #FFC857, reveal #3DD9C4.

## Construction
Two 6-vertex V polygons (horizontal cuts, arm slope 0.44 dx/dy), corners r 1.2, valley r 2.6. Reveal = geometric intersection of V1 right arm and V2 left arm. Mono: one evenodd path, so the overlap is a real hole.
Max radius from (54,54): 32.7 (measured on a 1080 px raster of the mono layer; limit 33).

## Strengths
Closest to the round-1 concept; most open counters of the three; teal diamond reads at 48 px.

## Risks
Still a wide letter; teal diamond is about 2.5 px wide at 24 px; pink and amber have similar luminance (grayscale shows the split only by the diamond edge); mono XOR hole is small at 24 px.
