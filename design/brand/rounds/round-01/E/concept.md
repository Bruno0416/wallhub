# Candidate E (Experimental): "Swatch Fan"

## Concept
A quarter-fan of four wallpaper "swatches" opening from a single pivot, in the manner of a paint-chip / Pantone fan. Each swatch is one source, mood or collection; the fan is the **hub** they all hang from (the white pivot dot). No W, no frame, no mountain-sun, no picture glyph. The idea is personalisation by choosing: you fan out the options and pick one. The final swatch is a full, rounded "pill" card, the one currently chosen; the earlier ones are only partly visible, which reads as depth and as a stack that keeps going (variety, discovery). The silhouette is a diagonal, asymmetric fan that sweeps up and to the left from a pivot at lower-left, unlike any gallery or wallpaper brand.

## Construction and proportions
- Canvas 108 x 108, mark bbox about x 23.4-83.7, y 27-81.5 (60.3 x 54.3 units), fully inside the 66 x 66 safe zone (21-87), centred optically (visual weight sits lower right, so the box is nudged up and left).
- Pivot P = (37.2, 76.7). Every swatch is the same rounded rectangle: 19 wide, 50 long, corner radius 9.5 (= half the width, so ends are full semicircles), its inner end starting 8 units from P.
- Swatches are rotated about P at a constant step of 24 deg, starting at -6 deg (so the first leans slightly left of vertical, which makes the fan feel opened and not rigid): -6, 18, 42, 66 deg.
- Each swatch except the front one is cut by the neighbouring swatch's edge offset by a constant 3-unit gap (edge-parallel, so the gap is a uniform ribbon, not a wedge). Cuts are exact: the paths were computed analytically (rounded-rect primitives intersected with the half-plane), not hand-sliced, and emitted as lines plus true 9.5-radius arcs. No clip paths, masks or strokes are in the final SVG.
- Curve logic: one radius everywhere (9.5). Straight edges are the 4 radial cuts; curves are only the round caps. A hard sliver tip plus a fully round cap on every swatch gives the "organic but precise" Morph feel.
- Hub: circle r 5 at P, gap to nearest swatch about 3 units, matching the swatch gap.
- Stroke-free, fill-only, 5 shapes in the full-colour layer, 5 in the mono layer. File sizes under 1 KB.

## Provisional palette
| Hex | Role |
|---|---|
| #1E1640 | Background (deep indigo, flat) |
| #4FD8E8 | Swatch 1, cyan |
| #FFC24D | Swatch 2, amber |
| #FF6A5C | Swatch 3, coral |
| #B8A1FF | Swatch 4 (front), lilac; candidate primary brand accent |
| #FFFFFF | Hub |

Swatch colours are interchangeable with a user's accent or dynamic colour, which is the point of the concept.

## Small-size behaviour
- 96-48 px: all four swatches and the hub read clearly.
- 32 px: swatches become a four-colour fan; the gap is about 0.6 px but colour separation compensates.
- 24 / 16 px: silhouette (diagonal fan plus pill plus dot) still identifiable by shape and warm/cool colour stripes; the slivers fuse and the hub dot shrinks to a pixel. Lost: individual swatch edges and the tapered tips.
- Monochrome (themed icon): the 3-unit gaps keep the four swatches separate and the hub reads as a dot; at 16-24 px the gaps blur and the mono mark becomes a solid fan wedge plus dot, still distinctive.

## Brand-system evolution
- Wordmark: place the fan to the left of "WallHub" with the pivot dot becoming the dot of the type or a hub bullet.
- Pattern: repeat the fan rotated around grid nodes, or a rosette of 12 fans around a hub for splash/backgrounds.
- Motion: the fan opens with a spring (rotation about P, staggered per swatch), a loading state that cycles the front swatch, a collection-added gesture where a new swatch joins the fan.
- Illustration: empty states as an open fan of blank swatches; swatch colours extracted from the current wallpaper (live tint).
- UI: the swatch shape (pill with one square-cut tip) can be used as a chip or tab indicator; the pivot dot as a hub marker.

## Strengths
- Own silhouette: asymmetric diagonal fan, instantly separable from squares, circles and letters.
- Expresses personalisation and variety (palette choice) while the app's wallpapers stay the protagonists.
- Works in mono because the shape is built with real gaps, no colour-dependent overlaps.
- Geometrically strict: one radius, one step angle, one gap, one pivot.

## Limitations and risks
- Pivot dot beside the tapered cyan sliver can read as an exclamation mark at small sizes. Mitigation if selected: enlarge the swatch gap or place the dot on the fan axis.
- A colour fan can be associated with paint / colour apps more than wallpaper gallery apps; wallpaper meaning comes from context and the portrait card shapes.
- Four saturated colours give a busy full-colour mark; themed icon is calmer.
- Visual weight is lower right; the mark looks a little small inside circle masks (about 54 of 66 safe units).
- Sharp sliver tips are narrow; on very low density screens they antialias away.

## Tools used
Python 3 for analytic geometry (rounded rectangle and half-plane intersection, spacing search), SVG written by hand from the computed values, rsvg-convert for renders, ImageMagick for bbox checks, and `design/brand/tools/render_candidate.sh` for all delivered PNGs.

## Originality statement
The mark was drawn from scratch from a rotation, a constant gap and a single radius. No icon library, stock symbol or existing logo was traced or used as a base, and no logo library was consulted. Pantone-style fans are a generic physical object, but this particular asymmetric four-swatch construction with an offset pivot hub is original to this exploration.

## Revision 1 — safe-zone fit
- The safe zone is a circle of 66 dp diameter centred at (54,54), so every foreground point must be within radius 33. The first version reached radius 37.1 and was clipped in circle masks.
- Fix: the whole construction was scaled uniformly by 0.92 (swatch 17.5 x 46, radius 8.74, gap 2.76, 24 deg step and -6 deg start unchanged) and re-centred. The mark now fits a minimum enclosing circle centred on the icon, then nudged 1.2 units up to compensate the lower-right visual weight.
- New pivot (40.87, 75.37). Measured maximum radius from (54,54): 31.9 dp (limit 33). Pixel centroid about (54.2, 55.6).
- Hub dot enlarged to r 4.97 (from 5) relative to the fan so it reads as a hub, not a full stop; the "!" reading at small sizes is reduced but not removed.
- symbol.svg and symbol-mono.svg carry identical geometry; keylines.png was checked, the mark sits inside the dashed 66 dp circle in all masks.
- Note: the white hub is invisible in preview.png (transparent background shown on white); it is visible on light.png, dark.png and in the coloured icon.
