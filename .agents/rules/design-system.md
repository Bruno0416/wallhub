# Design system rules

Reference: [`docs/design/design-system.md`](../../docs/design/design-system.md),
[`docs/design/brand.md`](../../docs/design/brand.md).

- Build UI with `morph_expressive` components and theme. Before writing a custom widget, check the
  package's public API (its `lib/` exports and example app). Do not invent component names.
- If Morph Expressive lacks a needed component, build it in `app/lib/shared/ui/` on top of its
  tokens (colour, shape, motion, typography) and record the gap in
  `docs/design/design-system.md` so it can be upstreamed. Never fork or patch the package inside
  this repository.
- No hard-coded colours, radii, durations or text styles in feature code; use theme/tokens.
- Wallpapers are the protagonists: UI colour must not compete with content. Brand colour ≠
  colours extracted from wallpapers.
- Avoid: cards around everything, heavy borders, glassmorphism everywhere, gratuitous gradients,
  tiny buttons, dense text overlaid on images.
- Visual changes need rendered evidence (screenshots/goldens light + dark, and at large text
  scale) attached to the PR. Follow [`checklists/visual-review.md`](../checklists/visual-review.md).
- Brand assets come only from `design/brand/final/` once approved. Never alter the approved logo.
