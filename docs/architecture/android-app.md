# Android application architecture

Design of the native Android app in `android/` (Kotlin, Jetpack Compose, Material 3 Expressive).
Decision record: [ADR-0026](decisions/0026-native-android-frontend.md). The app renders, navigates
and holds presentation state; everything else lives in the Rust engine, reached through the JNI
bridge ([rust-integration](rust-integration.md), [ADR-0024](decisions/0024-kotlin-rust-jni-bridge.md)).
The Flutter app this replaced is history (replaced in v0.1.0 development by the native app).

## 1. Gradle project

| Module | Purpose |
|---|---|
| `:app` | The application (`namespace io.github.bruno0416.app`; `applicationId`, name and version from `project.toml`) |
| `:fluent-icons` (included build `external/fluent-icons-compose`) | Fluent System Icons as `ImageVector`s, consumed as `io.github.bruno0416:fluent-icons` ([fluent-icons](../libraries/fluent-icons.md)) |
| `:motion` (included build `external/expressive-motion-compose`) | Expressive, reduced-motion-aware animation helpers, consumed as `io.github.bruno0416:motion` ([motion](../libraries/motion.md)) |

The two libraries live in their own repositories and are pinned git submodules added with
`includeBuild` ([library integration](library-integration.md),
[ADR-0028](decisions/0028-extracted-kotlin-libraries.md)). The motion playground and benchmarks
live in the motion repository.

Versions are pinned in `android/gradle/libs.versions.toml` (Kotlin, AGP, Compose, Material 3
`1.5.0`, Navigation 3, Lifecycle, Coil 3, kotlinx.serialization and coroutines).
`minSdk` 29, `targetSdk` 36, `compileSdk` 37. `:app` builds `libengine_jni.so` from
`rust/crates/engine_jni` for `arm64-v8a` and `x86_64` with the pinned NDK
([android-integration](android-integration.md), [build-and-test](../engineering/build-and-test.md)).

## 2. Package layout

Root package `io.github.bruno0416.app` under `android/app/src/main/java/`. Feature-first Clean
Architecture ([ADR-0023](decisions/0023-product-agnostic-naming-and-clean-architecture.md)).

```text
app/bootstrap        App, AppContainer (composition root), MainActivity
app/navigation       route keys, NavDisplay host, root scaffold (bottom bar, drawer)
app/theme            AppTheme, AppColors, AppTypography, AppShapes, Dimens, AppIcons
core/bridge          NativeEngine (JNI), EngineClient, NativeEngineClient, EngineApi, Envelope
core/model           engine data model as @Serializable Kotlin classes (verified by golden fixtures)
core/platform        MediaStore publisher, Keystore secret store, connectivity, locale, links
core/image           Coil fetcher and keyer backed by the engine image cache
features/<f>/domain        repository interfaces, pure rules
features/<f>/data          repository implementations over EngineApi / platform adapters
features/<f>/presentation  screens/, widgets/ (or component/), state/ (or viewmodel/)
shared/components    reusable composables (tiles, grouped lists, sheets, states)
shared/formatting    sizes, counts, dates, resolutions
```

Features: `explore`, `search`, `colors`, `details`, `library` (favourites), `collections`,
`downloads`, `settings` (preferences, provider settings, storage, about). The drawer lives in
`app/navigation/drawer`.

### Dependency rules

```mermaid
flowchart TD
    Pres["features/*/presentation"] --> Dom["features/*/domain"]
    Pres --> Shared["shared/*, app/theme, fluent-icons, motion"]
    Data["features/*/data"] --> Dom
    Data --> Core["core/bridge, core/model, core/platform"]
    Dom --> Model["core/model"]
    Root["app/bootstrap (AppContainer)"] --> Data
    Root --> Pres
    Nav["app/navigation"] --> Pres
    Img["core/image"] --> Core
    Shared --> Model
```

- `domain` is pure Kotlin: no Android, Compose or bridge imports except `core/model` types.
- `presentation` never imports `data`, `core/bridge` or `core/platform`; it depends on `domain`
  interfaces handed over by the composition root.
- `data` implements `domain` contracts over `EngineApi` and the `core/platform` interfaces.
- A feature never imports another feature's `data` or `presentation`; shared needs move to `core/`
  or `shared/`. There are no cycles between features.
- `shared/components` is generic: it never contains provider-specific code and never branches on a
  provider id ([ADR-0003](decisions/0003-single-active-provider.md)).
