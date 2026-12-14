# Visual design

The WallHub identity is final (see [`design/README.md`](../../design/README.md) and
[`docs/design/brand-decision-record.md`](../../docs/design/brand-decision-record.md)). This
procedure covers new **derived** assets (a variant, an export size, a marketing graphic, a
product study), not new logos.

1. Read `design/README.md`, `docs/design/principles.md` and the guideline for the asset type in
   `design/brand/guidelines/`.
2. Derive from the masters: the logo from `design/brand/logos/symbol.svg` (read-only), colours
   and type from `design/system/tokens/wallhub.tokens.json`, shapes from `design/brand/graphics/`.
   Never retype the wordmark; use `design/brand/logos/wordmark.svg`.
3. SVG masters are vector only: no embedded raster images, no external references (fonts,
   images, URLs), no live `<text>` in final assets (outline with fontTools), fixed `viewBox`,
   named groups/ids, coordinates rounded to sensible precision.
4. Generate assets with a script in `design/tools/` (stdlib Python or shell, repository-relative
   paths, no absolute paths), never by hand-editing PNGs. Large derived renders go to `build/`
   (gitignored), not into `design/`.
5. Render with `rsvg-convert`, `resvg` or ImageMagick and inspect the images yourself at every
   relevant size, on light and dark, in monochrome, and for icons inside Android adaptive-icon
   masks (108 dp canvas, 66 dp safe circle).
6. Review with [`../checklists/visual-review.md`](../checklists/visual-review.md). Fix technical
   defects without changing the approved direction.
7. Regenerate `design/asset-manifest.json` with `python3 design/tools/manifest_build.py`, and
   run `python3 scripts/validation/check_design_assets.py`.
8. Explorations, if the owner ever requests them, live on a branch or in a scratch directory and
   never in the active tree. Only the owner approves a visual direction.
