# Session 04 — Native Android migration: plan, contracts and progress

Working document for the Kotlin/Compose migration. It is the recovery point after a context
compaction: contracts here bind every contributor (human or agent). Keep it current.

Branch: `feat/native-android` (local only — no push, no PR, no GitHub Actions this session).

## Fixed decisions

| Topic | Decision |
|---|---|
| Frontend | Kotlin + Jetpack Compose + Material 3 Expressive (`material3` 1.5.0). Flutter (`app/`) is deleted once parity is verified. |
| Gradle root | `android/` with `:app`, `:libraries:fluent-icons`, `:libraries:motion`, `:samples:motion-playground`. Version catalog `android/gradle/libs.versions.toml`. |
| Identity | `applicationId` and version from `project.toml` (`[android]`). Code namespace `io.github.bruno0416.app` (unchanged). Debug suffix `.dev`; review release `-Preview=true` suffix `.review`. |
| Data dirs | Engine `data_dir = context.filesDir`, `cache_dir = context.cacheDir` — the same directories Flutter `path_provider` used, so the existing SQLite library survives an in-place upgrade (version_code 2 > 1). |
| Kotlin↔Rust | New crate `rust/crates/engine_jni` (cdylib `libengine_jni.so`), JNI + JSON envelope, one engine runtime, request ids, cancellation, pull-based event queue. ADR-0024. |
| DI | Manual composition root `app/bootstrap/AppContainer`. No DI framework. |
| Navigation | Navigation 3 (`NavDisplay`, back stack of `@Serializable` keys), two tab stacks (Explore, Library), pushed screens on top. Predictive back from the platform. |
| Images | Coil 3 with a custom fetcher that asks Rust (`image_file`) for the cached file: one network stack, Rust cache. API key never sent to the CDN. |
| Fonts | Google Sans Flex (variable, OFL) for display/headline/title, system Roboto for body/label — same as Prism Mobile. |
| Icons | `:libraries:fluent-icons`, `FluentIcons.Regular.X` / `FluentIcons.Filled.X` as `ImageVector`, generated from pinned official SVGs. App uses semantic `AppIcons`. |
| Motion | `:libraries:motion` built on Compose primitives (SharedTransitionLayout, AnimatedContent, springs). Reduced motion = `ANIMATOR_DURATION_SCALE == 0`. |
| Figma corrections | A: colour wheel (hue ring + SV area + value/brightness) replaces HEX-first input. B: "Use device colours" switch (Material You), API 31+, hidden on 29–30. |

## Kotlin package layout (`android/app/src/main/java/io/github/bruno0416/app/`)

```text
app/bootstrap      App, AppContainer, MainActivity
app/navigation     route keys, NavDisplay host, root scaffold (bottom bar, drawer)
app/theme          AppTheme, AppColors (light/dark tokens), AppTypography, AppShapes, AppIcons
core/bridge        NativeEngine (JNI), EngineClient, envelope, BridgeException      [Rust bridge owner]
core/model         engine data model mirrored as @Serializable Kotlin classes        [Rust bridge owner]
                   (includes ThemeMode, the pure light/dark/system choice)
core/downloads     DownloadsRepository contract, DownloadUi/DownloadPhase, ConsentRequest (opaque)
core/preferences   PreferencesRepository contract (read by theme, library, collections, settings)
core/providers     ProviderNameSource (provider display names for library items)
core/errors        AppError (typed, from ErrorKind), user-facing message mapping
core/platform      connectivity, MediaStore publisher, Keystore secret store, IntentSenderConsent
core/image         Coil fetcher/keyer backed by the engine image cache
features/<name>/domain        repository interfaces, use cases (pure Kotlin)
features/<name>/data          repository implementations over EngineClient / platform
features/<name>/presentation  screen/, component/, state/, viewmodel/
shared/components  reusable composables (tiles, list items, sheets, states, LibraryWallpaperGrid)
shared/colorpicker colour picker sheet, wheel, colour maths and nearest-colour resolver
shared/errors      ErrorKind -> ErrorUiKind and ErrorKind -> localised message mappings
shared/formatting  sizes, counts, dates, resolutions
```

