# Visual review checklist

For logos/icons:
- [ ] SVG master: vector only, no `<image>`, no external refs, no fonts required, fixed viewBox.
- [ ] Rendered and inspected (not only XML-validated) at 16, 24, 32, 48, 64, 96, 192, 512 px.
- [ ] Works in monochrome and greyscale; recognisable silhouette.
- [ ] Light and dark backgrounds; transparency correct; no accidental clipping.
- [ ] Android adaptive icon: 108 dp canvas, key shape inside 66 dp safe zone; previewed in circle,
      rounded square, squircle and themed (monochrome) icon.
- [ ] Optical balance, margins, consistent stroke/corner logic, clean curves (no stray nodes).
- [ ] Original: not derived from existing logos or icon libraries.
- [ ] Derived assets: the master `design/brand/logos/symbol.svg` is untouched (geometry, HEX, background).
- [ ] Colours, type and radii come from `design/system/tokens/wallhub.tokens.json`.
- [ ] `design/asset-manifest.json` regenerated; `check_design_assets.py` passes.

For UI:
- [ ] Uses Material 3 Expressive components and design tokens; no hard-coded styles.
- [ ] Light, dark, 200% text scale screenshots; contrast AA on surfaces.
- [ ] Touch targets ≥ 48 dp; semantics labels; reduced motion respected.
- [ ] Content (wallpapers) remains the protagonist; no visual clutter.
