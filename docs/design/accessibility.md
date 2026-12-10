# Accessibility

Design requirements; implementation and tests follow [`.agents/rules/flutter.md`](../../.agents/rules/flutter.md)
(Accessibility) and NFR-ACCESSIBILITY in [`docs/product/requirements.md`](../product/requirements.md). Morph Expressive
provides semantics for its components but states that screens must still be tested with a screen reader, keyboard and large
text (its `doc/ACCESSIBILITY.md`).

## Targets

- Every interactive element at least **48x48 dp**, including heart/overflow on tiles (use padded hit area, not a visible
  larger icon) and colour swatches. Spacing between adjacent targets at least 8 dp.
- Visible focus indication for keyboard/d-pad (Morph provides a focus ring).

## Semantics

- Every icon-only control has a label (`MorphIconButton` takes `semanticLabel`/`tooltip`).
- **Tile**: one semantics node, label built from provider metadata: "<title or first tags>, <resolution>, <provider>,
  favourite / not favourite". Custom actions on the node (favourite, add to folder, download) so TalkBack users do not
  need the long-press menu. Tiles with no metadata read "Wallpaper from <provider>, <resolution>".
- Image descriptions come from tags/title where available; never from file names or URLs.
- Chips announce selected state and the filter name ("Sort: most views, selected").
- Loading states announce through `MorphSkeletonGroup.semanticLabel` / progress `semanticsLabel`; list end and error
  footers use live regions so new content and failures are announced once.
- Reading order follows visual order; the grid is a single scroll container announced as "list, N items loaded".
- Page titles: each screen sets a semantic header.

## Text scale

Layouts remain usable at **200%** text scale: no clipped essential text, no overlapping controls; app bar titles ellipsize but
the provider name remains reachable; chips wrap; dialogs scroll. Fixed-height containers for text are forbidden.

## Contrast

WCAG 2.2 AA: 4.5:1 body text, 3:1 large text and essential icons on **app surfaces**. Text/icons over wallpapers always sit
on a scrim (gradient or solid) tuned to meet 4.5:1 against the worst-case image; no dense text over images. Morph colour roles
are the source for UI colours. The final light, dark and AMOLED roles pass every required pair (71 PASS, 0 FAIL,
6 documented exemptions for disabled/decorative elements per theme) in the generated
[contrast report](../../design/system/accessibility/contrast-report.md); the image-scrim opacities in the tokens
(`opacity.imageScrim*`) were sized for white text over a bright image. The logo's mint and lavender are below 3:1 on
white, so the symbol on light backgrounds follows [logo-usage.md](../../design/brand/guidelines/logo-usage.md). Do not rely on colour alone:
selected chips and swatches use check marks, favourited state uses a filled icon plus label.

## Reduced motion

Morph resolves decorative transitions and automatic waves to their final state when the system requests
`disableAnimations` or `reduceMotion`; custom animations in `shared/ui` must read `MediaQuery.disableAnimations`. Under
reduced motion: no container transform (instant cut), no shimmer (static placeholder), no auto-hiding chrome in the viewer
(chrome stays until toggled), no parallax.

## TalkBack flows to test

| Flow | Expected |
|---|---|
| Switch provider | Menu button "Open provider menu"; rows announce name and status; selection announces "<Provider> selected"; focus returns to the feed heading |
| Search and filter | Search bar focus, results announced ("24 results loaded"), chips operable, filters sheet traversal in order, Apply announced |
| Open wallpaper and favourite | Tile actions via custom actions; detail announces title/provider; favourite announces new state |
| Download | Start and completion announced; progress as percentage at intervals (not every tick) |
| Fullscreen | Zoom via accessibility zoom actions (increase/decrease) and double-tap-hold; chrome never auto-hides while a screen reader is active |
| Create folder | Dialog title, field label and validation error announced |
| Error recovery | Footer error is a focusable region with Retry; rate-limit countdown announced at start and when retry is available |

## Other

- Respect system font and display size; honour "remove animations".
- No flashing content; skeleton shimmer is slow and disabled with reduced motion.
- Provider names, licence and attribution text are selectable/readable (copyable) on the detail screen.

## Related

[principles.md](principles.md) · [interactions.md](interactions.md) · [`.agents/checklists/visual-review.md`](../../.agents/checklists/visual-review.md)
