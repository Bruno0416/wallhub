# Localization

WallHub ships **English (`en`, template)** and **Spanish (`es`)** from v0.1.0 (FR-L10N in
[`docs/product/requirements.md`](../product/requirements.md)). Implementation rules are in
[`.agents/rules/flutter.md`](../../.agents/rules/flutter.md); app wiring in
[flutter-application](../architecture/flutter-application.md#localization).

## Setup

- `flutter_localizations` + `gen-l10n`; ARB files `app/lib/l10n/app_en.arb` (template) and `app_es.arb`.
- `supportedLocales`: `en`, `es`. `MaterialApp.router` receives `AppLocalizations.localizationsDelegates`.
- CI runs `flutter gen-l10n` with the untranslated-messages check as an error; a missing key in `es` fails the build.
- Every ARB message has a `description` for translators and typed placeholders.

## Language selection

1. Default: follow the system locale list (first supported match; fallback `en`).
2. Settings > Language: System default / English / Español (each shown in its own language). Choosing one persists
   a locale override in preferences (Rust preferences store through the bridge) and applies immediately with no restart.
3. Choosing "System default" clears the override.
4. Provider content (tags, titles) is shown as the provider supplies it, **not translated**; UI labels for provider
   capabilities come from ARB keys keyed by capability id, with a safe fallback to the descriptor's English label for
   unknown future capabilities.

## Strings

- No concatenated sentences; use ICU placeholders and `select` for variants (for example provider name inside a sentence).
- Plurals through ICU `plural` with `=0`, `one`, `other` (and `many` for locales that need it). Spanish: "1 resultado /
  24 resultados"; ensure `{count, plural, ...}` for every counted noun (results, wallpapers, folders, downloads).
- Gender-neutral or neutral-phrased Spanish copy where possible; "tu/te" (informal) as register, consistent across the app.
- Allow ~40% expansion: no fixed widths for text containers.
- Error messages are mapped from typed error kinds to ARB keys; raw exception text is never shown.

## Formatting

All formatting goes through `intl` using the active locale (helpers in `shared/format/`):

| Data | Rule |
|---|---|
| Numbers (views, favourites, counts) | `NumberFormat.compact` for big counts on tiles ("12 k" / "12 mil"), full grouped number on detail |
| Resolution | `1920 x 1080` with locale-neutral multiplication sign, not translated |
| File size | Binary units shown as MB/KB with locale decimal separator ("1,4 MB" in `es`) |
| Dates | `DateFormat.yMMMd` for upload/download dates; relative time ("hace 5 min", "5 min ago") only for staleness and countdowns |
| Durations / countdowns | "40 s", plural-safe ARB keys |
| Colour names | Localized name table for the swatch palette; hex shown only in detail |

## Right-to-left and other locales

Not planned. Use `EdgeInsetsDirectional` and `AlignmentDirectional` anyway so RTL can be added without refactoring.

## Testing

Widget tests run the main screens in both locales; a golden or screenshot set in `es` at 200% text scale is part of visual review.

## Related

[accessibility.md](accessibility.md) · [screen-inventory.md](screen-inventory.md)