Features: `explore`, `search`, `details`, `library` (favourites), `collections`,
`downloads`, `settings` (includes provider settings and about). A feature never imports another
feature's `data` or `presentation`, nor its `domain` (the checker allow-list is empty); contracts
consumed by several features live in `core/`, reusable UI in `shared/`. The downloads contract in
`core/downloads` returns an opaque `ConsentRequest` for the delete consent dialog; the Android
`IntentSenderConsent` (core/platform) implements it and presentation launches it.

`core/model` holds the engine's data model as plain `@Serializable` Kotlin data classes (no
Android types). They are the domain model for all features (no per-feature duplicates, no mapper
chains). Their wire format is verified against Rust-generated golden fixtures.

## Bridge contract (ADR-0024)

Rust crate `engine_jni` exports, on class `io.github.bruno0416.app.core.bridge.NativeEngine`:

| Kotlin | Behaviour |
|---|---|
| `external fun nativeInit(configJson: String): String` | Idempotent. Config `{data_dir, cache_dir, user_agent}`. Returns envelope with `CoreInfo`. |
| `external fun nativeCall(requestId: Long, method: String, payloadJson: String): String` | Blocking; call only from `Dispatchers.IO`. Runs on the single engine runtime. Returns envelope. |
| `external fun nativeCancel(requestId: Long)` | Aborts the in-flight call; it returns `{"err":{"kind":"Cancelled"}}`. |
| `external fun nativeNextEvent(timeoutMs: Long): String?` | Blocking pull of the next engine event (download progress) as JSON, `null` on timeout. |

Envelope: `{"ok": <value>}` or `{"err": {"kind": "<ErrorKind>", "retry_after_ms": <u64|null>}}`.
Payload: a JSON object whose keys are the Rust parameter names of the former FRB API
(`rust/crates/engine_bridge/src/api/*.rs`), and methods use the same snake_case names
(`feed_open`, `feed_next_page`, `favorite_set`, `download_start`, `color_nearest`, …).
Panics are caught and become `Unexpected`. Secrets are never logged; payloads are never logged.

Kotlin side: `EngineClient` interface (`suspend fun <T> call(method, payload, serializer): T`,
`val events: Flow<EngineEvent>`), JNI implementation `NativeEngineClient`, and a fake for unit
tests. Kotlin coroutine cancellation calls `nativeCancel`.

Golden fixtures: a Rust test writes one JSON sample per bridged type to
`rust/crates/engine_jni/tests/fixtures/` (check mode fails on drift); a Kotlin unit test decodes
and re-encodes each fixture with the Kotlin model. A Rust field change that is not mirrored fails
the Kotlin test.

## Stage 2 contracts (features)

- **Features never know routes.** Each feature exposes a `XxxRoute(...)` composable (screen entry
  point) that takes its ViewModel factory inputs and plain callbacks (`onOpenWallpaper(summary)`,
  `onBack()`, `onOpenSearch()` …). `app/navigation` owns `@Serializable` route keys (`NavKey`),
  the `NavDisplay`, the two tab back stacks (Explore, Library) and maps callbacks to stack pushes.
- **ViewModels:** one per screen, created with `viewModel(factory = …)` from `AppContainer`
  dependencies; scoped per Nav3 entry with `rememberViewModelStoreNavEntryDecorator()`
  (`lifecycle-viewmodel-navigation3` 2.11.0) plus `rememberSaveableStateHolderNavEntryDecorator()`.
  State: immutable `data class XxxUiState` in `StateFlow`; events as functions on the ViewModel;
  one-off effects via `Channel`/`SharedFlow`. `SavedStateHandle` for drafts (search form).
- **Shared transitions:** the root host wraps `NavDisplay` in `SharedTransitionLayout` and provides
  `LocalSharedTransitionScope`; per-entry `LocalNavAnimatedContentScope` comes from Navigation 3.
  Hero keys live in `shared/components/HeroKeys.kt`: `wallpaper(key)`, `searchBar`,
  `collection(folderId)`. Heroes use the motion library (`Modifier.heroElement` / `heroBounds`).
- **Strings:** `res/values/strings_<feature>.xml` + `res/values-es/strings_<feature>.xml` per
  feature; `strings_common.xml` for shared copy. No hard-coded user-visible text.
- **Errors:** repositories throw/return typed `BridgeException(kind)`; presentation maps
  `ErrorKind` to `ErrorUiKind` (`shared/components`) — Offline, RateLimited (with retry-after),
  AuthRequired, NotFound, Generic.
