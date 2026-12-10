# A round 2 / v3: "Wide Stance" (rounded four-stroke W)

## Idea
Different panel geometry: two V's built from round-capped strokes (capsule arms) set far apart, so the W is four clear strokes with a teal diamond where the two inner arms cross at mid-height.

## What changed vs round 1 and how it answers the feedback
- Panel offset 19 (V half width 16.5, centreline). The inner arm tops are well separated, so the W silhouette has an obvious middle peak and wide, rounded valleys; the old "VV blob" reading is gone.
- Arm thickness 7.4 measured perpendicular (round 1 was about 9.1), with semicircular ends perpendicular to the arm instead of flat horizontal cuts: softer, friendlier, more distinct from a generic zig-zag.
- Arm slope about 1.06 dx/dy (about 47 degrees from vertical) versus 17 in round 1: wider and flatter, so it uses the horizontal extent of the safe circle and keeps the valleys deep and open.
- Teal diamond is the intersection of the two crossing arms (about 9 x 14 units), sitting in the open centre.

## Palette (provisional)
Background #1B1340, left panel #FF5C8A, right panel #FFC857, reveal #3DD9C4.

## Construction
Each V is a polyline offset to a 7.4 wide polygon (6 vertices: 4 end corners r 3.7 forming semicircular caps, outer apex r 3.2, inner apex r 2.4), emitted as lines plus circular arcs. Reveal = intersection of the crossing arms (r 0.8). Mono: one evenodd path, overlap is a hole.
Max radius from (54,54): 32.4 (measured on a 1080 px raster of the mono layer; limit 33). Bounds approx x 27-81, y 35-73.

## Strengths
Most legible W at 24-48 px of the three; friendly rounded character; clear four-stroke rhythm; pink and amber separate well in grayscale.

## Risks
Rounded caps make the mark closer to common rounded-stroke app icons (less ownable); the flat wide aspect leaves large empty areas above and below under the circular mask; the mono XOR hole is small at 24 px; the top cap of the left arm sits near the safe-circle edge (radius about 32).
