# WallHub design tokens

Canonical source: [`wallhub.tokens.json`](wallhub.tokens.json), Design Tokens Community Group format
(`$value`, `$type`, aliases written `{group.token}`). Units: `px` means Android logical pixels (dp).

| File | Role | Edit by hand? |
|---|---|---|
| `wallhub.tokens.json` | The only source of truth | Yes (palette ramps via the tool below) |
| `wallhub.tokens.css` | Flat CSS custom properties (`--wh-*`) for docs, previews and web assets | No, generated |
| `colors-data.json` | Resolved colours used by the sheet renderers | No, generated |
| `colors-overview.png` / `.svg` | Colour sheet | No, generated |
| [`../accessibility/contrast-report.md`](../accessibility/contrast-report.md) | Contrast of every fg/bg pair | No, generated |

## Regenerate and check

```bash
python3 design/tools/tokens_palette.py     # only after changing a palette seed (hue/chroma) in the JSON
python3 design/tools/tokens_build.py       # validate JSON, write CSS + contrast report; exit 1 on a failing required pair
python3 design/tools/tokens_overview.py    # colours-overview.png
python3 design/tools/tokens_typography.py  # design/system/typography/type-scale.png
# CI / pre-commit:
python3 design/tools/tokens_palette.py --check && python3 design/tools/tokens_build.py --check
```

`tokens_build.py` checks: every alias resolves (no cycles), every value matches its `$type`, every `MorphColorScheme` field exists in
`color.light` and `color.dark`, type line heights match their dp values, and every required contrast pair passes. Tools are dependency-free
Python 3 (`rsvg-convert` is needed only for the PNG sheets).

## Anti-divergence rule

1. The JSON is the only place a value is decided. Documents quote it or are generated from it; CSS is generated; the future Dart
   token file (`app/lib/shared/ui/tokens.dart`, see [design-system](../../../docs/design/design-system.md)) must be generated from it or
   verified against it. Never hand-copy a value into Dart, docs or CSS.
2. A check can compare: `tokens_build.py --check` fails when the CSS, report or colour data differ from what the JSON produces. The
   same check for Dart is a unit test that builds the `MorphColorScheme` from the generated constants and compares every field with
   `color.light` / `color.dark` (to be added with the Flutter app).
3. Brand colours (`brand.*`) are immutable: they equal the fills in `design/brand/logos/symbol.svg`. A test may compare them with the SVG.
4. A change to a token that alters a contrast pair is allowed only if `tokens_build.py` still passes.

## Palette method

HCT ramps (CAM16 hue and chroma with CIE L* tone, Material Color Utilities viewing conditions) computed by
[`tokens_hct.py`](../../tools/tokens_hct.py), a dependency-free port: forward CAM16, inverse CAM16, bisection on J to hit the tone, chroma
reduced until the colour is inside sRGB. Check against Material's baseline: seed `#6750A4` gives H299 C47.9 T40; tone 90 at C36 gives
`#E9DDFF` (Material `#EADDFF`), tone 80 `#CFBDFE` (`#CFBCFF`): within one sRGB step. Brand colours round-trip exactly through HCT. The
exact values in Dart come from the framework only for default seeds; WallHub does not use `ColorScheme.fromSeed` (see below), so these
ramps are the shipped values.

| Ramp | Hue | Chroma | Derived from |
|---|---|---|---|
| primary | 297.4 | 60 | violet (H297.4 C65.2 T43.2) and lavender (H297.7 C49.1 T71.5): tone 40 = `#6649BD` close to violet, tone 80 = `#CDBDFF` close to lavender |
| secondary | 265.2 | 28 | azure (H265.2 C58.3 T58.4), chroma reduced to a supporting role |
| tertiary | 175.1 | 40 | mint (H175.1 C53.8 T79.0) |
| neutral | 259.8 | 8 | night (H259.8 C17.5 T9.0) |
| neutralVariant | 259.8 | 13 | night |
| error | 25 | 84 | Material error |
| success / warning / info | 148 / 68 / 232 | 40 / 56 / 40 | semantic, not brand |

## Android splash and launcher tokens

