# Candidate D - "Morph Expressive": the Squish W

## Concept
A single soft, sculptural body that reads as a **W** and as a **morphing blob / three petals rising from one base**. Three unequal top lobes (left round, centre tall, right swept) stand for variety and discovery: many wallpapers, one hub. A pink "pixel/seed" dot at the heart is the second surface: the wallpaper you pick. The W is only half-legible on purpose; the silhouette is organic first, letter second, so it avoids the "W in a circle" cliche.

## Construction and proportions
- One closed path, 13 cubic Bezier segments, all hand-placed on a 108 grid. No primitives except the dot.
- Curve logic: lobes are asymmetric (left r~9, centre taller and narrower, right leaning outward), valleys are narrow teardrops (deep, small radius), the base has two fat feet separated by a round-topped slot. Every join has collinear control handles (G1 continuous, no kinks).
- Extent: x 22-86 (64 wide), y 27-83 (56 tall); inside the 66 x 66 safe zone (21-87). Optical centre about (54, 54). Dot: centre (54,50), r 5.5.
- Background: flat full-bleed square, no gradient needed.

## Provisional palette
- #2B1B6B deep indigo - background
- #FFE27A warm butter yellow - body (contrast with indigo ~ 11:1)
- #FF5C8A hot pink - dot accent

## Monochrome
Same silhouette in one path; the dot is an even-odd cut-out so it still reads when tinted by the system.

## Small-size behaviour
At 48 px and 32 px the W silhouette and slot read clearly. At 24 and 16 px the valleys and dot blur: it becomes a yellow tooth/W-like blob with a speck; silhouette still distinctive, the dot disappears (loss: accent).

## Strengths
Bold, friendly, very Material 3 Expressive; strong colour contrast; unusual silhouette; survives circle, squircle and rounded-square masks; easy to animate (lobes breathing, dot as seed for empty states).

## Limitations / risks
- Slot under the body plus lobes can read as a molar tooth to some eyes.
- Narrow valleys and slot clog at 16 px.
- Warm yellow-on-indigo is loud; may compete with wallpapers if used in-app at large sizes.
- Dot cut-out in themed mode is small.

## Tools
Hand-written SVG paths, rsvg-convert for review, project render_candidate.sh.

## Originality
Curves were drawn from scratch; no M3 cookie/clover shape or stock/library logo was used or traced.

## Revision 1 — safe-zone fit
- Cause: the first version reached radius 37.6 dp from (54,54), outside the 66 dp circular safe zone (r 33) and clipped by circle masks (r 36).
- Fix: both central valleys were widened and made rounder, then the whole path was scaled about (54,54) by 0.868 so the farthest point (outer lobes and lower feet) sits at r = 32.6 dp (<= 33).
- New bounds: x 26.2-81.6, y 31.2-76.8 (about 55 x 46 dp). Dot: centre (54, 50.5), r 4.8.
- Verified in keylines.png (inside the dashed 66 dp circle), android-preview.png (no clipping in circle, squircle, rounded square, themed) and small-sizes.png (valleys read down to 32 px; at 16-24 px the dot is a speck).
- Trade-off: the mark is smaller within the icon (about 46 dp tall); the bold silhouette still reads well.
