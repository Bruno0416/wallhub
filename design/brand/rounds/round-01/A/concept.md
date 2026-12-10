# Candidate A: "Two Panels" (abstract W)

## Concept
A W is built from two overlapping "V" panels, like two wallpapers laid over each other. Where they cross, a third colour is revealed: discovery, layering, personalization. Each V is a pink or amber panel; the overlap diamond (teal) is the "fold that reveals colour". The central crossing also replaces the usual W middle apex with an X-like weave, so the silhouette is not a plain zig-zag. Wallpapers stay the protagonists: flat, simple colour, no imagery clichés.

## Construction and proportions
- Each V is one 7-vertex polygon: arm width 13 (before scale), outer top width 49, cap height 56, valley at 54% of height, horizontal flat cuts at top and bottom (cap lines at y 26/82).
- Arm slope about 17 units horizontal over 56 vertical (about 17 degrees from vertical); both Vs share identical angles.
- Second V is offset 18 units right of the first (about 37% of V width), which produces a rhombus overlap with vertices at the exact line intersections (computed, not eyeballed).
- Uniformly scaled 0.94 around the centre: the mark occupies x 22.5-85.5 (63 wide), y 27.7-80.3 (52.6 tall), inside the 66x66 safe zone (21-87), optically centred.
- Curve logic: all outer corners rounded with r about 2 (quadratic corners); valleys r about 5 for a soft U-tip so slits do not clog at small size; overlap diamond kept sharp so it seals against edges.
- Mono: one path, fill-rule evenodd, so overlap becomes a diamond cut-out (XOR); same silhouette.

## Provisional palette
- #1B1340 deep indigo, background
- #FF5C8A coral pink, left panel
- #FFC857 amber, right panel
- #3DD9C4 teal, revealed overlap
(Flat colours only, no gradients.)

## Small-size behaviour
At 24-48 px the broad W silhouette with the two colour panels and the teal diamond survives. At 16 px the valleys close and the colour split reads as a coloured W blob; the teal diamond becomes a few pixels. Mono at small size keeps the W; the XOR diamond is the fine detail lost first.

## Strengths
Ownable crossing-panel silhouette; colour story is part of the construction; wide, chunky shapes; works under circle/squircle masks; extends to wordmark and layered empty-state illustrations (panels sliding over each other).

## Limitations and risks
- Wide letterform with heavy side arms; the central crossing can read as a "VV" or overlapping double V by some viewers.
- Mono XOR hole is subtle at 16-24 px.
- Pink/amber/teal is lively, may compete with wallpaper thumbnails; palette is provisional.
- Overlap diamond has hairline-sharp tips that need care in Android vector conversion.

## Tools
Geometry computed with a small Python script (line intersections, corner rounding); SVG hand-structured; previews via render_candidate.sh (rsvg-convert + ImageMagick).

## Originality
Built from scratch from two parametric V polygons and their computed overlap; no typeface outlines, no tracing, no icon library, no existing logo referenced.

## Revision 1 — safe-zone fit
The safe zone is a 66 dp circle centred at (54,54), not a square. The first version reached radius about 40 dp at the panel top corners and was clipped by circle masks. The whole mark was rescaled about (54,54) (overall scale factor 0.75 instead of 0.94; proportions, angles, gaps and corner radii ratios unchanged; symbol.svg and symbol-mono.svg regenerated identically). New bounds: x 29.5-78.5 (49 wide), y 33-75 (42 tall). Measured maximum radius from centre: 31.1 dp (limit 33), checked on keylines.png, android-preview.png and small-sizes.png. Note: the "x,y within 21-87" statement and the 63-unit width above refer to the first version; the mark is now 49 wide, still at the 48 dp minimum, so small-size legibility is slightly reduced (the 16 px valleys and teal diamond are the first to go).
