# WallHub candidate C: "Hub and Discovery"

> Sections below describe v1 (four-petal pinwheel, kept as `sketches/v1-pinwheel.svg`). The current `symbol.svg` is the
> Revision 1 design described in the final section, which supersedes them.

## Concept
Four lens-shaped petals, one per wallpaper source, orbit an empty centre. The negative space between them is a
four-point star: the "hub" where sources meet and where a new find sparkles. The app opens one source at a time, so the
colours stay separate (four voices) while the silhouette is a single circle-like badge. The hub is made of nothing:
the wallpapers are the content that fills it. Colours stand for variety and personalisation; the star stands for
discovery.

## Construction and proportions
- Canvas 108 x 108, centre (54,54). Each petal is a 28 x 28 square with two opposite corners rounded at full radius
  (r = 28, i.e. two quarter-circle arcs meeting at tips), the other two corners at r = 1.2 (soft tips).
- Gap between petals: 4 units (cross-shaped), mirrored on both axes. Petal origins at
  x,y = 24 and 56 (54 - 2 - 28 and 54 + 2).
- Tip axes alternate: TL and BR petals run along the "\" diagonal, TR and BL along "/" (4-fold mirror symmetry, no
  rotation tricks). Outer silhouette approximates a circle of about 60 units, so it survives circle, squircle and
  rounded-square masks equally.
- Safe zone: mark spans x,y in [24, 84] (60 x 60) inside the required [21, 87]. 3 units of margin on every side.
- Curve logic: only circular arcs of one radius (28), so every curve is the same family; no free bezier.
- Mono: same four paths, black, transparent background.

## Provisional palette
| Hex | Role |
|---|---|
| #FF6B5A | Petal 1, coral |
| #FFC23D | Petal 2, amber (brightest, anchors top right) |
| #6C7BFF | Petal 3, periwinkle |
| #2FD0A6 | Petal 4, mint |
| #241E38 to #120F1C | Background gradient (flat fallback #1A1627) |

Petal colours map loosely to Morph/M3 expressive accent roles; any four-hue set works.

## Small sizes
Silhouette (circle of four blobs with a cross gap) stays identifiable at 32 and 48 px. At 24 px the petals are still
four distinct colour dots. At 16 px the star hub is mostly lost and it reads as a four-colour dot cluster; colours
carry the recognition, the 4 unit gap is about 0.6 px. Tips are rounded at r 1.2 so they do not alias into fuzz.

## Strengths
- Strong, simple, 4-fold silhouette; star in negative space is a memorable second reading.
- Pure geometry, one radius, very small SVG (four paths), clean adaptive layers.
- Fits every mask; mono version keeps the full idea (silhouette-only).
- Extends well: petals can become image slots, loaders, collection tiles, empty states; one petal can highlight the
  active source.

## Limitations and risks
- Four-pointed star plus multicolour may recall generic "sparkle" or AI icons and four-colour suite logos; the lens
  petals and cross gap differentiate but the risk is real.
- Not wallpaper-specific by itself (no frame, no image cue); meaning relies on the story.
- Four hues compete a little with colourful wallpapers; palette can be reduced to tints of one hue.
- 16 px loses the hub star.
- Mono layer relies on the 4 unit gap; themed icons at small size will look like four blobs.

## Tools
Hand-written SVG paths generated with a small Python helper (arc maths only), rendered with `rsvg-convert` via
`design/brand/tools/render_candidate.sh`. Sketches: `sketches/pinwheel.svg` (one big corner toward centre, read as a
generic pinwheel) and `sketches/leaves-wide-gap.svg` (precursor with 4 unit chamfered tips).

## Originality statement
Constructed from scratch from rounded-square primitives; no library symbols, no traced or modified existing logos.

## Revision 1 (current symbol.svg)
**Why:** review found v1 too close to the Google Photos four-colour pinwheel and to the generic sparkle/AI star:
four floating petals, 4-fold symmetry, empty centre, four hues.

**New concept:** three tiles of different sizes (a tall one, a large one, a small one) meet at an off-centre T-junction,
like a masonry gallery of three sources. A positive cream hub disc sits on the junction and bites a circular
notch out of all three tiles (hub r = 9, notch r = 11.5, i.e. a 2.5 gap ring). Pieces interlock around the hub instead of
floating; the hub is a solid shape (the one source currently open), not negative space.

**Construction:**
- Safe-zone block x,y in [24,84] (60 x 60). Left tile x 24-52 (28 x 60); right column x 55-84; top-right tile y 24-58,
  bottom-right tile y 61-84. Gaps 3 units. Junction and hub centre (53.5, 59.5), deliberately off the geometric centre.
- Symmetry broken: tile areas are about 1680 / 990 / 670, outer corner radii alternate 18 (top-left, top-right) and 8
  (bottom-left, bottom-right) with 3 units on inner corners, so the silhouette is a leaning, organic Morph-style block,
  not a plain rounded square.
- Notches are circular arcs (r 11.5) from the exact intersections of each tile edge with the hub circle; every other
  curve is a quarter-circle. Four paths, ids `left`, `top`, `bottom`, `hub`.
- Mono layer: same four shapes in black; the gap ring is still a gap, so the hub stays legible.

**Palette (revised, 1 hue family plus neutral):** coral #FF6B5A (left tile), amber #FFC23D (top-right, only second hue),
peach #FF9E80 (bottom-right), cream #F4EFE6 (hub), background gradient #241E38 to #120F1C (flat #1A1627).

**Small sizes:** at 32-48 px the block, the three tiles and the hub dot are clear. At 24 px the hub is a pale dot and
gaps are about 1 px. At 16 px only a coral/amber block with a dot survives; tile separation is lost. Mass is larger and
simpler than v1, so the silhouette holds better than the petals did.

**Risks:** may read as a generic grid/dashboard or "layout" glyph; the left+bottom coral pair can read as a "C"
(intentional, for convergence, but not strong); the cream hub has low contrast on a very light surface (see light.png
with transparent symbol), where the ring gap carries it. Mono depends on 3 unit gaps.

**Originality:** built from scratch with rounded-rectangle and circle-intersection geometry; no library symbols or
tracing.

## Revision 2 - safe-zone fit
The Android safe zone is a circle of 66 dp diameter (radius 33) centred at (54,54), not a 66x66 square. Revision 1's 60x60
block reached radius 39.1 at its corners and would be clipped by circular masks. Fix: the whole four-path geometry
(coordinates, arc radii, gaps, notch, hub) was uniformly scaled by 0.84 about (54,54), so proportions are unchanged.
- New bounds: x,y in [28.8, 79.2] (50.4 x 50.4).
- Max radius from centre (measured on a 2160 px render): 32.85 dp, under the 33 dp limit; the bottom-right corner just
  touches the dashed safe circle in keylines.png.
- Scaled values: gap 2.52, hub r 7.56, notch r 9.66, outer corner radii 15.12 (top-left of left tile, top-right of top
  tile) and 6.72 (bottom corners), inner corners 2.52. Hub centre (53.58, 59.58).
- Cost: gaps are about 0.56 px at 24 px and 0.3 px at 16 px; tile separation is lost at 16 px and weak at 24 px, the block
  and hub dot remain. Same file edits applied to `symbol.svg` and `symbol-mono.svg`; the 60x60 version is superseded
  (the earlier sections' numbers describe it).
