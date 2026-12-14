# Localization

WallHub ships **English (`en`, default)** and **Spanish (`es`)** from v0.1.0 (FR-L10N in
[`docs/product/requirements.md`](../product/requirements.md)). Implementation rules are in
[`.agents/rules/android.md`](../../.agents/rules/android.md); app wiring in
[android-app](../architecture/android-app.md#9-localization).

## Setup

- Android string resources, one file per feature: `res/values/strings_<feature>.xml` (English,
  default) and `res/values-es/strings_<feature>.xml`; shared copy in `strings_common.xml`.
- `resources.properties` declares `unqualifiedResLocale=en-US` and the build sets
  `generateLocaleConfig = true`, so the system per-app language picker lists English and Spanish.
- Android lint runs with `abortOnError`; a string missing in `es` (`MissingTranslation`) fails the
  lint gate.
- Every user-visible string is a resource; none are hard-coded in composables. The product name in
  UI copy comes from `@string/app_name` (from `project.toml`).

## Language selection

1. Default: follow the system language (supported match `en` or `es`, fallback `en`).
2. Settings > Language: System default / English / Español (each shown in its own language).
   Choosing one persists the locale in the engine preferences (`Preferences.locale`) and applies it
   with `LocaleController`: `LocaleManager.setApplicationLocales` on Android 13+, an
   activity-recreating context wrapper on Android 10-12 ([android-platform](../architecture/android-platform.md#localecontroller)).
3. Choosing "System default" clears the override.
4. Provider content (tags, titles) is shown as the provider supplies it, **not translated**; UI
   labels for provider capabilities come from string resources keyed by capability id, with a safe
   fallback to the descriptor's English label for unknown future capabilities.

## Strings

- No concatenated sentences; use format arguments (`%1$s`) for variants such as the provider name
  inside a sentence.
- Plurals through `<plurals>` with `zero`/`one`/`other` as the locale needs. Spanish: "1 resultado /
  24 resultados"; every counted noun (results, wallpapers, collections, downloads) is a plural.
- Neutral-phrased Spanish copy where possible; "tu/te" (informal) as register, consistent across
  the app.
- Allow about 40% expansion: no fixed widths for text containers.
- Error messages are mapped from typed error kinds to string resources; raw exception text is never
  shown.

## Formatting

Formatting goes through `shared/formatting` with the active locale passed in (pure Kotlin, covered
by `FormattersTest` in en and es):

| Data | Rule |
|---|---|
| Counts (views, favourites) | `formatCompactCount` ("12.4k"), truncated; full grouped number on detail |
| Resolution | `formatResolution` ("3840 × 2160"), locale-neutral multiplication sign, not translated |
| File size | `formatFileSize`: MB/GB with one decimal and the locale decimal separator ("1,4 MB" in `es`) |
| Dates | `formatDate` ("3 Dec 2026" / "3 dic 2026") |
| Colour names | Localised name table for the swatch palette; hex shown only in the advanced row |

## Right-to-left and other locales

Not planned. The manifest declares `supportsRtl="true"` and directional icons mirror, so RTL can be
added without refactoring.

## Testing

Compose UI tests should cover the main screens in both locales; a screenshot set in `es` at 200% text scale
is part of visual review.

## Related

[accessibility.md](accessibility.md) · [screen-inventory.md](screen-inventory.md)
