# Flutter rules

Applies to everything under `app/`. Architecture:
[`docs/architecture/flutter-application.md`](../../docs/architecture/flutter-application.md),
[`docs/architecture/state-management.md`](../../docs/architecture/state-management.md).

## Structure

- Feature-first Clean Architecture (ADR-0023): `app/lib/features/<feature>/{domain,data,presentation}/`;
  `presentation/{screens,widgets,state}` (+ `sheets/`, `dialogs/` when real). App shell in
  `app/lib/app/{bootstrap,config,navigation,theme}`; cross-cutting technical code in
  `app/lib/core/`; components reused by several features in `app/lib/shared/`.
- `domain/` holds repository contracts and pure rules; entities are the generated bridge data
  types (never re-declared in Dart). `data/` implements contracts over the bridge or platform
  channels. `presentation/state` declares each `xRepositoryProvider` (default
  `UnimplementedError`); `app/bootstrap/dependencies.dart` binds implementations; tests override
  them with fakes (`test/helpers/fake_rust.dart` `testDependencies()`).
- Generated bridge code lives in `app/lib/core/bridge/generated/`. Only `data/` (and the
  composition root) import its function modules; `presentation` may import the data types in
  `api/mirror.dart` and `api/error.dart`.
- Screens compose small widgets; no `build()` that mixes header, filters, grid, paging and error
  handling. The product name in UI comes from `Product.name`; never as an identifier.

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
