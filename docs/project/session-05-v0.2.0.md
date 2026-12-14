# Session 05: v0.2.0 (second provider, UX refinement, stability)

Working record of the v0.2.0 session: contracts, team write scopes, the owner-reported issue
matrix and per-step evidence. Branch `feat/v0.2.0` (from the local `feat/native-android`; no
push, no GitHub Actions while the quota restriction holds). Updated by the orchestrator only.

## Scope

1. The planned [v0.2.0 roadmap](../roadmap/v0.2.0.md): Alpha Coders provider (API 4.0) with a
   personal key, quota-aware client, capability-driven UI, per-provider state restore (also after
   process death), dominant-colour local refinement, cross-provider duplicate hints, saved searches.
2. Owner-reported issues UX-01..UX-09 (matrix below).
3. A local, installable review APK `0.2.0` with QA evidence under `build/deliverables/v0.2.0/`.

Owner decision for this session: implement Alpha Coders with bring-your-own personal keys
although the Terms of Service page could not be read (`https://alphacoders.com/site/tos` answers
HTTP 403 to automated clients, 2026-12-11). R-02 stays open until the owner reads the terms; the
API instructions page (read 2026-12-11) allows personal and open-source use.

## Verified Alpha Coders facts (2026-12-11, live, keyless demo URLs only)

- `GET /4.0/contents?content_type=mobile_wallpaper&sort=highest_rated` (keyless demo): 30 items,
  keys `contents, page, query_time, success`. Item hosts: `mfiles.alphacoders.com` (mobile),
  `images.alphacoders.com` (desktop). `thumb` is a 350 px WebP; `thumb_350/800/1920` keep the
  original format; `src` is the original. `content_id` differs from the id in `url_page`.
- `GET /4.0/tags?term=naruto` (keyless demo): `tags[]` with `id, name, slug, url,
  wallpaper_count, mobile_wallpaper_count, avatar_count, gif_count`.
- A missing or wrong key answers **HTTP 200** with `{"error":"invalid_auth","success":false}`.
- Errors: `invalid_auth`, `rate_limit` (+ `window`: `minute`/`day`), `invalid_page`; 429 with
  `Retry-After` over the cap; `X-RateLimit-Limit` and remaining headers on authenticated calls.
- `GET /4.0/query-count`: `count, day_count, day_limit, day_remaining, max_page, minute_count,
  minute_limit, minute_remaining, success, tier`.
- Fixtures captured from the demo URLs: `rust/crates/engine/tests/fixtures/alpha_coders/`.

## Contracts (defined before delegation)

Bridge types (Rust `domain/model.rs`, mirrored in Kotlin `core/model`, golden fixtures in
`engine_jni/tests/fixtures/`), commit `dce3180`:

| Type / field | Meaning |
|---|---|
| `AuthMode::RequiredApiKey` | Provider unusable without the user's key; no request is sent without it |
| `Catalog {Mobile, Desktop}`, `SearchQuery.catalog`, `Capabilities.catalogs/default_catalog` | Alpha Coders `mobile_wallpaper`/`wallpaper`; default Mobile |
| `SortKey::HighestRated` | Alpha Coders `highest_rated` |
| `Capabilities.color_filter: FilterSupport` | Wallhaven `Native` (palette), Alpha Coders `LocalRefinement` (any colour) |
| `Capabilities.random_single_batch` | Random is one unpaged batch (reshuffle, no "load more") |
| `Capabilities.tag_suggestions`, `TagSuggestion` | Tag autocomplete |
| `Capabilities.max_page`, `FeedPage.page_cap_reached` | Plan page cap, shown as a cap, not as the end |
| `ProviderDescriptor.quota/key_help_url/content_notice`, `QuotaPolicy`, `QuotaStatus` | Budget display and key help |
| `WallpaperSummary.md5` | Provider-declared checksum (duplicate hints) |
| `ImageKind::Original` | Full-resolution file for the viewer, separate cache bucket |
| `Preferences.default_orientation: DefaultOrientation`, `Preferences.download_explained` | UX-09, UX-01 |
| `SavedSearch`, `ProviderSession`, `DuplicateHint`, `DuplicateSource` | Saved searches, restore, duplicates |
| `ErrorKind::QuotaExhausted` | Daily budget spent |

Engine internals: schema v2 (`0002_v0_2_0.sql`: `wallpapers.md5`, `downloads.md5`,
`saved_searches`, `provider_sessions`); `net::ApiAuth {Header, Query}` +
`HttpClient::get_api_with`, `configure_host`, `ApiResponse.headers` (quota headers only);
provider port defaults `tag_suggestions`, `quota_status`, `refresh_quota` (commit `320cb7f`).

New bridge methods (wired in `engine_jni/src/dispatch.rs` by the orchestrator; Kotlin
`core/bridge/EngineApi.kt` by the orchestrator):