- **No logic duplication:** pagination, query building, colour matching, fit, download
  verification stay in Rust. Kotlin only orchestrates and presents.

## Work allocation

| Stage | Slot | Owner area (write access) |
|---|---|---|
| 1 | Rust bridge | `rust/` (new crate, engine changes), `android/app/.../core/bridge`, `core/model`, ADR-0024 |
| 1 | Design system | `android/app/.../app/theme` (minus AppIcons), `shared/components`, `shared/formatting`, `res/values*` |
| 1 | Fluent icons | `android/libraries/fluent-icons`, `scripts/dev/fluent-icons/`, `app/theme/AppIcons.kt` |
| 1 | Motion | `android/libraries/motion` |
| 2 | Explore & navigation | `app/navigation`, `features/explore`, `core/image` |
| 2 | Search & colour | `features/search`, `features/colors` |
| 2 | Detail & downloads | `features/details`, `features/downloads`, `core/platform` (MediaStore) |
| 2 | Library & settings | `features/library`, `features/collections`, `features/settings`, `core/platform` (secure store) |
| 3 | QA ×4 | review only, findings fixed by the orchestrator or a fix slot |

## Progress

| Step | Status | Evidence |
|---|---|---|
| Audit (repo, Rust, Flutter, Prism, Figma, toolchains) | PASS | JDK 21, Rust 1.95 + Android targets, NDK 28.2, SDK 37, emulator `emulator-5554` |
| Figma references exported | PASS | 39 frames in `build/figma-reference/` (local, ignored) |
| Figma correction A (colour wheel) | PASS | New frame `Search / Colour wheel (sheet)` (node 42:1111): hue ring, saturation/value square, brightness slider, "Your colour → Search uses" preview, HEX as advanced row, Reset / Cancel / Apply. Old palette sheet renamed "superseded". Hint copy updated on 4 Search frames; handoff rows updated. Export: `build/figma-reference/search-colour-wheel-sheet-NEW.png` |
| Figma correction B (Material You) | PASS | Theme sheet now has "Use device colours" switch (off: 27:409); variants on (41:2345), on · Dark (41:2546), unavailable Android 10–11 (41:2747, row hidden). Handoff Settings row updated |
| Gradle skeleton builds | PASS | `./gradlew -PskipNative=true :app:assembleDebug :samples:motion-playground:assembleDebug` |
| Fluent icons library | PASS | 292 glyphs × regular/filled, generator `--check`; 6 unit tests |
| Design system (theme, tokens, shared components) | PASS | 15 unit tests (contrast, tokens vs Figma variables) |
| JNI bridge (`engine_jni`) | PASS | cargo fmt/clippy/test (149); 53 golden fixtures verified from Kotlin |
| Platform adapters (MediaStore, Keystore, locale, connectivity) | PASS | 7 unit + 11 instrumented on `emulator-5554` |
| Motion library + playground | PASS | 18 unit + 8 instrumented + playground smoke test |
| Colour wheel picker | PASS | 24 unit + 9 instrumented |
| Settings, Library, Collections | PASS | 47 unit + 11 instrumented |
| Search | PASS | 33 unit + 11 instrumented |
| Detail + Downloads | PASS | 65 unit + 21 instrumented; one real original downloaded to MediaStore |
| Explore + navigation shell | PASS | unit + 4 Compose tests; verified against live Wallhaven |
| Integration (all destinations wired, Search → Explore handoff) | PASS | `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` green; manual run Explore → Detail → Search "mountain" → results → Library, no crash (`build/qa/integration/`) |
| Integration polish, docs, build/infra scripts | PASS | 73e7230, 173f601, 0a272a9; layer refactor 4f36d73 (0 violations) |
| Team D QA (E2E E01–E20, visual, motion, performance) | PASS with known limitations | reports in `build/qa/`; fixes 9e9f579, c082667, 32b20f8, 156bb45; Explore scroll jank above 5 % on the software-GL emulator (real device pending) |
| Flutter removal | PASS | f429403, 06c44ba |
| Review APK deliverable | PASS | `build/deliverables/android/app-review.apk` from 156bb45 (debug-key review, not distributable); preflight full 21/21 PASS without `release-tags` (GitHub API not used) |
