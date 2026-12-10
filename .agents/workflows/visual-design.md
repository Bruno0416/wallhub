# Visual design

1. Start from `design/brand/brief.md` and `docs/design/principles.md`.
2. Work in your own directory (e.g. `design/brand/rounds/round-NN/<candidate>/`). Do not read
   other candidates' work during an independent exploration round.
3. Masters are hand-built vector SVG: no embedded raster images, no external references
   (fonts, images, URLs), no icons copied from libraries, no traced logos. Use a fixed `viewBox`,
   named groups/ids, and round coordinates to sensible precision.
4. Render with the available renderers (`rsvg-convert`, `resvg`, ImageMagick) and inspect the
   output images yourself at all test sizes (16–512 px), on light and dark, in monochrome, and
   inside Android adaptive-icon masks (circle, rounded square, squircle; 108 dp canvas,
   66 dp safe zone).
5. Deliver per `design/brand/brief.md` §Deliverables, with a `concept.md` (concept, construction,
   proportions, palette, strengths, limitations).
6. Review with [`../checklists/visual-review.md`](../checklists/visual-review.md). Fix technical
   defects without changing the creative direction.
7. Never mark a logo as approved; only the owner approves. Keep all rounds.
