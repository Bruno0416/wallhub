# WallHub typography

Source of values: `typography.*` in [`design/system/tokens/wallhub.tokens.json`](../../system/tokens/wallhub.tokens.json). Specimen rendered with the real font:
[`type-scale.png`](../../system/typography/type-scale.png).

![Type scale](../../system/typography/type-scale.png)

## Family and licence

- **Plus Jakarta Sans**, one family for the whole product (binding, [design/README.md](../../README.md)). No second family; documentation
  monospace uses the platform default.
- Files: [`system/typography/fonts/PlusJakartaSans[wght].ttf`](../../system/typography/fonts/) (roman) and `PlusJakartaSans-Italic[wght].ttf`.
  Variable, `wght` axis 200-800 (the only axis).
- Licence: SIL Open Font License 1.1, [`OFL.txt`](../../system/typography/fonts/OFL.txt). Bundling in the APK, embedding and logo outlines are allowed;
  the font may not be sold on its own and the licence text must ship with the app (include `OFL.txt` in the app's licence page).
- Spanish and English glyph coverage: the specimen renders `áéíóúñü ¿¡ ÁÉÍÓÚÑÜ « » × · … – —` and digits without fallback.

## Weights used

| Weight | Use |
|---|---|
| 400 Regular | display, headline, titleLarge, body |
| 500 Medium | titleMedium/Small, labels, emphasized body |
| 700 Bold | emphasized titles and labels (selected tab, strong button label) |

Other weights (200-300, 600, 800) exist in the file but are not used by the UI. 800 is used in the wordmark and marketing only.

## Scale

Equal to Morph's `variableBaseline` (zero tracking, `morph_type_style_tokens.dart:320-413`); sizes in dp, tracking 0, `leadingDistribution: even`.

| Role | Size | Weight | Line height | Tracking | Usage in WallHub |
|---|---|---|---|---|---|
| displayLarge | 57 | 400 | 64 | 0 | Reserved (hero numerals in empty states) |
| displayMedium | 45 | 400 | 52 | 0 | Reserved |
| displaySmall | 36 | 400 | 44 | 0 | Onboarding and empty-state headline |
| headlineLarge | 32 | 400 | 40 | 0 | Large screen titles on expanded layouts |
| headlineMedium | 28 | 400 | 36 | 0 | Screen titles, large app bar |
| headlineSmall | 24 | 400 | 32 | 0 | Section headers, dialog titles |
| titleLarge | 22 | 400 | 28 | 0 | App bar title, wallpaper detail title |
| titleMedium | 16 | 500 | 24 | 0 | List titles, provider names |
| titleSmall | 14 | 500 | 20 | 0 | Subheaders, tab labels |
| bodyLarge | 16 | 400 | 24 | 0 | Reading text, descriptions, attribution |
| bodyMedium | 14 | 400 | 20 | 0 | Default body, supporting text |
| bodySmall | 12 | 400 | 16 | 0 | Metadata (resolution, size), captions |
| labelLarge | 14 | 500 | 20 | 0 | Buttons, chips |
| labelMedium | 12 | 500 | 16 | 0 | Navigation labels, small chips |
| labelSmall | 11 | 500 | 16 | 0 | Provider badge, overline; smallest allowed size |

Emphasized scale (`typography.emphasizedWeight`, `variableEmphasized`): same sizes; headline/display/titleLarge/body 500, titleMedium/Small and
labels 700. Use it for the selected state and one-off emphasis, not for whole paragraphs.

Why zero tracking: the M3 static scale adds positive tracking to body and label roles to compensate for static fonts; Jakarta Sans is already
open and wide, so the variable-font token set (all zero) is the correct baseline. If large display text looks loose in real screenshots, tighten
`displayLarge`/`displayMedium` by up to -0.5 dp in the JSON, not in code.

## Samples

| Role | Español | English |
|---|---|---|
| headlineSmall | Descargas recientes | Recent downloads |
| titleMedium | Wallhaven · 3840 × 2160 | Wallhaven · 3840 × 2160 |
| bodyLarge | Guarda tus favoritos en carpetas y descárgalos cuando quieras. | Keep your favourites in folders and download them whenever you like. |
| labelLarge | Descargar | Download |
| bodySmall | Foto de Ana López · Licencia CC0 · 4,2 MB | Photo by Ana López · CC0 · 4.2 MB |

## Accessibility and scaling

- Text follows the system font scale up to **200%** (`typography.textScale.supportedMax`); the app does not clamp `TextScaler` below 2.0.
- Nothing that holds text has a fixed height; chips wrap above 150% (`typography.textScale.chipsWrapAbove`), dialogs and sheets scroll,
  app bar titles ellipsize but the provider name stays reachable. See the 200% specimen at the foot of `type-scale.png`.
- Spanish strings run roughly 25-40% longer than English; test every screen with Spanish at 200%.
- Minimum size 11 dp (labelSmall) and only for non-essential overline text; essential information is 12 dp or larger.
- Line height is never below 1.33 for body text. Contrast of every text role on every surface is in the
  [contrast report](../../system/accessibility/contrast-report.md).
- Text colour is a theme role (`onSurface`, `onSurfaceVariant`, `onPrimary`...), never a hard-coded colour; dark theme text is neutral 90, not white.

## Flutter integration plan (v0.1.0)

1. **Bundle the variable TTF**; no runtime download. `google_fonts` fetching at runtime is **not allowed** (no network for fonts, privacy,
   offline-first; also keeps the app auditable). Do not add the `google_fonts` package.
2. `app/pubspec.yaml` (illustrative, to be done by the Flutter engineer):

   ```yaml
   flutter:
     fonts:
       - family: PlusJakartaSans
         fonts:
           - asset: assets/fonts/PlusJakartaSans[wght].ttf
           - asset: assets/fonts/PlusJakartaSans-Italic[wght].ttf
             style: italic
   ```

   Copy the files (and `OFL.txt` for the licence screen) from `design/system/typography/fonts/` through the asset pipeline; the design folder
   stays the source.
3. Typography built from Morph: `MorphTypography.material3(mode: MorphTypeScaleMode.variable)` then `.apply(fontFamily: 'PlusJakartaSans')`
   (`morph_typography.dart:380-397`, `:407`), or `MorphMaterialApp(fontFamily: 'PlusJakartaSans', typeScaleMode: MorphTypeScaleMode.variable,
   variableFont: ...)` (`morph_material_app.dart:66-72`).
4. Variable axis: pass `MorphVariableFontConfig(enableOpsz: false, syncWghtToWeight: true, rond: 0, bodyRond: 0)`
   (`morph_variable_font_config.dart:19-31`) so each role's `fontWeight` sets `wght` and no `opsz`/`ROND` axes are requested. To verify in the
   Flutter spike: the weights render distinctly (400/500/700) on a release build and the italic file is not needed (italic is unused; drop it
   from the bundle if italics are never used, saves 179 KB).
5. Both `fontFamily` and `typeface` are set once at the theme level; feature code only reads roles from the theme (no `TextStyle(fontFamily:)`).
6. Golden tests at text scale 1.0 and 2.0 in English and Spanish (see [accessibility](../../system/accessibility/README.md)).
