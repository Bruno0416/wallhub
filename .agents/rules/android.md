# Android (Kotlin / Compose) rules

Applies to everything under `android/` (`:app`). The Fluent Icons and motion libraries are pinned
submodules under `external/` with their own repositories and rules; change them there, never in
place ([library integration](../../docs/architecture/library-integration.md)). Architecture:
[`docs/architecture/android-app.md`](../../docs/architecture/android-app.md),
[`docs/architecture/state-management.md`](../../docs/architecture/state-management.md). Build and
test commands: [`docs/engineering/build-and-test.md`](../../docs/engineering/build-and-test.md).

## Structure

- Feature-first Clean Architecture (ADR-0023). Root package `io.github.bruno0416.app`:
  `features/<feature>/{domain,data,presentation}`; `presentation/{screens,widgets,state}` (the
  explore feature uses `screen/component/state/viewmodel`; keep to one naming per feature).
  App shell in `app/{bootstrap,navigation,theme}`; cross-cutting technical code in
  `core/{bridge,model,platform,image}`; components reused by several features in
  `shared/{components,formatting}`.
- `domain/` holds repository interfaces and pure rules (no Android, Compose or bridge imports other
  than `core/model` types). `data/` implements them over `EngineApi` or `core/platform` interfaces.
  `AppContainer` (`app/bootstrap`) is the only place that wires implementations to contracts.
  Manual DI; no DI framework. Tests pass fakes (`FakeEngineClient`, fake platform interfaces).
- Entities are the `@Serializable` classes in `core/model`, mirrored from Rust and verified by
  golden fixtures ([jni-bridge.md](jni-bridge.md)). Never declare a second model or a mapper chain
  for a bridged type.
- `presentation` never imports another feature's `data`/`presentation`, `core/bridge` or
  `core/platform`. A feature never knows route types: it exposes `XxxRoute(...)` with plain
  callbacks and `app/navigation` maps them to pushes.
- Screens compose small composables; no composable that mixes header, filters, grid, paging and
  error handling. Soft limit about 400 lines per Kotlin file. The product name in UI comes from
  `@string/app_name` / `BuildConfig.PRODUCT_NAME` (from `project.toml`); never as an identifier.

## State management

- One `ViewModel` per screen from an `AppContainer` factory; scoped per Navigation 3 entry.
- Immutable `data class XxxUiState` in a `StateFlow`; intents are ViewModel functions; one-off
  effects through `Channel`/`SharedFlow`; drafts through `SavedStateHandle`. Collect with
  `collectAsStateWithLifecycle`.
- Per-provider exploration state is keyed by provider id, so switching providers never resets
  another provider's state (ADR-0003).
- No global mutable state or singletons outside `AppContainer`. Composables keep only ephemeral UI
  state (focus, sheets, animation).
- Content state and load state are explicit (see `docs/architecture/pagination.md`). Pagination,
  query building, colour matching, fit and download verification stay in Rust.

## Navigation

- Navigation 3 (`NavDisplay`, back stack of `@Serializable` `NavKey`s in `app/navigation`). Two tab
  stacks (Explore, Library); other destinations are pushed. Predictive back comes from the platform;
  never intercept back without `BackHandler` tied to real state.
- The provider drawer changes or configures the active provider; it never pushes a route per
  provider and never offers "all providers".

## Performance

- Never block the main thread: no I/O, JSON, hashing, decoding or colour work. Bridge calls only
  from `Dispatchers.IO` (the client does this).
- Lazy lists/grids with stable keys; Coil decodes at display size; tiles keep the image aspect ratio.
- Avoid recomposing whole grids for a single item change (per-item state, stable/immutable models,
  `derivedStateOf`, `key`).
- Measure (Perfetto, `gfxinfo`, Macrobenchmark) before claiming a performance fix.

## Accessibility

- Every interactive element: content description or semantic role, minimum 48 dp touch target,
  visible focus. Decorative icons have no description; headings are marked.
- Text scales to 200% without clipping essential content.
- Contrast meets WCAG 2.2 AA on app surfaces; overlays on images use scrims.
- Respect reduced motion: the motion library (`io.github.bruno0416.motion`) reads `ANIMATOR_DURATION_SCALE == 0`; loading
  indicators fall back to the non-animated variant.
- Images have descriptions from provider metadata (tags/title) where available.

## Localization

- All user-visible strings in `res/values/strings_<feature>.xml` and `res/values-es/` (English
  default, Spanish second); shared copy in `strings_common.xml`. No hard-coded text.
- No sentence concatenation; use format arguments and plurals. Follow the system language by
  default; the manual override is the engine `Preferences.locale` applied by `LocaleController`.
- A missing translation fails the build (lint `MissingTranslation` is an error).

## Lints and tests

- Android lint with `abortOnError` (no new warnings suppressed to get green), Kotlin compile
  clean.
- JVM unit tests for ViewModels, repositories (with `FakeEngineClient`), domain rules, formatters,
  theme tokens and the golden-fixture contract test.
- Compose UI tests (`compose-ui-test-junit4`) for each screen state (loading, ready, empty, error,
  offline, auth required). Instrumented adapter tests (MediaStore, Keystore) on an emulator.
- Instrumented tests use AndroidX Test with Espresso 3.7 on an API 37 emulator image (the
  repository pin: `androidxTestEspresso = "3.7.0"`); record the emulator API in the evidence.
- Screenshot or visual evidence for visual changes: light and dark, plus large text
  ([visual-review](../checklists/visual-review.md)).
- Details: [`rules/testing.md`](testing.md).
