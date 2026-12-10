# C round 2 - v2 "Wallpaper tiles"

**Idea.** Same four-colour pinwheel logic but each petal is a rounded wallpaper tile: a four-sided tile with one fully rounded
outer corner (large radius 21.5) and three small soft corners (radius 2.2). The straight, slightly tapered inner edges make the
negative space a sharper four-point star with a larger centre.

**What changed vs original.** Straight edges instead of lens arcs: tiles hint at wallpapers/screens and the star is crisper
and more geometric (less "leaf", less sparkle-like curvature). Overall silhouette is a rounded square-ish disc.

**Palette.** Same four hues as v1 on `#1A1627`.

**Construction.** Kite polygon per tile: A=(52.5,23.2) rim end, O=(27.6,27.6) outer corner (big fillet), B, inner corner
C=(48.5,48.5); fillets r 2.2/21.5/2.2/2.2. 4 paths, 4 arcs + 4 lines each. Gap tapers from 3 at the rim to about 11 at the
centre. Mono: same paths in `#000`.

**Max radius.** 32.67.

**Strengths.** Most distinct from other petal marks; reads as tiles/gallery; best star sharpness; good at small sizes.

**Risks.** Can read as a window/compass cross or a "four-square" app logo (Windows-like) when small; less organic than the
original. The star is thin at the rim, so on-screen it needs a minimum of about 32 px.