- Only `app/bootstrap` wires implementations to contracts. Manual dependency injection: no DI
  framework ([proportionality](../../.agents/rules/architecture.md#proportionality)).

`core/model` is the domain model for every feature: plain `@Serializable` data classes with no
Android types, one per bridged Rust type. Features do not declare duplicate models or mapper chains.
`scripts/validation/check_architecture.py` enforces the layering.

## 3. Data flow

```mermaid
flowchart LR
    UI["Compose screen"] --> VM["ViewModel (StateFlow)"]
    VM --> Repo["Repository (domain interface, data implementation)"]
    Repo --> Api["EngineApi (typed methods)"]
    Api --> Client["EngineClient (JSON envelope, request ids)"]
    Client --> JNI["NativeEngine (JNI)"]
    JNI --> Engine["Rust engine"]
    Engine --> SQLite[("SQLite")]
    Engine --> HTTP["HTTP (provider APIs, CDN)"]
    Engine --> Files[("Disk image cache and temp files")]
```

Calls are `suspend` functions; the blocking JNI call runs on `Dispatchers.IO`, and coroutine
cancellation aborts the request in the engine (cancellation by request id). Images never cross the
bridge: the engine returns file paths and Coil decodes them ([section 7](#7-image-display)).

## 4. State

- One `ViewModel` per screen, created with a factory supplied by `AppContainer` and scoped per
  Navigation 3 entry (`rememberViewModelStoreNavEntryDecorator`,
  `rememberSaveableStateHolderNavEntryDecorator`).
- State is an immutable `data class XxxUiState` exposed as `StateFlow`; user intents are functions
  on the ViewModel; one-off effects (snackbars) use `Channel`/`SharedFlow`. Drafts that must survive
  process death (the search form) use `SavedStateHandle`.
- Composables collect with `collectAsStateWithLifecycle` and receive state plus callbacks; they hold
  only ephemeral UI state (focus, sheet visibility, animation).
- Explore state separates content from load state (`items` and `PagingStatus`) as in
  [state-management](state-management.md); pagination mechanics stay in Rust
  ([pagination](pagination.md)).
- Errors arrive as `BridgeException(kind)` (`core/bridge`) or `PlatformException(kind)`
  (`core/platform`); presentation maps the `ErrorKind` to an `ErrorUiKind` from
  `shared/components` (Offline, RateLimited with retry-after, AuthRequired, NotFound, Generic).
  A `Cancelled` error is never shown.

## 5. Navigation

Navigation 3 (`NavDisplay`) with a back stack of `@Serializable` `NavKey`s declared in
`app/navigation/Routes.kt`. Two tab stacks (Explore, Library) survive tab switches; every other
destination is pushed on top of the active tab. Features expose `XxxRoute(...)` composables that
take plain callbacks (`onOpenWallpaper(summary)`, `onBack()`); `AppEntries.kt` maps callbacks to
pushes, so features never know route types. Predictive back comes from the platform.

```mermaid
flowchart TD
    Bar["Bottom bar (ShortNavigationBar)"] --> Explore
    Bar --> Library
    Drawer["Drawer (ModalNavigationDrawer)"] --> ProviderSettings
    Drawer --> Library
    Drawer --> Settings
    Drawer --> About
    Explore --> Search
    Explore --> WallpaperDetail
    Search -->|"submit: results in Explore"| Explore
    Search --> ColorSheet["Colour wheel (sheet)"]
    Library -->|"Favourites, Collections, Downloads"| WallpaperDetail
    Library --> CollectionDetail
    CollectionDetail --> WallpaperDetail
    Settings --> ProviderSettings
    Settings --> Storage
    Settings --> About
```

Library sections (Favourites, Collections, Downloads) are not routes: `LibrarySections`
(`features/library/presentation/screens`) shows them in a `HorizontalPager` under the
`SegmentedPills` tabs, and one saveable `PagerState` is the only selection state (tab tap =
`animateToPageExactly`, swipe = pager; pills read `targetPage` and `selectionPosition()`). Section
changes are not back-stack entries; the page survives Detail and process death; all three sections
stay composed (`beyondViewportPageCount = 2`), so scroll, sort, selection and loaded data are kept
and the entry-scoped ViewModels are unchanged. Drawer shortcuts call
`AppNavigator.openLibrary(section)`: a Library already on screen at its root keeps its entry,
otherwise the stack restarts from `Library(section)`; either way the navigator publishes a
numbered one-off `librarySectionRequest` that `LibrarySections` slides to and then consumes
(`consumeLibrarySectionRequest`), so it applies once even when the Library composes later.
`AppNavHost` decorates each tab stack separately (`rememberDecoratedNavEntries` per stack, then
`NavDisplay(entries = …)`): an entry keeps its saved state and ViewModels while it stays in its
stack, so the hidden Library keeps its section, scroll and loaded lists while Explore is shown, and
the other way round (D-0503).

The drawer opens only from the menu button (no edge swipe competing with the grids and the system
back gesture); once opening or open, a scrim tap or a swipe closes it, and `ModalDrawerSheet(drawerState)`
follows the predictive back gesture. Provider rows are read when the drawer ViewModel starts, so
they are present from the first frame of the opening; the refresh on open only updates statuses
and counts.

The drawer lists the provider and shortcuts to Library sections (it never offers an "all providers"
option). The root host wraps `NavDisplay` in a `SharedTransitionLayout`; hero keys are in
`shared/components/HeroKeys.kt` and use `Modifier.heroElement` / `heroBounds` from
the motion library (search bar, collection card). The wallpaper tile to viewer flight is not a hero:
it is `SharedImageFlight` (the viewer is transformed by the navigation transition progress; tiles
publish bounds with `sharedImageAnchor`; see "SharedImageFlight (tile to viewer)" in the motion
repository's `docs/api.md`, [motion](../libraries/motion.md)).

Viewer navigation ([session 05.2](../project/session-05.2-viewer-navigation.md)): `WallpaperDetail`
has the `Viewer` entry role (no content transition; the source stays drawn below). The detail pages
through a `WallpaperSequence` (`shared/sequence`: snapshot, `loadMore`, `retry`, `reveal`) that the
source ViewModel exposes (Explore, Results, Favourites, Collection detail, Downloads). The
`WallpaperSequenceRegistry` in `AppContainer` holds live sequences; the route carries only the
`sequenceId`, and `SequenceLease` (an entry-scoped ViewModel) unregisters it when the entry is
popped. Ids are not restored after process death. A single `DetailViewModel` serves the settled
page (scoped `ViewModelStore`); Composables never reach the registry directly.

## 6. Downloads and MediaStore commit

Rust streams and verifies the file into a temporary path under the cache directory; Kotlin
publishes it to the gallery. The engine never uses Android APIs, so the handshake is explicit
(`ReadyToCommit` event, then `download_commit_done` / `download_commit_failed`).

```mermaid
sequenceDiagram
    participant UI as Detail / Downloads UI
    participant Repo as EngineDownloadsRepository
    participant Eng as Rust engine
    participant Com as DownloadCommitter
    participant MS as MediaStorePublisher
    UI->>Repo: start(summary)
    Repo->>Eng: download_start
    Eng->>Eng: stream to .part, validate type, size, hash
    Eng-->>Repo: events Progress, Changed (nativeNextEvent)
    Eng-->>Com: event ReadyToCommit(download_id, temp_path, name, mime)
    Com->>MS: publish(temp_file, name, mime)
    MS->>MS: insert Pictures/folder with IS_PENDING=1, copy bytes, clear IS_PENDING
    MS-->>Com: content Uri
    Com->>Eng: download_commit_done(download_id, content_uri)
    Eng-->>Repo: event Changed (Completed)
    Repo-->>UI: updated record
```

On a publish failure the pending row is deleted (no partial file), and `download_commit_failed`
carries a typed `ErrorKind`. `DownloadCommitter` is started once per process; at start it recovers
`downloads_pending_commits` left by an interrupted run, publishes each download id at most once and
reuses an already published Uri if only the acknowledgement failed. Files whose published copy
disappeared are marked `Missing` (`download_mark_missing`). Details of the engine side:
[downloads](downloads.md); adapter behaviour: [android-platform](android-platform.md).

## 7. Image display

`core/image` registers one Coil 3 `ImageLoader` with an `EngineImageFetcher`: for an `EngineImage`
(provider id, URL, kind) it calls `image_file`, which returns the absolute path of the file in the
engine's bounded disk cache (downloading it if needed); Coil decodes that file at the requested
size. Coil's own disk cache is off, so the engine cache is the only disk cache and Rust is the only
network stack; the API key is never sent to a CDN ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md),
[ADR-0025](decisions/0025-ratio-faithful-thumbnails.md)).

## 8. Theme, design system, icons, motion

Material 3 Expressive theme with tokens from Figma, Google Sans Flex for display, headline and
title and Roboto for body and label, device colours on API 31+, `AppIcons` over
the Fluent Icons library and motion from the motion library. Full reference:
[android-design-system](../design/android-design-system.md).

## 9. Localization

All user-visible text lives in `res/values/strings_<feature>.xml` with the Spanish translation in
`res/values-es/`; shared copy is in `strings_common.xml`. English is the default, Spanish the second
language, and the system language is followed unless the user overrides it (`LocaleController`:
`LocaleManager` on API 33+, an activity-recreating wrapper on API 29-32). Sentences are never
concatenated; use format arguments and plurals. See [localization](../design/localization.md).

## 10. Performance rules

- No I/O, JSON parsing, hashing, decoding or colour work on the main thread; the bridge is called
  only from `Dispatchers.IO`.
- Grids use lazy layouts with stable keys; images are decoded at display size by Coil; tiles keep
  the provider's aspect ratio (clamped) so layout does not jump.
- State is split so a single favourite change does not recompose the grid (per-item state,
  `derivedStateOf`, stable/immutable UI state).
- Profile with the platform tools (Macrobenchmark or Perfetto, `adb shell dumpsys gfxinfo`) before
  claiming a performance fix. Budgets: [performance](performance.md).

## 11. Testing hooks

JVM unit tests use a `FakeEngineClient` and fake platform interfaces; the contract test decodes the
Rust golden fixtures; Compose UI tests and instrumented adapter tests run on an emulator. Strategy
and commands: [testing-strategy](../engineering/testing-strategy.md),
[build-and-test](../engineering/build-and-test.md).

## Related

[overview](overview.md) · [module-boundaries](module-boundaries.md) ·
[repository-layout](repository-layout.md) · [rust-integration](rust-integration.md) ·
[android-platform](android-platform.md) · [`.agents/rules/android.md`](../../.agents/rules/android.md)
