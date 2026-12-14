# Design system rules

Reference: [`docs/design/android-design-system.md`](../../docs/design/android-design-system.md),
[`docs/libraries/fluent-icons.md`](../../docs/libraries/fluent-icons.md),
[`docs/libraries/motion.md`](../../docs/libraries/motion.md),
[`docs/design/brand.md`](../../docs/design/brand.md), [`design/README.md`](../../design/README.md)
(binding contract for the identity, tokens and asset layout).

- Build UI with **Material 3 Expressive** (`androidx.compose.material3`, `MaterialExpressiveTheme`,
  `MotionScheme.expressive()`). Before writing a custom composable, check the Material 3 and
  `shared/components` APIs. Do not invent component names. Experimental-API opt-ins stay contained
  in the theme and the few components that need them.
- Colour, shape, spacing and size values are **tokens from the approved Figma variables**, mirrored
  in `app/theme` (`AppColors`, `AppShapes`, `Dimens`) and cross-checked by a unit test against the
  Figma export. No hard-coded colours, radii, durations, spacing or text styles in feature code:
  read `MaterialTheme`, `AppTheme.colors`, `Dimens`, `Radii`. When Figma and code differ, Figma wins
  and the code is fixed.
- **Typography:** Google Sans Flex (variable, SIL OFL) for display, headline and title; system
  Roboto for body and label, through `AppTypography`.
- **Icons:** Fluent System Icons only, through the Fluent Icons library
  (`io.github.bruno0416:fluent-icons`, submodule `external/fluent-icons-compose`) and the semantic
  `AppIcons` (`AppIcons.Favourite.resolve(selected)`). Screens use the `AppIcons` names, never
  Fluent glyph names; no second icon family; a missing glyph is added in the library repository
  with its generator, then the submodule is updated.
  **Filled-first in tonal containers** (owner decision, v0.4.0): leading icons of Settings rows
  and equivalent list items drawn inside a tonal circle use `.filled`, so the glyph weight matches
  its container. The navigation drawer is filled-first too (owner decision, v0.6.0): its library
  and application rows and the provider settings button draw `.filled`, applied by the drawer's
  shared row (`DrawerRow` takes an `IconPair`). Empty and error states are filled-first too (owner
  decision, v0.7.0): `StateArtwork` draws the `.filled` glyph on a Material 3 Expressive shape
  (`MaterialShapes`, one `StateArt` variant per context). Elsewhere icons are line (`regular`):
  app-bar and navigation actions, chevrons and inline text actions. State toggles and selected destinations keep
  `resolve(selected)` (filled when on or selected).
- **Motion:** only through the motion library (`io.github.bruno0416:motion`, submodule
  `external/expressive-motion-compose`) (`pressFeedback`, `heroElement`, `popOnChange`,
  `MotionNavigation`…). No call site hard-codes a duration or spring. Animations are interruptible
  and honour reduced motion.
- **Device colours** (Material You) only on API 31+ and only when the user turns the setting on;
  the switch is hidden on API 29-30. Status colours and image-overlay colours stay fixed.
- **Never tint brand assets.** The logo, wordmark, launcher icon and splash are never recoloured by
  the theme or by dynamic colour.
- Wallpapers are the protagonists: UI colour must not compete with content. Brand colour is not a
  colour extracted from a wallpaper.
- Avoid: cards around everything, heavy borders, glassmorphism, gratuitous gradients, tiny
  buttons, dense text overlaid on images.
- Missing components go in `shared/components` built on the tokens; record notable gaps in
  `docs/design/android-design-system.md`.
- Visual changes need rendered evidence (screenshots, light + dark, and at large text scale)
  attached to the PR. Follow [`checklists/visual-review.md`](../checklists/visual-review.md).
- The identity is approved and final. The only logo master is `design/brand/logos/symbol.svg`:
  never change its geometry, colours or background, never add gradients or shadows to it, and
  never propose a new logo. Functional variants live next to it in `design/brand/logos/`; a new
  variant must be derived from the master and rendered for review.
- Brand assets come only from `design/`. Use the paths listed in `design/asset-manifest.json`;
  never copy a design asset into `android/` by hand without recording where it came from.
- After changing anything under `design/`, regenerate with the documented tool
  (`design/tools/README.md`), then run `python3 design/tools/manifest_build.py`.
  `scripts/validation/check_design_assets.py` fails on an outdated manifest, exploration folders
  (`rounds/`, `candidates/`, `archive/`) or absolute local paths.
