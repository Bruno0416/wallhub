# WallHub logo brief (round 1)

Brief for five independent designers. Each designer receives this brief plus one assigned creative direction
(delivered separately). Designers work alone and do not see each other's work. Context in the repository:
[brand status](../../docs/design/brand.md), [design principles](../../docs/design/principles.md),
[design system](../../docs/design/design-system.md).

## 1. Product summary

**WallHub** is a private Android app to discover, search, organize and download wallpapers from several independent
sources (Wallhaven first). The user explores one source at a time, saves favourites, builds collections and downloads
images. Everything is local to the device: no account, no cloud, no ads. The interface is built with **Morph
Expressive**, a Material 3 Expressive design system (spring motion, organic shapes, bold colour roles). In the app,
wallpapers are the protagonists, so the identity must be confident but must not compete with imagery.

Name: **WallHub** (one word, capital W and H in prose; the logo may stylize it).

## 2. What the mark must convey

Personalization, discovery, creativity, expressiveness, visual quality, elegance, modernity, simplicity, variety, and an
**own identity** that does not resemble existing wallpaper, gallery, photo or image-sharing brands.

It must **not** read as a generic picture frame, mountain-and-sun photo glyph, or a pure letter "W" in a circle unless
the execution is genuinely distinctive. Avoid literal clichés unless transformed.

## 3. Platform context

- Android launcher icon in Material 3 style, as an **adaptive icon**. Verified against the official guide
  (<https://developer.android.com/develop/ui/views/launch/icon_design_adaptive>, consulted 2026-12-10):
  - Two layers (foreground and background), vector preferred, each sized **108 x 108 dp**.
  - The outer **18 dp on every side** is reserved for masking and visual effects; the **inner 66 x 66 dp safe zone** is
    never clipped by the device mask. A logo should be at least 48 x 48 dp and **must not exceed 66 x 66 dp**.
  - Layers must have clean edges: no masks or drop shadows around the outline baked into the layer.
  - To support user theming provide a **single monochrome layer** (themed icon); the system tints it.
  - Different devices apply different masks (circle, squircle, rounded square and others), so the design must survive all.
- The in-app and documentation logo (symbol, optionally with wordmark) uses the same symbol.
- Morph Expressive favours soft, organic geometry and strong colour contrast; the logo should feel at home there without
  copying Morph's own marks.

## 4. Technical constraints

- **Hand-built vector SVG master.** Draw with paths, circles, rectangles, polygons, gradients (optional), clip paths.
- No embedded raster images (`<image>`), no external references (`href` to files/URLs, external CSS, `@import`),
  no web fonts or text elements relying on installed fonts (convert any lettering to outlines yourself), no scripts,
  no filters that do not survive Android vector conversion (blur, drop shadow, mix-blend-mode).
- No icon-library symbols or traced stock marks; no copying or lightly modifying existing logos. State in `concept.md`
  how the geometry was constructed.
- Gradients are optional; if used, they must have a flat-colour fallback and the monochrome version must not depend on them.
- You may propose your **own provisional palette**. It is not binding: the final palette is defined only after the owner
  approves a logo.
- Keep file sizes small, coordinates readable, grouped and named (`id` attributes) layers: `background`, `foreground`, `mono`.
- SVG `viewBox="0 0 108 108"` for the adaptive-icon masters (1 unit = 1 dp); a separate `viewBox` is allowed for the
  standalone symbol if documented.

## 5. Deliverables per candidate

Folder name is assigned by the orchestrator. Provide:

| File | Content |
|---|---|
| `symbol.svg` | Full-colour master, 108 x 108 viewBox, background + foreground layers separable by group id |
| `symbol-mono.svg` | Single-colour themed-icon layer (monochrome, transparent background, inside the 66 dp safe zone) |
| `preview.png` | Symbol only, transparent background, high resolution (at least 2048 px) |
| `light.png` | Symbol on a light neutral surface |
| `dark.png` | Symbol on a dark neutral surface |
| `android-preview.png` | Sheet showing the adaptive icon under masks: circle, rounded square, squircle, and themed monochrome (tinted on at least two wallpaper-like backgrounds) |
| `small-sizes.png` | Contact sheet of the symbol at 16, 24, 32, 48, 64, 96, 192, 512 px |
| `concept.md` | Concept (what it means and why), construction and proportions (grid, angles, ratios, curve logic), provisional palette (hex values and roles), strengths, limitations and known risks |

PNG files are rendered from the SVG; state the tool used. Do not deliver files with different geometry than the SVG master.

## 6. Test matrix

Sizes: **16, 24, 32, 48, 64, 96, 192, 512** px (square render of the full icon and of the symbol alone). At 16 and 24 px the
symbol must remain identifiable by silhouette; note what is lost.

Masks (applied to the 108 dp canvas; the mark must stay inside the 66 dp safe zone):

1. Circle
2. Rounded square
3. Squircle
4. Themed monochrome (tinted single colour on light and dark backgrounds)

Also check: grayscale rendering, high contrast, on a busy wallpaper-like background, and next to two or three common
Android launcher icons for distinctiveness.

## 7. Evaluation criteria

The owner and reviewers score each candidate out of 100.

| Criterion | Points | What is judged |
|---|---|---|
| Originality | 20 | Distinct from existing marks and from the other candidates; not a cliché |
| Recognition | 20 | Memorable silhouette, readable at small size, conveys the product ideas of section 2 |
| Android icon | 20 | Adaptive layers correct, safe zone respected, works under all masks and as themed icon |
| Geometric and optical quality | 15 | Construction logic, optical balance, curve quality, consistent stroke/shape language, clean SVG |
| Product affinity | 10 | Fit with Material 3 Expressive / Morph, wallpapers as protagonists, personality |
| Scalability and monochrome | 10 | Holds from 16 to 512 px and in one colour without losing the idea |
| Brand evolution | 5 | Potential to extend to wordmark, empty-state illustrations and a palette |

Disqualifiers: embedded raster, external references, fonts required to render, copied or traced existing logo, symbol
exceeding the 66 dp safe zone in the adaptive version.

## 8. Process and handover

1. Read this brief and the assigned direction. Do not look at other candidates.
2. Explore, then pick one concept and refine it; do not hand in a collection of alternatives (one candidate per designer).
3. Produce the deliverables and verify them against the test matrix.
4. Final approval belongs to the owner. Approved assets are moved to `design/brand/final/` and then frozen; palette,
   typography and iconography are defined afterwards ([brand](../../docs/design/brand.md)).

## Related

[docs/design/brand.md](../../docs/design/brand.md) · [`.agents/workflows/visual-design.md`](../../.agents/workflows/visual-design.md)