| Method | Payload | Result |
|---|---|---|
| `tag_suggestions` | `provider_id, term, catalog?` | `[TagSuggestion]` |
| `provider_quota` | `provider_id` | `QuotaStatus?` (no network) |
| `provider_quota_refresh` | `provider_id` | `QuotaStatus?` (one request) |
| `wallpaper_palette` | `summary` | `[u32]` dominant colours (provider palette when present, else extracted from the cached thumbnail) |
| `saved_searches_list` | `provider_id` | `[SavedSearch]` |
| `saved_search_save` | `provider_id, name, query` | `SavedSearch` |
| `saved_search_delete` | `id` | `()` |
| `provider_session_get` | `provider_id` | `ProviderSession?` |
| `provider_session_set` | `session` | `()` |
| `library_duplicates` | `summary` | `[DuplicateHint]` |
| `image_file` (existing) | `kind: Original` | path of the cached original |

## Teams and write scopes

Rule: one writer per file; shared files (`model.rs`, `dispatch.rs`, `runtime.rs`, `EngineApi.kt`,
`AppContainer.kt`, docs index files, this file) belong to the orchestrator.

| Agent | Scope (write) |
|---|---|
| A1 Alpha Coders | `engine/src/data/providers/alpha_coders/**`, `engine/src/data/providers/mod.rs`, `engine/tests/alpha_coders_*.rs`, `engine/tests/alpha_support/**`, `engine/tests/fixtures/alpha_coders/**`, `engine/examples/fixture_server.rs`, `docs/providers/alpha-coders.md` |
| A2 Pagination | `engine/src/application/pagination.rs`, `engine/tests/pagination_feed.rs`, `engine/tests/net_auth.rs` |
| A3 Images and downloads | `engine/src/infrastructure/cache.rs`, `engine/src/application/downloads.rs`, `engine/src/data/storage/downloads.rs`, new `engine/src/application/palette.rs`, new `engine/src/infrastructure/decode.rs`, `engine/tests/cache_images.rs`, `engine/tests/downloads_flow.rs`, `engine/tests/storage_downloads.rs`, `engine/tests/palette_*.rs`, `rust/Cargo.toml` + `engine/Cargo.toml` (dependencies) |
| A4 Search and persistence | `engine/src/data/storage/{wallpapers,favorites,folders,history,preferences}.rs`, new `engine/src/data/storage/{saved_searches,sessions,duplicates}.rs`, `engine/src/application/library.rs`, `engine/tests/library_service.rs`, `engine/tests/storage_*.rs` (except downloads) |

Phase B (Kotlin), after phase A was integrated. Shared files (`AppContainer.kt`, `Routes.kt`,
`AppEntries.kt`, `AppRoot.kt`) are edited in place only (no whole-file rewrites), each agent in
its own functions/entries.

| Agent | Scope (write) |
|---|---|
| B1 Explore, Search, Results | `features/explore/**`, `features/search/**`, new results screen under `features/explore/`, `res/values*/strings_explore.xml`, `strings_search.xml`, `Routes.kt` (`WallpaperResults`), `AppEntries.kt` (Explore, Search, Results entries), `AppContainer.kt` (explore/search factories), their tests |
| B2 Wallpaper experience | `features/details/**`, `shared/components/menu/**`, `shared/components/{WallpaperTile,LibraryWallpaperGrid}.kt`, new `app/navigation/menu/**`, `AppRoot.kt` (menu host only), `AppContainer.kt` (detail factory, menu wiring), Gradle catalogue (Telephoto), `docs/engineering/dependencies.md`, `strings_details.xml`, new `strings_menu.xml`, their tests |
| B3 Navigation and components | Done: drawer provider list, `ProviderAvatar`, `ExpressiveDropdown` (`fb6181f`) |
| B4 Android UX and settings | Done: blur, settings, keys, quota (`86c257c`, `3cd12be`) |

## Owner-reported issue matrix

