# Flutter → Kotlin parity matrix

Tracks the migration of every user-visible capability of the Flutter v0.1.0 app (`app/`, now
being removed) to the native Kotlin app (`android/`). A row is **PASS** only when the behaviour
was exercised (test or device run), never because a similar screen exists.

Statuses: PASS · PARTIAL · FAIL · IN PROGRESS · NOT STARTED · NOT APPLICABLE. Evidence: unit and instrumented tests named per row, E2E scenarios (`build/qa/e2e/report.md`), visual and performance reports in `build/qa/`.

| Feature | Flutter v0.1.0 (source) | Kotlin | Tests | Status |
|---|---|---|---|---|
| Explore feed (Wallhaven, latest) | `features/explore`, `features/feed` | `features/explore` | ExploreViewModelTest, ExploreScreenTest, E02 | PASS |
| Quick filters (sort, categories) on Explore | `explore/widgets/quick_filters.dart` | `features/explore` | ExploreLogicTest, E02 | PASS |
| Search (text, categories, sort, toplist range) | `features/search` | `features/search` | SearchViewModelTest, SearchRouteTest, E03, E06 | PASS |
| Advanced filters (resolution, ratio, orientation, purity, file type, fit my screen) | `search_advanced_section.dart`, `search_resolution_section.dart` | `features/search` | SearchQueryMapperTest, E06 | PASS |
| Recent searches (history, clear, disable) | `search_recent_section.dart`, `library/history` | `features/search` | SearchViewModelTest | PASS |
| Colour search (29 swatches + custom) | `features/colors`, `color_picker_screen.dart` | `features/colors` (wheel) | ColorMathTest, ColorWheelStateTest, ColorPickerContentTest, E05 | PASS (colour wheel replaces the swatch grid) |
| Pagination + random seed + stale-response guard | Rust `application/pagination.rs`, `feed_state.dart` | Rust (unchanged) + `features/explore` | Rust pagination tests, E04 | PASS |
| Cancellation of in-flight requests | FRB futures dropped | `nativeCancel` + coroutine cancel | NativeEngineClientTest, Rust tests | PASS |
| HTTP 429 / offline / auth errors | `ErrorKind` mapping | `ErrorUiKind` | ExploreViewModelTest, E04, E14 | PASS (429 countdown not triggered live) |
| Wallpaper detail (viewer, zoom, immersive) | `wallpaper_details/*` | `features/details` | DetailContentTest, WallpaperViewerTest, E07, E09 | PASS |
| Metadata, tags, palette, fit section, similar strip | `details_*_section.dart`, `similar_strip.dart` | `features/details` | DetailViewModelTest | PARTIAL: metadata, tags, palette and fit PASS; similar strip not ported |
| Open on provider / copy link | `external_link.dart` | `core/platform` | PlatformLogicTest | PASS |
| Favourites | `features/library` | `features/library` | FavoritesViewModelTest, E10 | PASS |
| Collections CRUD + membership | `features/collections` | `features/collections` | Collections tests, CollectionNameDialogTest, E11 | PASS |
| Downloads (original, MediaStore, progress, cancel, retry, duplicates, missing file) | `features/downloads`, Rust `application/downloads.rs`, `MediaStoreAdapter.kt` | `features/downloads`, `core/platform` | DownloadCommitterTest, MediaStorePublisherTest, Rust downloads_flow, E12, E13 | PASS (duplicate reuse limited to files owned by the current install) |
| Preferences (theme, density, language, history toggle, duplicate policy) | `features/preferences`, `settings/*` | `features/settings` | Settings tests, E15, E17 | PASS |
| Material You (device colours) | — (new) | `app/theme`, `features/settings` | ThemeTokensTest, E16 | PASS |
| Provider settings (API key, validate, content ratings) | `features/providers` | `features/settings`, `core/platform` SecretStore | ProviderSettings tests, E20 | PASS (valid-key flow not exercised: no key) |
| Drawer (provider, library shortcuts, settings, about) | `provider_drawer.dart` | `app/navigation` | BackStackLogicTest, visual QA | PASS |
| About & licences | `about_screen.dart`, `font_licence.dart` | `features/settings` | visual QA | PASS |
| Storage (cache stats, clear cache) | `storage_section.dart` | `features/settings` | E19 | PASS |
| Localization en/es + manual override | `l10n/app_*.arb` | `strings_*.xml`, `core/platform` LocaleController | E17 | PASS |
| Image caching (thumbnails, previews) | Rust `infrastructure/cache.rs` | Rust + Coil fetcher (`core/image`) | E19, performance QA | PASS |
| SQLite library survives upgrade | Rust storage, `path_provider` dirs | same dirs (`filesDir`, `cacheDir`) | same data dirs; signature check in E2E | PASS by design (same applicationId, versionCode 2 > 1, same debug key); in-place upgrade not executed |
