# Design system

How WallHub's visual system is built and where each part lives. The implementation reference is
[android-design-system](android-design-system.md) (theme, tokens, typography, shared components);
usage rules are in [`.agents/rules/design-system.md`](../../.agents/rules/design-system.md).
The Flutter-era design system (Morph Expressive) was replaced in v0.1.0 development by Material 3
Expressive in Jetpack Compose ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md));
its lookup page is kept as history in [morph-usage.md](morph-usage.md).

## Layers

| Layer | What | Where |
|---|---|---|
| Brand identity | Logo (immutable master), palette, wordmark, launcher icon, splash, marketing graphics | [`design/`](../../design/README.md), [brand](brand.md) |
| Design tokens | Colour roles, shapes, spacing, sizes, motion values: approved Figma variables, cross-checked against `design/system/tokens/wallhub.tokens.json` | [android-design-system](android-design-system.md#token-mapping-figma-variables-to-compose) |
| Theme | `AppTheme` over `MaterialExpressiveTheme` with `MotionScheme.expressive()`, `AppColors`, `AppTypography`, `AppShapes`, `Dimens`; Material You on API 31+ | `android/app/.../app/theme` |
| Typography | Google Sans Flex (display, headline, title) and system Roboto (body, label) | [android-design-system](android-design-system.md#typography) |
| Icons | Fluent System Icons as `ImageVector`s, used through semantic `AppIcons` (regular and filled pairs) | [fluent-icons](../libraries/fluent-icons.md), `app/theme/AppIcons.kt` |
| Motion | Presets, heroes, press feedback, reduced-motion handling | [motion](../libraries/motion.md) |
| Components | Generic composables: tiles, grouped lists, sheets, empty/error states, loading indicator | `android/app/.../shared/components` |

## Rules in short

- Components are Material 3 (Expressive) or `shared/components`; do not invent names that are not in
  the Material API or the shared package.
- No hard-coded colours, radii, durations, spacing or text styles in feature code; read the theme
  and the `Dimens`/`Radii` tokens. When Figma and code differ, Figma wins and code is fixed.
- Brand assets are never tinted or recoloured, including under dynamic (device) colours.
- Generic components never import provider code or switch on provider ids.
- Visual changes need light, dark and large-text evidence
  ([visual-review checklist](../../.agents/checklists/visual-review.md)).

## Token usage rules

No hard-coded colours, radii, durations, spacing or text styles in feature code: read them from
`MaterialTheme`, `AppTheme.colors`, `Dimens`, `Radii` and the motion library. The canonical values
are the approved Figma variables; `design/system/tokens/wallhub.tokens.json` (DTCG) is the
brand-level cross-check (see [`design/system/tokens/README.md`](../../design/system/tokens/README.md)),
and the mapping from Figma variables to Compose is in
[android-design-system](android-design-system.md#token-mapping-figma-variables-to-compose). Values
Material tokens do not express (grid gutter, tile radius, scrim opacity) are defined once in
`Dimens` / `Radii`.

## Gaps and upstream candidates

Components Material 3 does not provide are built in `shared/components` on the tokens (wallpaper
tile, grouped list, state views) or in their feature (the colour wheel in `features/colors`). The
list of shared components and their behaviour is in
[android-design-system](android-design-system.md#shared-components-sharedcomponents); notable gaps
are recorded there as they appear.

## Verification

`ThemeTokensTest` compares every colour and dimension with the Figma export
(`android/app/src/test/resources/design/figma-variables.json`); `check_design_assets.py` validates
the design asset manifest. Visual review follows
[visual-review](../../.agents/checklists/visual-review.md).

## Related

[principles.md](principles.md) · [brand.md](brand.md) · [responsive-layout.md](responsive-layout.md)
