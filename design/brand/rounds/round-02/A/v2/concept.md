# A round 2 / v2: "Knot" (overlap as negative space)

## Idea
No third colour. The two V panels (pink, amber) cross, and the crossing is expressed only as an enlarged diamond-shaped gap: each arm is cut short of the other, so the overlap becomes empty space (an over/under knot). The mark is a W broken once around a hole.

## What changed vs round 1 and how it answers the feedback
- The teal diamond (muddy at small size) is removed. Its place is a gap of about 12 x 20 units that shows the background, so the crossing is the highest-contrast feature instead of the lowest.
- Arms 8.5 wide (was about 9.8) with the centre opened by cuts, which gives a large central counter.
- The two upper arm tips are separated from their V's by the gap, which reinforces the four-peak W silhouette.
- Mono is identical to the colour shape (real gaps, no XOR trick), so themed icons keep the full idea.

## Palette (provisional)
Background #1B1340, left panel #FF5C8A, right panel #FFC857 (two colours only).

## Construction
Two V polygons (half width 18, arm slope 0.43, horizontal cuts). Each is clipped by half-planes parallel to the other's crossing arm, with a 2.4 unit gap on each side. Pieces: pink 6 + 4 vertices, amber 6 + 4. Corners r 1.0. Mono = same four subpaths, filled, evenodd with no overlaps.
(Superseded by Revision 1 below.)

## Strengths
Simplest palette; strongest counters; no tiny coloured shape to lose; mono equals colour.

## Risks
The two floating top tips (about 8 units wide) are small: at 24 px they may read as specks and the W can look like a W with a notch rather than two overlapping panels. The diagonal cut faces look slightly mechanical. The overlap concept is less literal (no "reveal"), so the wallpaper-layering metaphor is weaker.

## Revision 1 (orchestrator review: v2 read as fragments)
The first version cut both V's around a central hole and left two small floating tips and a notch; it read as fragments at 24-48 px. Redesigned as a true over/under weave with no third colour:
- Front panel (amber) is a complete, uninterrupted V (arm 8, half width 18.4).
- Back panel (pink) is a complete V interrupted only once, where its right arm passes behind the front V's left arm, by a constant-width gap of 2.8 units (about 3.1 horizontal) parallel to that arm.
- The offset is chosen (d = arm width + gap, about 11.1) so the gap edge passes exactly through the back V's inner valley point: no jog or notch. Result is two substantial pieces for the back panel (the left arm with apex, and the upper right arm wedge, about arm width wide and 60% of the arm long); nothing smaller than an arm.
- Mono = colour shape (three non-overlapping subpaths, real gaps). Max radius 30.8 (rasterized mono layer; limit 33).
Remaining risk: the upper pink wedge is the smallest piece (about 9 x 20 units); the mark is slightly smaller than v1/v3 and the reveal metaphor is the gap only.
