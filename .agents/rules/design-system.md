# Design system rules

Reference: [`docs/design/design-system.md`](../../docs/design/design-system.md),
[`docs/design/brand.md`](../../docs/design/brand.md), [`design/README.md`](../../design/README.md)
(binding contract for the identity, tokens and asset layout).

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
- The identity is approved and final. The only logo master is `design/brand/logos/symbol.svg`:
  never change its geometry, colours or background, never add gradients or shadows to it, and
  never propose a new logo. Functional variants (mono, light, lockups) live next to it in
  `design/brand/logos/`; a new variant must be derived from the master and rendered for review.
- Brand assets come only from `design/`. Use the paths listed in `design/asset-manifest.json`;
  never copy a design asset into `app/` by hand without recording where it came from.
- Colours, type, shape and motion values come from `design/system/tokens/wallhub.tokens.json`
  (canonical). Dart theme code mirrors it (`MorphColorScheme` built from the token roles); when
  the two differ, the JSON wins and the Dart side is fixed. Font: Plus Jakarta Sans only.
- Icons: Fluent System Icons via `fluent_icons_kit` (the set Morph already uses). No second icon
  family. See `design/system/iconography/README.md`.
- After changing anything under `design/`, regenerate with the documented tool
  (`design/tools/README.md`), then run `python3 design/tools/manifest_build.py`.
  `scripts/validation/check_design_assets.py` fails on an outdated manifest, exploration folders
  (`rounds/`, `candidates/`, `archive/`) or absolute local paths.
