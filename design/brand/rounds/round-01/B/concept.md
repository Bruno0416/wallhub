# Candidate B - "Strata" (Wallpaper Layers)

## Concept
One wallpaper-shaped squircle is sliced by two S-shaped cuts into three strata that slide past each other along the cut
direction. Reading: layers and depth (parallax), a continuous image seen as many images (variety), and a
colour transition coral -> violet -> blue (personalisation, expressive colour). The cuts form an implicit "S" flow and
soft organic shapes in the spirit of Material 3 Expressive. It is not a picture frame, photo card stack or mountain glyph.

## Construction and proportions
- Base: 52 x 52 squircle (rounded square, corner radius 15, i.e. ~0.29 of side), centred at (54,54) before slicing.
- Cuts: two curves y = c + 5 sin(pi x / 34) at c = -10 and +10 (amplitude ~10% of side, half-wave across the shape),
  rotated -32 deg. Cut curves are therefore parallel; bands are equal-ish in visual weight.
- Slide: top band +5 and bottom band -5 units along the -32 deg cut axis; middle stays. This creates the stepped,
  parallax silhouette (middle band protrudes left, top/bottom right).
- Gap: front layers are offset 2.8 units into back layers (constant gap, = 2.6% of canvas), so gaps hold at 24-32 px.
- Corners of every piece rounded with radius 2.8 (open/close morphological rounding) so tips never go sharp.
- Geometry computed with Python/shapely (booleans + buffers), then flattened to dense polylines (tolerance 0.006 dp,
  visually smooth; ~1.5 KB per layer). Procedural, not traced from any logo. Final path could be refit to cubics later.
- Safe zone: mark bounds x 28-80, y 25.4-82.6 (52 x 57 dp), inside the 21-87 box. Optically centred in 108 canvas.
- Same silhouette and gaps in symbol-mono.svg (gaps are real negative space, no colour dependence).

## Provisional palette
- #14111F background (deep ink violet)
- #FF7A59 top stratum (coral)
- #B04DFF middle stratum (electric violet)
- #5B6CFF bottom stratum (indigo blue)
Flat colours, no gradients (a gradient across strata is a possible evolution).

## Small-size behaviour
At 48 px three bands and gaps read clearly. At 32 px still three tonal bands. At 24 and 16 px the offset silhouette
and the stripe rhythm survive, but the S-curvature flattens to near-straight bands and the 2.8 dp gap becomes ~1 px
(sub-pixel antialiasing blends bands); identity then relies on colour and the stepped outline.

## Strengths
Ownable stepped-S silhouette; layering reads in grayscale and one colour; strong Morph-like organic feel; works under
circle/squircle/rounded masks; extensible (bands as image strips, empty-state illustrations, gradient wordmark accent).

## Limitations and risks
- Can read as a stacked/folded "S" or a burger-like three-band glyph at 16 px.
- Three saturated hues are loud; the app's wallpapers must stay protagonists (consider a calmer in-app variant).
- Polyline paths are heavier than hand-fitted beziers; needs a refit before final.
- Mid-band left nub is a deliberate shift artefact; it may be refined.
- Not tested against real third-party icons beyond the render sheet.

## Tools
Python 3 + shapely (geometry), rsvg-convert and ImageMagick via render_candidate.sh (all PNGs). No raster, no text, no filters.

## Originality statement
Designed from scratch from the "slice and slide" idea; no library logo, stock symbol or existing mark was used,
traced or adapted. No other candidate was viewed.

## Revision 1 (technical clean-up; concept, palette, bounds unchanged)
- Paths: the dense polylines (kept as sketches/v1-polyline.svg) are replaced by cubic Bezier outlines, 17-33 segments
  per piece (about 3 KB per SVG), fitted with a least-squares Schneider fit (tolerance 0.012 dp, shared tangents at all
  split points, so every joint is G1) over a closed, fully rounded outline; coordinates have at most 2 decimals.
- Terminals: pieces are rounded by morphological opening with radius 5.5 (before and after the gap is cut), so the left
  bump on the violet band, its sharp top-right shoulder and the thin tail of the coral band no longer exist. Every band
  end now carries the same deliberate rounded cap (r 5.5, replacing the previous 2.8 corner radius).
- Gap: still a true constant 2.8 offset of the front band along the entire cut (geometric buffer, not a translation).
- Bounds unchanged: x 28.0-80.0, y 25.35-82.65. Tools: Python + shapely + numpy fitting; render_candidate.sh.
- Remaining note: the violet band's top-left still has a gentle S-shoulder where the cut meets the edge (intended
  slide step, now soft). At 16-24 px behaviour is as before.

## Revision 2 - safe-zone fit
Mark scaled x0.9715 about (54,54) so the farthest outline point is 32.8 dp from centre (was 33.76), inside the 33 dp safe circle; gap is now 2.72 dp; bounds x 28.74-79.26, y 26.17-81.83.