Consumed by the Android build (no hardcoded colours in `android/`): `android.splash.background.light` = `{palette.primary.96}` (#F8F1FF, a calm lavender-tinted tone), `android.splash.background.dark` = `{brand.night}` (#0E1A2B), `android.splash.pivot.light` = `{brand.night}` (#0E1A2B) and `android.splash.pivot.dark` = `{brand.spark}` (#FFFFFF): the hub of the launch fan, drawn straight on the splash window with no icon background ([splash](../../android/splash/splash.md)). Resolve the aliases in the JSON.

## Mapping to Morph Expressive 1.0.0

All paths are in `~/.pub-cache/hosted/pub.dev/morph_expressive-1.0.0/lib/foundations/` (abbreviated `F/`). Line numbers refer to that version.

### Colour: `MorphColorScheme`

- Roles: `F/color/morph_color_scheme.dart:21-69` (constructor) lists every field; `color.light` and `color.dark` define exactly those 44 colour
  fields (`brightness`, `seedColor`, `dynamicSchemeVariant`, `contrastLevel` are metadata, stored in `$extensions.wallhub` of each scheme).
- `MorphColorScheme.fromSeed` (`:82-100`) delegates to `ColorScheme.fromSeed` with a **single** seed and the tonal-spot variant, which
  cannot produce a violet primary, azure secondary and mint tertiary together. WallHub therefore builds the scheme explicitly with the
  const constructor from the generated token values, and sets `seedColor: brand.violet` and `dynamicSchemeVariant: tonalSpot` only as
  metadata (`:314-326`: it lets `MorphThemeData.deriveDarkTemplate` regenerate a counterpart, and does not take part in role resolution).
- Derived roles (`fromColorScheme`, `:107-159`): `emphasis = primary`, `info = tertiary`, `danger = error`, `outlineStrong = outline`,
  `surfaceStrong = alphaBlend(primary @ 6%, surface)` (`:109-112`), `success`/`warning` constants (`:118-119`). WallHub keeps the same
  relationships except: `info` comes from its own cyan-blue ramp (mint as "info" would read as success), `success`/`warning` come from
  tuned ramps, `outlineStrong` is neutral-variant 40/70 (stronger than `outline`). `surfaceStrong` uses the same formula (value written by
  `tokens_palette.py`).
- Role-to-palette tones follow the Material tonal-spot ladder (surface 98/6, containers 100/96/94/92/90 light and 4/10/12/17/22 dark,
  `onSurface` 10/90, `outline` NV 50/60). Dark `onSurface` is neutral 90 (`#E2E2E7`): no pure white text.
- Roles Morph does not have, kept as app-level tokens in `app/lib/shared/ui/tokens.dart` (`color.*.extension`): `successContainer`,
  `warningContainer`, `infoContainer` (+ `on*`), `onImage`, `imageScrim`. They must not be added to `MorphColorScheme`.
- `MorphVariant` (`F/color/morph_variant.dart:27-42`) selects primary / secondary / tertiary / muted / danger roles per component;
  nothing to token. Chips: selected = `secondaryContainer` / `onSecondaryContainer` (`components/chips/styles/morph_chip_theme.dart:185,226-227`),
  unselected outline = `outlineVariant` (`:213`).
- Scrim: `scrim` role and modal opacity 0.32 (`components/search/styles/morph_search_view_theme.dart:41`, `components/cards/styles/morph_card_theme.dart:26`).

### Theme wiring: `MorphThemeData.light()` / `.dark()`

`MorphThemeData.light({seedColor, textTheme, dynamicSchemeVariant, contrastLevel, density})` and `.dark(...)` (`F/theme/morph_theme_data.dart:167-185`,
`:192-211`) only accept a seed. For WallHub use the main constructor with `colorScheme:` (`:131-133`: `colorScheme ?? MorphColorScheme.light()`):

```dart
// illustrative; generated tokens feed WallHubColors.light / dark
final light = MorphThemeData(colorScheme: WallHubColors.light, typography: wallHubTypography, density: MorphDensity.standard);
final dark  = MorphThemeData(colorScheme: WallHubColors.dark,  typography: wallHubTypography, density: MorphDensity.standard);
```

The `typography:` argument is the first source `_resolveTypography` honours (`:131-160`). Density stays `standard` (`F/tokens/morph_density.dart:22-30`).
The Material You dynamic colour host (`F/theme/morph_dynamic_color_host.dart`) must stay off or be user opt-in; brand roles do not follow the wallpaper.

### State: `state.*`

`MorphStateOpacity` (`F/interaction/morph_state_layer.dart:10-30`): hover 0.08, focus 0.10, pressed 0.10, dragged 0.16, disabled content 0.38,
disabled container 0.12; priority dragged > pressed > focus (fill only when rings are off) > hover (`:63-77`). Buttons reuse them
(`components/buttons/res/morph_button_constants.dart:29-39`). There is **no selected opacity** in Morph: selection swaps the container
role, so `state.selected` holds role names. Focus ring: width 2, gap 2, colour `primary` (`F/interaction/morph_focus_ring_theme.dart:10,28`).

### Typography: `MorphTypography` / `MorphTypeScale`

`typography.scale` equals `MorphTypeScaleTokens.variableBaseline` (`F/type/morph_type_style_tokens.dart:320-413`): sizes 57/45/36, 32/28/24,
22/16/14, 16/14/12, 14/12/11 with line heights 64/52/44, 40/36/32, 28/24/20, 24/20/16, 20/16/16, weights 400 (display, headline, titleLarge,
body) and 500 (titleMedium/Small, labels), tracking 0. `typography.emphasizedWeight` equals `variableEmphasized` (`:415-`). Build with
`MorphTypography.material3(mode: MorphTypeScaleMode.variable)` (`F/type/morph_typography.dart:380-397`) then `.apply(fontFamily: 'PlusJakartaSans')`
(`:255-291`, `MorphTypography.apply` `:407`) or `MorphMaterialApp(fontFamily:, typeScaleMode: MorphTypeScaleMode.variable, variableFont:)`
(`F/theme/morph_material_app.dart:66-72`). Plus Jakarta Sans has only a `wght` axis, so pass
`MorphVariableFontConfig(enableOpsz: false, syncWghtToWeight: true, rond: 0, bodyRond: 0)` (`F/type/morph_variable_font_config.dart:19-31`) to avoid
requesting `opsz`/`ROND` axes the font lacks. Details: [typography.md](../../brand/guidelines/typography.md).

### Spacing, shape, elevation, motion

| Token group | Morph source |
|---|---|
| `spacing.0..12` | `MorphDimensions.space0..space48` (`F/tokens/morph_dimensions.dart:10-41`); theme scale `MorphSpacing.regular` 4/8/12/16/24/32 (`F/tokens/morph_spacing.dart:21-28`). `spacing.14/16`, `screenMargin`, `gridGutter` are WallHub additions |
| `shape.none..full` | `MorphShapes` (`F/shape/morph_shapes.dart:13-42`) = `MorphDimensions.radius*` (`morph_dimensions.dart:61-89`): 0, 4, 8, 12, 16, 20, 28, 32, 48, 9999 |
| `shape.roundSet`, `shape.squareSet` | `morph_shapes.dart:88-103` |
| `shape.thumbnail` | WallHub addition: aliases `shape.medium/small/extraSmall` |
| `elevation.level0..5` | `MorphElevation` (`F/tokens/morph_elevation.dart:7-23`): 0, 1, 3, 6, 8, 12 dp |
| `motion.duration.*` | `MorphMotion` (`F/interaction/morph_motion.dart:47-93`, chip `:114-117`, selection `:155-170`) |
| `motion.easing.*` | curves `:98-111`, `:229-244` |
| `motion.spring.*` | `MorphSpring` constants `:180-312`; `MorphSpring.toDescription` `:331-337` |
| reduced motion | `MorphMotion.reduceMotionOf` / `durationOf` (`:14-19`) |
| `component.button.height*` | `MorphButtonSize` heights `components/buttons/enums/morph_button_enums.dart:48` |
| `component.chip.*` | `MorphChipTheme` `components/chips/styles/morph_chip_theme.dart:11-13` |
| `component.dialog/bottomSheet/card` | `morph_dialog_theme.dart:34`, `morph_bottom_sheet_theme.dart:20`, `morph_card_theme.dart:17` |

Tokens Morph does not cover (grid gutter, tile radius, scrim stops, columns per class, breakpoints) live only in the JSON and are exposed to
feature code through `app/lib/shared/ui/tokens.dart`, as required by [design-system](../../../docs/design/design-system.md#token-usage-rules).

## Open points

- Dart code generation from the JSON is not part of this change (no production Dart here); the unit test described in rule 2 is the agreed check.
- `color.amoled` is a documented future variant, validated by the same contrast tool but not wired anywhere.
- A DTCG `spring` type is a WallHub custom type; other consumers (Style Dictionary) need a transform or ignore it.
