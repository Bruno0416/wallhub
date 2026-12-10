# Flutter rules

Applies to everything under `app/`. Architecture:
[`docs/architecture/flutter-application.md`](../../docs/architecture/flutter-application.md),
[`docs/architecture/state-management.md`](../../docs/architecture/state-management.md).

## Structure

- Feature-first: `app/lib/features/<feature>/{presentation,application}/`, shared UI in
  `app/lib/shared/`, app shell (theme, router, l10n setup) in `app/lib/app/`.
- `presentation/` = widgets and screens; `application/` = Riverpod notifiers/state that call the
  bridge. There is no Dart `domain/` or `data/` layer: domain and data live in Rust.
- Generated bridge code lives in `app/lib/src/rust/` (FRB default) and is imported only by
  `application/` code, never by widgets directly.

## State management

- Riverpod (version and conventions per ADR). State classes are immutable.
- Per-provider exploration state is keyed by provider id (`family`), so switching providers
  never resets another provider's state.
- No top-level mutable variables. No `setState` for state that outlives a widget.
- Async state exposes explicit content state + load state (see `docs/architecture/pagination.md`).

## Navigation

- Router per ADR (go_router). Routes are typed constants; deep links documented.
- The provider drawer changes the active provider; it does not push routes for each provider.

## Performance

- 60/90/120 Hz smooth scrolling is a requirement: no synchronous I/O, JSON, hashing or image
  decoding on the UI isolate; images decoded at display size (`cacheWidth`/`ResizeImage`).
- Grids use lazy builders, stable keys, and bounded precaching (next page only).
- Avoid rebuilding whole grids on single-item changes (select/`ref.watch(...select)`).
- Profile with `flutter run --profile` and DevTools before claiming a performance fix.

## Accessibility

- Every interactive element: semantic label, minimum 48×48 dp touch target, visible focus.
- Text scales to 200% without clipping essential content.
- Contrast meets WCAG 2.2 AA for text and essential icons on app surfaces (not on wallpapers;
  overlays on images use scrims).
- Respect reduced motion (`MediaQuery.disableAnimations`).
- Images have descriptions built from provider metadata (tags/title) where available.

## Localization

- All user-visible strings in ARB files (`app/lib/l10n/`), `en` template + `es`.
- No string concatenation for sentences; use ICU placeholders/plurals.
- App follows the system locale by default; manual override persisted in preferences.
- Missing translations fail CI (`flutter gen-l10n` with untranslated-messages check).

## Lints and tests

- `dart format --set-exit-if-changed`, `flutter analyze` with zero issues.
- Widget tests for each screen state (loading, ready, empty, error, offline, auth required).
- Golden tests only when reproducible in CI (pinned fonts, fixed platform).