| ID | Issue | Reproduced | Root cause | Test | Status |
|---|---|---|---|---|---|
| UX-01 | Permissions | Code: manifest declares INTERNET and ACCESS_NETWORK_STATE; MediaStore publish needs no runtime permission on API 29+ | No contextual explanation of the first download; no Internet note in Privacy | `FirstSaveGate` + `SaveExplanationSheet` tests (`WallpaperMenuViewModelTest`, `DetailViewModelTest`) | PASS: `06-first-save-explanation.png`, saved to `Pictures/WallHub/` (MediaStore query) |
| UX-02 | Blur during scroll | Yes: v0.1.0 review APK on API 37 emulator, `build/qa/v0.2.0/repro/ux02-rest.png` vs `ux02-scrolling.png` (tile buttons lose the frosted blur mid-swipe); code: `FrostedGlass.kt` swaps the backdrop blur for a flat scrim while `isScrollInProgress` (session 04 perf change) | Deliberate: blur disabled during scroll | `FrostedGlassTest` | PASS: blur kept mid-scroll (`ux02-blur-scroll.mp4`); 1.5% janky frames on API 37 |
| UX-03 | Thumbnail context menu | Code: `WallpaperTile` has click only | Not implemented | `WallpaperMenuViewModelTest`, `WallpaperMenuSheetTest` (instrumented) | PASS: `05-context-menu.png`, `22-api31-menu-es.png` |
| UX-04 | Full-resolution detail | Code: `WallpaperViewer` decodes thumbnail and preview only ("the viewer never decodes the original") | Original never loaded; no region decoding | `WallpaperViewerTest` (instrumented, real original) | PASS: `08`/`09` original and zoom; double tap fixed to 2.5x of the fitted size (`4b592bf`) |
| UX-05 | Tag and colour navigation | — | — | `ResultsQueriesTest`, `ResultsViewModelTest` | PASS: `12-tag-results.png`, `13-colour-results.png` |
| UX-06 | Provider shapes | Code: `AppDrawerContent.ProviderCard` shows one provider with a fixed rounded-square icon box; no selection state | Single-provider drawer; no selected/unselected shapes | `DrawerViewModelTest`, `ProviderAvatarLogicTest`, `AppDrawerContentTest` | PASS: `02-drawer-providers.png`, `21-api31-drawer-es.png` |
| UX-07 | Expressive dropdowns | — | — | `ExpressiveDropdownTest` (instrumented) | PASS: sort and filter chips in Explore |
| UX-08 | Home filters | Yes: Explore offers sort and categories only; orientation, resolution and colour live only in Search (`repro/ux06-drawer.png` shows the Search form) | Filters bound to the Search screen | `ExploreLogicTest`, `ExploreRegressionTest` | PASS: quick filters on the home feed (`01`, `30`) |
| UX-09 | Default portrait | Yes: `repro/ux02-rest.png` (Explore shows landscape items, no orientation chip); code: Explore query default `OrientationFilter.Any`; Search draft defaults to Portrait | Explore ignores the Search default; no setting | `QueryDefaultsTest`, `SettingsViewModelTest` | PASS: portrait default after upgrade (`01-explore-upgrade.png`), setting in `14-settings.png` |

## Progress log

| Step | Status | Evidence |
|---|---|---|
| Phase 0 audit, branch `feat/v0.2.0` | PASS | This file; live API checks above |
| Contracts (model, mirror, fixtures) | PASS | `dce3180`; `cargo check --workspace --all-targets`; Kotlin `ContractFixturesTest` green |
| Schema v2 | PASS | `ef1d80e`; `cargo test -p engine --test storage_schema` 6 passed |
| Net credential placement, host limits, quota headers | PASS | `320cb7f`; `wallhaven_client` 24 passed |
| A2 pagination (cap, random batch, catalogue default, colour refinement, small-quota look-ahead) | PASS | `02d3e55`; `pagination_feed` 28, `net_auth` 12 |
| B4 blur always on, settings (orientation, save explanation, keys, quota) | PASS | `86c257c`, `3cd12be`; Kotlin unit tests green |
| A1 Alpha Coders provider | PASS | `d1cc698`; client 27, normalise 10, query 10 |
| A4 saved searches, sessions, duplicates, md5 | PASS | `24bcc85`; `storage_v2` 10, `library_service` 10 |
| Active provider preference + `ActiveProviderStore` | PASS | `cf55cf4`; fixtures regenerated, Kotlin compile green |
| A3 originals cache bucket, palette, download MD5 | PASS | `a907088`; `cache_images` 10, `palette_extraction` 7, `downloads_flow` 10. Free-space pre-flight deferred: needs `statvfs` (unsafe or a new crate); the Android side can pass `StatFs` bytes later |
| Bridge wiring (10 methods, palette in feeds) | PASS | `98fef78`; workspace 22 suites, 252 tests, 0 failed; clippy `-D warnings` clean |
| B3 drawer provider list, avatar shapes, dropdown | PASS | `fb6181f`; DrawerViewModelTest 5, ProviderAvatarLogicTest 2 |
| D1 engine audit (no P0; 2 P1, 6 P2, 2 P3) and fixes | PASS | `381add8`; workspace 22 suites, 267 tests; clippy clean |
| B1 Explore/Search/Results and B2 menu/viewer/first save | PASS | `d2b32ab`, `f0ce9e3`, `76c8115`; 343 unit tests |
| D2 app audit (no P0; 3 P1, 3 P2, 8 P3) and fixes | PASS | `83aa03d`; 355 unit tests; lint clean |
| Emulator QA API 37 and API 31 (en/es, dark/light, upgrade over v0.1.0 data) | PASS | `build/deliverables/v0.2.0/screenshots/`, `recordings/`; no fake key in logcat; invalid key rejected |
| Instrumented tests on API 37 | PASS | 83 run, 82 pass, 1 opt-in live E2E skipped; double-tap zoom bug found and fixed (`4b592bf`) |
| Architecture and docs validators | PASS | Shared query defaults moved to `core/query` (`5739759`) |
