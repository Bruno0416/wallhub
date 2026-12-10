# WallHub accessibility foundations

Target: **WCAG 2.2 level AA** for every screen. Product-level requirements and TalkBack flows are in
[`docs/design/accessibility.md`](../../../docs/design/accessibility.md); this file records what the design tokens guarantee and what
screens must still verify. Contrast evidence is generated: [`contrast-report.md`](contrast-report.md).

## What the tokens guarantee

| Criterion | WCAG | Token-level guarantee | Evidence |
|---|---|---|---|
| Text contrast | 1.4.3 (4.5:1, large 3:1) | Every text role on every surface it is used on, light and dark (and the future AMOLED variant) | contrast-report: "Normal text", "Dialogs, menus, sheets", "State layers" |
| Non-text contrast | 1.4.11 (3:1) | Control borders (`outline`, `outlineStrong`), focus ring and selected controls (`primary`), icons | "Controls and graphics" |
| Text over images | 1.4.3 | `onImage` on a black scrim gradient with `opacity.imageScrim*` | "Text and icons on wallpapers" |
| Use of colour | 1.4.1 | Selected chip/tile/swatch = container + check icon; favourite = filled icon + label; error = icon + text | [brand-colors.md](../../brand/guidelines/brand-colors.md) |
| Focus visible | 2.4.7, 2.4.11 | Focus ring 2 dp, gap 2 dp, colour `primary`, 3:1 against surface and container | `state.focusRing`, "Controls and graphics" |
| Target size | 2.5.8 (24 px min), AAA 2.5.5 (44) | WallHub minimum **48 x 48 dp** (`spacing.touchTarget`), 8 dp between targets | below |

## Touch targets

- Minimum interactive size 48 x 48 dp, including icon buttons, heart/overflow on tiles, colour swatches, chips (visual height 32, hit
  area 48: `component.chip.hitHeight`) and `MorphButton` xs/sm (32/40 dp visual, padded to 48). Visible size does not grow; the hit area does.
- At least 8 dp (`spacing.touchTargetGap`) between adjacent targets. The Dense grid has a 2 dp gutter between **tiles**, which is allowed because each
  tile is one large target (well above 48 dp); controls inside a tile (heart, badge) are padded and never overlap the neighbour tile.
- Drag handles and sliders: thumb at least 48 dp tall hit area; provide a non-drag alternative (buttons or text field) for tolerance and
  similar sliders (WCAG 2.5.7).

## Text scaling

- Support system font scale up to **200%**; no clamping of `TextScaler` below 2.0. Nothing holding text has a fixed height; chips wrap
  above 150%; dialogs, sheets and the filter panel scroll.
- Test every screen at 1.0 and 2.0, in Spanish and English; Spanish is the stress case (25-40% longer).
- Icons next to text scale with the text only when they carry meaning; touch targets never shrink.
- Details and specimen: [typography.md](../../brand/guidelines/typography.md).

## Reduced motion

- Honour the system "remove animations" and `MediaQuery.disableAnimations`. Morph resolves its own transitions to the final state through
  `MorphMotion.reduceMotionOf` / `durationOf` (`morph_motion.dart:13-19`); custom code in `shared/ui` must call the same helpers.
- Under reduced motion: no container transform (cut), no shimmer on skeletons (static), no spring overshoot, no auto-hiding chrome in the
  viewer, no parallax, no looping motion.
- Never use `motion.easing.spatial` (overshoot) on opacity or colour; use `enter`/`standard` or the `effects*` springs
  (`morph_motion.dart:97-111`). Nothing flashes more than 3 times per second.

## Colour independence

- State is never carried by colour alone: selected (check icon + container), favourite (filled icon), downloading (progress + label),
  error (icon + text), provider (name or short mark on every library item).
- Provider colour swatches (search by colour) have an accessible colour name and show a check when selected.
- Disabled is exempt from contrast by definition but is also communicated by semantics (`enabled: false`), not only by 0.38 opacity.
- Both themes share one layout and hierarchy; dark mode is not a separate information design.

## TalkBack notes

Complete flows are in [`docs/design/accessibility.md`](../../../docs/design/accessibility.md#talkback-flows-to-test). Design-system level notes:

- Every icon-only control has a semantic label and tooltip. Every tile is one semantics node with custom actions (favourite, add to
  folder, download); decorative scrims, badges backdrops and gradients are excluded from semantics.
- Chips announce name, state and (for filters) group: "Sort: most views, selected".
- Headers use semantic header flags; the active provider name is part of the screen heading.
- Colour swatches expose "name, selected / not selected"; wallpapers expose title/tags and provider, never file names.
- Progress: announce start, completion and percentage at intervals, not every tick. Errors are live regions with a Retry action.
- The viewer never auto-hides chrome while a screen reader is active; zoom works through accessibility zoom actions.
- Verify on a physical device with TalkBack and with Switch Access; emulator output is not enough.

## Verification checklist per UI change

1. `python3 design/tools/tokens_build.py` passes (no FAIL).
2. Light and dark screenshots plus 200% text scale in English and Spanish attached to the PR
   ([visual-review](../../../.agents/checklists/visual-review.md)).
3. TalkBack pass for new interactive elements; 48 dp targets measured with the layout inspector.
4. Text over wallpapers checked on a bright and a dark sample image.

## Known limits

- The contrast tool uses WCAG 2.x luminance ratios (the AA requirement). APCA is not used; it may be added as an advisory column later.
- Contrast against real wallpapers cannot be proven statically; the scrim tokens are sized for the worst cases (white, light grey, saturated
  yellow) and final confirmation is by screenshot review.
