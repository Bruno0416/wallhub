# Project status

Real state of the repository. Updated at the end of every phase. Statuses: **PASS** (verified
by real execution), **FAIL**, **BLOCKED** (needs a specific external element), **NOT APPLICABLE**
(not relevant at this stage), **IN PROGRESS**, **NOT STARTED**.

- **Stage:** v0.7.0 released on 14 December 2026, the first public release (tag `v0.7.0` on
  `main` `72ae1bf`, GitHub release marked Latest; earlier versions were never published). Project
  mode: `app` ([`project.toml`](../../project.toml)).
- **Application code:** Rust `engine` + `engine_jni` crates (`rust/`) and the native Android app
  (`android/`: `:app`; the Fluent Icons and motion libraries are pinned submodules under
  `external/` since v0.6.0, [ADR-0028](../architecture/decisions/0028-extracted-kotlin-libraries.md))
  ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md),
  [ADR-0024](../architecture/decisions/0024-kotlin-rust-jni-bridge.md)). Until the removal, `app/`
  and `engine_bridge` (Flutter + FRB) still exist in the working tree as history.
- **Releases:** [v0.7.0](https://github.com/Bruno0416/wallhub/releases/tag/v0.7.0): APK signed
  with the production key (certificate SHA-256 `906C28AF…0AEF`, see the README), source tarball
  with both libraries, `release-manifest.json`, `SHA256SUMS`, banner. Built, signed, verified and
  published by hand with GitHub Actions disabled (0 workflow runs); the repository and both
  libraries are public (GPL-3.0-only; libraries Apache-2.0).
- **Brand identity:** final ([brand](../design/brand.md)); design foundations in [`design/`](../../design/README.md).
- **Last updated:** session 15 (empty states rebuilt into v0.7.0, `version_code` 9), branch
  `fix/empty-state-shapes` merged into `main`; the tag `v0.7.0` and the release were moved to that
  merge by owner decision.

## Session 15 (v0.7.0 empty states, same release)

Record: [session-15-v0.7.0-empty-states.md](session-15-v0.7.0-empty-states.md). Version `0.7.0`,
`version_code` 9.

| Area | Status | Evidence |
|---|---|---|
| Expressive empty and error states | PASS (emulator, tests) | `EmptyStateTest`; screenshots in `build/deliverables/v0.7.0/empty-states-rebuild/screenshots/` |
| Light, dark, AMOLED, Material You, font scale 2.0, 720x1280 | PASS (emulator) | Same folder |
| OnePlus 15 | NOT VERIFIED | Not connected |

## Session 13 (v0.7.0 product polish)

Record: [session-13-v0.7.0-polish.md](session-13-v0.7.0-polish.md). Version unchanged (`0.7.0`, `version_code` 8).

| Area | Status | Evidence |
|---|---|---|
| Explore reselect | PASS (emulator, tests) | `ExploreReselectTest`, `AppNavigatorExploreReselectTest`; `session-13/qa/screenshots/reselect-*.png` |
| AMOLED | PASS (emulator, tests) | `#000000` measured, no light frame on cold start; `AmoledThemeTest` |
| Ripple containment | PASS (emulator) | Before/after pixel measurements, `session-13/qa/ripple/` |
| About, privacy policy, licences | PASS | `LicenceAssetsTest`, `AboutContentTest`; licence texts were missing from the APK before this session |
| Store screenshots | PASS | `design/marketing/store/`; Chromium vs resvg 0.03 % |
| Preflight full on `cfa6cfc` | PASS (READY) | `build/preflight/cfa6cfc53a18/report.txt` |
| Instrumented suite (API 37) | PASS | 137 cases: 136 PASS, 1 SKIPPED |
| OnePlus 15 finger checks | NOT VERIFIED | Not connected; list in `session-13/reports/qa-report.md` |
| Release readiness | BLOCKED (owner decisions) | R-02, Alpha Coders images in the promo, licence, key, visibility: `session-13/reports/distribution-review.md` |

## Session 12 (v0.7.0 final release candidate)

Record: [session-12-v0.7.0-rc.md](session-12-v0.7.0-rc.md). Version unchanged (`0.7.0`, `version_code` 8).

| Area | Status | Evidence |
|---|---|---|
| RC-02 predictive back (slow and held gestures) | PASS (emulator) | Matrix 26/26, instrumented popup test; `session-12/reports/predictive-back-regression.md` |
| RC-02 on the OnePlus 15 | NOT VERIFIED | Not connected; finger-test script in the report |
| RC-01 favourite heart | PASS | Unit and instrumented tests; before/after comparisons |
| RC-03 one chip height | PASS | `FilterRowGeometryTest` (36 dp, font scales 1.3 and 2.0) |
| Instrumented suite (API 37) | PASS | 136 cases: 135 PASS, 1 SKIPPED (pre-existing) |
| Release readiness | BLOCKED (owner decisions) | Licence, production key, public submodules: `session-12/reports/release-readiness.md` |

## Session 11.1 (launch animation for v0.7.0)

Record: [session-11.1-splash.md](session-11.1-splash.md). Version unchanged (`0.7.0`, `version_code` 8).

| Area | Status | Evidence |
|---|---|---|
| Approved launch fan as the native splash (API 31+ animated, 29-30 still), no icon background | PASS | Emulator API 37 recordings; `check_design_assets.py` guard |
| Final pose and motion match the approved preview | PASS | `build/deliverables/v0.7.0/session-11.1-splash/screenshots/comparison-*.png` |
| Exit transition (200 ms, deferred one frame); no bare frame with animations removed | PASS | Exit comparison in `reports/splash-report.md` |
| Cold start time | PASS | Median `TotalTime` 250 / 251.5 ms (before 248.5 / 251) |
| Validation APK `session-11.1-splash/validation/app-0.7.0.apk` (SHA-256 `d741a8be…e58635`, commit `d618294`) | PASS | Verified, installed over the session-11 build |
| Android 10/11 fallback on a device | NOT VERIFIED | No API 29/30 image |
| OnePlus 15 | NOT APPLICABLE | Not connected; checklist in the record |

## Session 11 (v0.7.0, first public release candidate)

Record: [session-11-v0.7.0.md](session-11-v0.7.0.md). Version `0.7.0`, `version_code` 8.
Providers offered: Wallhaven and Alpha Coders; DeviantArt paused (D-1102).

| Area | Status | Evidence |
|---|---|---|
| UX-01..UX-12 | PASS (UX-03 feel and Alpha Coders live flows to be checked by the owner) | [session record](session-11-v0.7.0.md), `build/deliverables/v0.7.0/reports/qa-report.md` |
| UX-02 cold-cache viewer: no wrong-scale frame | PASS | 9 recorded runs, frame RMSE method in the QA report |
| Hidden tags (schema v6, ADR-0029) | PASS | Engine, ViewModel and instrumented tests; emulator flows |
| Independent review: 1 P1, 4 P2, 5 P3 | Fixed | `9df5984`, `9e9504a` |
| Rust tests 396; Kotlin unit 669; motion library 82; lintRelease 0 errors | PASS | Local runs on `af4a592` |
| Instrumented tests | PASS | 127/128 on API 37; the opt-in live download E2E is skipped by its assumption |
| `scripts/ci/preflight.sh full` | PASS | READY on `af4a592` (emulator-5554) |
| Validation APK `app-0.7.0.apk` (SHA-256 `99d41dc4…efeaa`) | PASS | Verified; upgrade over 0.6.0 keeps the library; first run on a clean AVD |
| Unsigned production APK (SHA-256 `0997389c…0970c`) | PASS | Minified, not debuggable, starts (scratch debug-signed copy on an emulator only) |
| DeviantArt absent from release builds, no OAuth entry point | PASS | `aapt2 dump xmltree`: no `OAuthRedirectActivity`, no BROWSABLE filter |
| Predictive back on device | NOT VERIFIED | Code and tests unchanged; adb gesture injection too slow |
| Alpha Coders live checks | NOT VERIFIED | No key on emulators by design |
| Physical OnePlus | NOT APPLICABLE | Not connected |
| Publication (tag, release, signing, licence, public repository) | BLOCKED | Owner decisions D1–D4 in `reports/distribution-readiness.md` |

## Session 10 (MVP finalization, disk cleanup, DeviantArt sign-in)

Record: [session-10-mvp-finalization.md](session-10-mvp-finalization.md). Version unchanged
(`0.6.0`, `version_code` 7). DeviantArt content stays closed; its sign-in is testable in debug
and review builds only (D-1001).

| Area | Status | Evidence |
|---|---|---|
| Disk cleanup: free space 23 → 43 GB, repository 49 → 2.0 GB, nothing protected touched | PASS | [disk maintenance](../engineering/disk-maintenance.md) |
| DeviantArt client 86723: authorize accepted, PKCE S256 enforced, wrong redirect refused | PASS | Live probes, [deviantart](../providers/deviantart.md#session-10-gaps-fixed-and-live-checks) |
| OAuth-01..06 fixes | PASS (tests and emulator) | [session record](session-10-mvp-finalization.md#device-checks) |
| Real DeviantArt sign-in (owner's account), restore after relaunch, disconnect, no secrets in logcat | PASS | Session 10.1 on the review build, [deviantart](../providers/deviantart.md#session-10-gaps-fixed-and-live-checks) |
| Token refresh and revocation against the real server | NOT VERIFIED | Engine tests only; refresh needs the token to age one hour |
| DeviantArt content (browse, downloads) | BLOCKED | Licence permission (R-04) |
| Explore: 8 dp above and below the chips | PASS | Emulator measurements, `build/qa/session-10/explore-spacing/` |
| Rust fmt, clippy, tests; Kotlin unit (545); lint (0 errors) | PASS | Preflight run on `d8c8d4e` |
| `scripts/ci/preflight.sh full` | PASS | READY on `40f0f2a` (emulator-5554) |
| Review APK deliverables for session 10 | PASS | `build/deliverables/v0.6.0/session-10/` (SHA-256 `a6f05724…9237`, commit `40f0f2a`); installed as an upgrade; only `.review` receives the redirect while its flow is pending with `.dev` installed |
| Instrumented tests | PASS | 120/121 on API 37; the opt-in live download E2E is skipped by its assumption, as in session 09 |
| Physical OnePlus | NOT APPLICABLE | Not connected |
| Independent review (0 P0, 0 P1, 1 P2, 4 P3) | Fixed | [session record](session-10-mvp-finalization.md#independent-review) |

## Session 09 (v0.6.0: discovery fixes, gated DeviantArt, extracted libraries)

Record: [session-09-v0.6.0.md](session-09-v0.6.0.md). Version `0.6.0`, `version_code` 7.
Providers offered: Wallhaven and Alpha Coders, one at a time. DeviantArt is implemented and
tested but not offered (D-0601).

| Area | Status | Evidence |
|---|---|---|
| UX-01 Explore with "Fits my screen" fills without "Scan more" (D-0603) | PASS | Live measurement and emulator captures, [session record](session-09-v0.6.0.md#root-cause-of-ux-01) |
| UX-02 drawer icons filled-first, same geometry | PASS | `build/qa/v0.6.0/after/drawer-before-after.png` |
| Retry for a retired provider's verified download | PASS | `downloads_flow`, `DownloadsViewModelTest` |
| Upgrade 0.5.0 → 0.6.0 keeps every favourite, collection and download | PASS | Emulator API 37 |
| DeviantArt OAuth 2.1 + PKCE provider (gate closed) | PASS (tests) / BLOCKED (use) | 39 DeviantArt tests; licence, issue #388 and `client_id` (D-0601) |
| Libraries extracted, Actions off, zero runs, pinned submodules (D-0602) | PASS | [session record](session-09-v0.6.0.md#library-repositories) |
| Rust: fmt, clippy `-D warnings`, workspace tests | PASS | 357 tests |
| Android: `:app` unit tests, lint, instrumented; library unit tests | PASS | 533; instrumented 120/121 (1 opt-in live E2E skipped by design); Fluent 13, motion 64 |
| `scripts/ci/preflight.sh full` | PASS | READY on `ccdc8ad` (start-up crash of the minified build found by its smoke and fixed) |
| Independent review (0 P0, 1 P1, 4 P2, 5 P3) | Fixed or documented | [session record](session-09-v0.6.0.md#independent-review) |
| Remote CI with private submodules | BLOCKED | Needs a read-only credential ([library integration](../architecture/library-integration.md#future-ci)) |
| Physical OnePlus install | NOT APPLICABLE | Not connected in this session |

## Session 08 (v0.5.0: provider consolidation and expressive UX polish)

Record: [session-08-v0.5.0.md](session-08-v0.5.0.md). Version `0.5.0`, `version_code` 6. Two
providers, one at a time: Wallhaven and Alpha Coders. NASA SVS, Wallpapers.com, ArtPexels and
NexWall are retired (D-0501) without losing favourites, collections, downloads or history.
DeviantArt stays BLOCKED_PENDING_PERMISSION (D-0502).

| Area | Status | Evidence |
|---|---|---|
| Upgrade 0.4.0 → 0.5.0 keeps 5 favourites, 1 collection, 4 downloads from 5 providers; retired items open | PASS | Emulator API 37, `build/qa/v0.5.0/after/` |
| R01 drawer rows from the first frame; scrim, back and shortcuts | PASS | `r01-drawer.mp4`, `drawer-after-frames.png`, `final/r01-summary.png` |
| R02 favourite: same geometry on and off | PASS | `heart-compare.png`, `final/heart-final-compare.png` |
| R03–R05 Library swipe, tab taps, scroll kept | PASS | `r03-r04-library-swipe-tap.mp4`, `final/r03-r05-library-final.mp4`, `s1.txt`/`s2.txt` |
| R06 Library → detail/collection → predictive back | PASS | `r06-library-detail-back.mp4`, `final/r06-summary.png` |
| R07 light, dark, Material You; offline; font scale 1.3 | PASS | `final/r07-summary.png`, `final/offline-largetext-summary.png` |
| DeviantArt integration | BLOCKED | D-0502 (licence wording, issue #388, no owner `client_id`) |
| Rust: fmt, clippy `-D warnings`, workspace tests | PASS | 301 tests |
| Android: unit, lint, instrumented | PASS | See [session record](session-08-v0.5.0.md); 1 opt-in live E2E skipped by design |
| Independent review (1 P1, 1 P2, 4 P3) and two UI audits (14/20, then 15/20) | Fixed or documented | [session record](session-08-v0.5.0.md#independent-review) |
| Physical OnePlus install | NOT APPLICABLE | Not connected in this session |

## Session 07 (v0.4.0: provider expansion and catalogue cleanup)

Record: [session-07-v0.4.0.md](session-07-v0.4.0.md). Version `0.4.0`, `version_code` 5. Six
providers, one at a time: Wallhaven, Alpha Coders, NASA SVS, Wallpapers.com, ArtPexels and
NexWall. CalyxOS Wallpapers is retired ([calyxos](../providers/calyxos.md)); its favourites,
collections, downloads and history stay in the library. Downloads are offered only where the
provider's terms authorise them ([licence audit](../providers/license-audit.md)).

| Area | Status | Evidence |
|---|---|---|
| E01 first run after upgrade: drawer with 6 providers, no CalyxOS, statuses per provider | PASS | Emulator API 37, `build/qa/v0.4.0/after/drawer-*.png` |
| E02 Wallpapers.com: daily pick, keyword search ("mountain"), detail without download, "Open page", licence "stated on the wallpaper page", credit | PASS | `explore-wallpapers-com.png`, `search-wallpapers-com-mountain.png`, `detail-wallpapers-com-*-final.png` |
| E03 ArtPexels without a key: "API key required", no request | PASS | `explore-artpexels-nokey.png` |
| E03 ArtPexels with a key (live) | BLOCKED | No owner key in this session; fixture tests cover search, paging, 401/403/404/429/500, timeout, empty, incomplete JSON |
| E04 NexWall keyless preview: demo feed, banner, sort/filter hint, Search asks for the key, detail "viewing only" | PASS | `compare-nexwall-preview.png`, `detail-nexwall.png`, `provider-settings-nexwall-1.png` |
| E04 NexWall with a key (live) | BLOCKED | No owner key; fixture tests cover search, quota headers, 404 withdrawal, Bearer scoped to the API host |
| E05 provider switching keeps each feed's state | PASS | `explore-wallhaven-back.png` |
| E06/E07 shared library and migration from v0.3.0: CalyxOS favourite, mixed collection "from 3 providers", downloads kept, CalyxOS file hashes identical, failed CalyxOS download offers only "Remove from list" | PASS | `library-*.png`, `detail-calyxos-*.png`, `collection-qa-mixed.png`, `calyxos-hashes.txt` |
| E08 Settings filled-first icons, light, dark and Material You (before/after) | PASS | `compare-settings-*.png`, `compare-materialyou.png` |
| E09 navigation drawer → explore → detail → back; E10 Wallhaven detail still offers Download | PASS | `detail-wallhaven.png` |
| No credentials in logcat | PASS | `adb logcat -d` grep for Bearer/api_key/X-API-Key: none |
| Rust: fmt, clippy `-D warnings`, 466 tests | PASS | Local runs |
| Android: unit 517 + lint; instrumented 110 (1 opt-in live E2E skipped by design) | PASS | Local runs (API 37 emulator, `.dev` package) |
| `scripts/ci/preflight.sh full` | READY | `build/preflight/<sha>/report.txt` |
| Independent review: 0 P0, 4 P1, 4 P2, 6 P3 | P0/P1 fixed; P2 fixed except the in-memory NexWall demo budget (documented); P3 fixed except the downgrade note (documented) | [session record](session-07-v0.4.0.md#independent-review) |
| Physical OnePlus install | NOT APPLICABLE | Not connected in this session |

Known limitations: the NexWall demo budget lives in memory (cold starts can reach the server's
30/day); a database opened by 0.4.0 is refused by 0.3.x (no downgrade); Wallpapers.com and
ArtPexels downloads wait for written permission (OQ-015, OQ-017); "temporarily unavailable"
provider status is not implemented.

## Session 06 (v0.3.0: curated catalogues and colour discovery)

Record: [session-06-v0.3.0.md](session-06-v0.3.0.md). Version `0.3.0`, `version_code` 4. Four
providers, one at a time: Wallhaven, Alpha Coders, CalyxOS Wallpapers (207 items, 3 collections)
and NASA SVS (60 items, 6 collections), the last two over embedded, versioned indexes that work
offline and refresh only on request.

| Area | Status | Evidence |
|---|---|---|
| CalyxOS: explore, collections (16/174/17), detail credits (author, CC BY-SA link, changes), tones, palette, download 3060×2048 JPEG matching the index | PASS | Emulator API 37, `build/qa/v0.3.0/03`–`12` |
| NASA SVS: collections, Cosmic page, credit "NASA/JPL-Caltech/UCLA", public domain, "Not endorsed by NASA", download 1080×1920 PNG (3,090,481 bytes) | PASS | `14`–`19` |
| Library across providers: favourites (CalyxOS, NASA, Wallhaven) and a personal collection "from 3 providers" after restart; schema v2→v3 upgrade kept existing data | PASS | `20`, `21` |
| Offline: catalogue browse and search, offline download fails clearly ("You're offline"), retry online succeeds | PASS | `22`–`29` |
| Palette search Any vs Full palette (Full a subset), saved palettes across restart, Wallhaven palette labelled as refining loaded results (search form and feed chip) | PASS | `33`–`38`, `55` |
| Tones: AMOLED + portrait returns the 2 items the index predicts | PASS | `53` |
| Catalogue card and "Check for updates": CalyxOS and NASA up to date (versions unchanged after the fix) | PASS | `40`–`42` |
| Navigation: collections → grid → detail → pager, back and predictive back to the grid | PASS | `49`, `recordings/e10-nasa-collections-back.mp4` |
| Light, dark, Material You; open a download in Android (Google Photos) | PASS | `43`–`48`, `54` |
| Regressions: Wallhaven zoom, pager, swipe-up; Alpha Coders without key | PASS | `50`–`52` |
| Rust: fmt, clippy `-D warnings`, 338 tests | PASS | Local runs |
| Android: unit 456 (app) + lint; instrumented 100 incl. the real download E2E (API 37) | PASS | Local runs |
| Clean checkout builds (catalogue builder module was hidden by `build/` in `.gitignore`; renamed `builder/`) | PASS after fix | Clean worktree `cargo check --workspace --all-targets` |
| Performance: index load < 1 ms, search 0.005–0.4 ms (desktop release); APK 24.0 MB (22.0 MB in 0.2.0, catalogue JSON 283 KB) | PASS | Scratch benchmark, build manifest |
| Licence audit: 267 items, 0 unknown licences, every CC item has a deed link; 26 CalyxOS items without an author in the source, shown as "Author not stated by the source" | PASS | Index inventory, [calyxos](../providers/calyxos.md) |
| Independent review: 1 P0, 2 P1, 4 P2, 7 P3 | P0/P1/P2 fixed; P3 fixed except two recorded below | Session record |
| NASA SVS after the science.nasa.gov migration (2026-12-16) | NOT STARTED | Next session |
| Physical OnePlus install | NOT APPLICABLE | Not connected in this session |

Known limitations: tones-v1 thresholds are uncalibrated (96 of 207 CalyxOS items Monochrome);
greys pass the 0.10 OKLab bound; a refreshed item that loses every tone keeps the old tones in
library snapshots; saved palette names are unique ignoring ASCII case only (`COLLATE NOCASE`);
the viewer does not retry a failed full-resolution load when the connection returns.

## Session 05.3 (viewer motion refinement, still 0.2.0)

Record: [session-05.3-motion-refinement.md](session-05.3-motion-refinement.md). Viewer open and
close take 300 ms with `Emphasized`; a held predictive back follows the finger directly; a
cancelled one springs back from where it was released (it froze, then snapped, before); a
committed one continues from the same position into the tile.

| Area | Status | Evidence |
|---|---|---|
| Cancel freeze and snap: cause (platform progress drop plus Navigation 3 seek/snap) and fix | PASS | Per-frame log, recordings `motion-final/2`, `4`, `7` |
| Predictive back without platform progress (OnePlus 15, ColorOS 17): layer diagnosis and behaviour-based peek fallback | PASS | Real-finger logs on the phone (hold, cancel, commit, flick), emulator API 37 unchanged; see session record |
| Held at 10/25/50/75 %, commit from several positions, back and forth, repeated cancels | PASS | Screenshots and recordings `motion-final/` |
| Unit (app 383, motion 33), lint | PASS | Local runs |
| Back gesture started during the first ~200 ms of the opening | Known limitation, pre-existing | Reproduced on `4727ee7` |
| One-frame glitch when the original replaces the preview | Open, pre-existing | Same pattern in `recordings/s052/` |

## Session 05.2 (viewer navigation, still 0.2.0)

Record: [session-05.2-viewer-navigation.md](session-05.2-viewer-navigation.md). Predictive back is
now proportional to the gesture, the viewer image has one surface (no overlay swap, which caused the
cold-cache vertical shift), and the viewer pages horizontally through the session that opened it.

| Area | Status | Evidence |
|---|---|---|
| Root cause of the cold-cache shift (carrier vs zoomable layer, different decode sizes) | PASS | Emulator API 37 per-frame log (diagnostics removed) |
| `SharedImageFlight`, proportional predictive back, cancel | PASS | Emulator, several gesture positions |
| Pager and sequences: Explore, colour Results, Favourites, Collections | PASS | Emulator recordings `s052` |
| Pager and sequences: Downloads, tag and similar Results; Alpha Coders | PASS (unit only); Alpha Coders BLOCKED on device (no key in the review install) | Not exercised on the emulator |
| Unit (app 383, motion 26, icons 6), instrumented (94 incl. download E2E), lint, preflight full | PASS / READY | Local runs on API 37, `2dd58aa` |
| Independent audit: 1 P1, 4 P2, 2 P3 | Fixed | Session record, audit table |

Supersedes the 05.1 hero stand-in fix and its predictive-back limitation (below).

## Session 05.1 (detail viewer stabilization, still 0.2.0)

v0.2.0 is not published, so the fixes stay in the 0.2.0 review cycle (version name and code
unchanged). Verified root causes and fixes:

| Problem | Verified root cause | Fix | Evidence |
|---|---|---|---|
| Detail toolbar ignored Material You and light/dark | `OnImageTheme` wrapped the whole detail in the static dark palette (`AppPalette.darkScheme`) | Removed; detail inherits the app scheme (approved or dynamic, light or dark); only on-image text and scrims keep on-image roles | Screenshots of 4 theme combinations on API 37 |
| Low-resolution, cropped flash when a predictive back starts and when it is cancelled | The hero was a `sharedElement` on the full-screen viewer box: during a pop it draws only the target (the grid thumbnail, `Crop`) re-laid out full screen | Hero is now `heroBounds` (crossfade) on a stand-in sized to the fitted image (thumbnail, preview, original; layers only stack up); the zoomable layer stays full screen, hidden, not disposed, during transitions | Before/after recordings: open, cancel x2, commit, cached and on a throttled network |
| First full-resolution load | Not reproduced as a geometry jump: frame diffs on a first open show only a sharpness change. The preview-to-original swap now keeps the fitted geometry (stand-in under the zoomable layer, original placeholder) and the visible layer never regresses | Same change; `ViewerLayersTest` | Recording of a first open (fresh install) |
| Swipe up for details | New | `Modifier.swipeUpToOpen` on the viewer (72 dp or 1000 dp/s, disabled while zoomed), same info sheet, a11y action | `SwipeUpRulesTest`, `SwipeUpGestureTest`, recordings |
| Double tap did nothing on small images | `zoomTo()` takes a factor of the original size | Target is the fitted scale x 2.5 | `WallpaperViewerTest` |

Independent audit (read-only reviewer): no P0; 1 P1 (original-retry chip unreadable in the light
theme), 2 P2 (stand-in overdraw at rest; hero registered a frame late) and the P3 items (progress
colours, per-frame recomposition while zooming, weak tests) were fixed. Open P3: the swipe
detector stays enabled during the exit animation (a swipe there opens nothing visible). QA
recordings also caught a regression of the first fix (zoom invisible after a cancelled predictive
back: a stale visibility transition kept the zoomable layer hidden), fixed by reading the shared
scope's `isTransitionActive`.

Evidence: `build/qa/v0.2.0-s051/` (repro and after recordings), deliverables in
`build/deliverables/v0.2.0/`. Instrumented suite on API 37: 87 run, 86 pass, 1 opt-in live E2E
skipped.

## Session 05 (v0.2.0)

Plan, contracts, team scopes, issue matrix and per-step evidence:
[session-05-v0.2.0.md](session-05-v0.2.0.md). Local deliverables (not in Git):
`build/deliverables/v0.2.0/` with `qa-report.md`.

| Area | Status | Evidence |
|---|---|---|
| Contracts, schema v2, bridge (10 new methods) | PASS | Golden fixtures regenerated and verified from Kotlin (`ContractFixturesTest`) |
| Alpha Coders provider (API 4.0, personal key, quota, cap, catalogues, tags, random) | PASS with fixtures; live browse NOT EXERCISED | 22 Rust suites, 267 tests; live check only with an invalid key (rejected as expected); no real key available |
| UX-01..UX-09 | PASS | Emulator screenshots API 37 and API 31 (en/es, dark/light); matrix in the session record |
| Independent audits (engine D1, app D2) | PASS | No P0; all P1/P2 and visible P3 fixed with regression tests (`381add8`, `83aa03d`) |
| Kotlin unit tests, lint | PASS | 355 unit tests, 0 failures; `lintDebug` clean |
| Instrumented tests (API 37 emulator) | PASS | 83 run: 82 pass, 1 opt-in live E2E skipped by assumption |
| `scripts/ci/preflight.sh full` | PASS | READY on the final session SHA (see the session record) |
| Review APK `0.2.0-review` (code 3) | PASS | `build/deliverables/v0.2.0/`, verified by `verify_apk.py`; installed over v0.1.0 data on API 37 and on API 31 |
| R-02 Alpha Coders terms | BLOCKED | Owner must read the terms (HTTP 403 to automated clients, re-checked 2026-12-14); publication blocked |
| API 29/30 visual check | BLOCKED | No local system image |

## Session 04 (native Android migration)

Plan, contracts and per-step evidence: [session-04-native-migration.md](session-04-native-migration.md).
Feature parity with the Flutter app: [parity-matrix.md](parity-matrix.md) (a row is PASS only when
exercised).

| Area | Status | Evidence |
|---|---|---|
| Gradle project, version catalog, Rust build from Gradle | PASS | `./gradlew -PskipNative=true :app:assembleDebug :samples:motion-playground:assembleDebug` (session 04 log) |
| JNI bridge (`engine_jni`) and golden fixtures | PASS | cargo fmt/clippy/test (149 tests); 53 fixtures verified from Kotlin |
| Design system, Fluent icons library, motion library | PASS | 15, 6 and 18 unit tests (+ 8 instrumented for motion) per session 04 |
| Platform adapters (MediaStore, Keystore, locale, connectivity) | PASS | 7 unit + 11 instrumented on the emulator |
| Features: Explore, Search + colour wheel, Detail + downloads, Library, Collections, Settings, About | Implemented; per-feature unit/instrumented tests PASS | Counts in the session 04 progress table; verified against live Wallhaven on the emulator |
| Integration (all destinations wired, Search to Explore handoff) | PASS | `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` green; manual run with screenshots in `build/qa/integration/` (local, ignored) |
| QA (E2E E01-E20, visual, motion, performance, parity matrix) | IN PROGRESS | Findings are fixed by the orchestrator; no PASS is claimed for rows without evidence |
| Local APK review build | IN PROGRESS | `build/qa/review_build.log` (local) |
| Flutter removal | NOT STARTED | [flutter-removal-plan](flutter-removal-plan.md) |
| v0.1.0 candidate preparation (release docs, changelog, signing) | NOT STARTED | Owner actions OQ-002 and OQ-003 still open |

## Session 02 (v0.1.0 MVP, Flutter implementation, history)

The rows below describe the Flutter implementation that session 04 replaces; they are kept as
historical evidence.

| Area | Status | Evidence |
|---|---|---|
| Rust engine (storage, Wallhaven, pagination, downloads, cache, colours, fit) | PASS | `run_checks.sh rust`: fmt, clippy `-D warnings`, 124 tests, FRB codegen check |
| Flutter app (Explore, Search, Colours, Details, Library, Settings, Provider settings, About; en/es) | PASS | `run_checks.sh flutter`: format, analyze `--fatal-infos`, 238 tests |
| Architecture (product-agnostic naming, layers, no feature cycles) | PASS | `scripts/validation/check_architecture.py` in the infra gate |
| Infra checks | PASS | `run_infra_checks.sh`: 12 checks, 302 Python tests |
| Android lint | PASS | `run_checks.sh android-lint` (release configuration) |
| Review APK | PASS | `verify_apk.py`: `io.github.bruno0416.wallhub.review`, `0.1.0-review`, ABIs arm64-v8a + x86_64, minSdk 29, debug certificate (not distributable) |
| Emulator E2E (API 37, x86_64, live Wallhaven, bounded) | PASS with notes | E01–E13 in the owner report; E08 (cancel) and E13 (cache security) verified by automated tests and audit, not by hand on the device |
| Pre-release audit | PASS | No P0/P1; P2 fixed; accepted items in [roadmap v0.1.0](../roadmap/v0.1.0.md#known-limitations-pre-release-audit) |
| Release `v0.1.0`, tag, promotion to `main` | NOT STARTED | Waits for owner review; production signing key (OQ-003) and automation app (OQ-002) still open |

## Session 01 phases

| Phase | Status | Evidence | Pending |
|---|---|---|---|
| P0 Audit and repository | PASS | Private repo `Bruno0416/wallhub`; `main` (bootstrap `ef2b744`), `candidate` | — |
| P1 Governance | PASS | PR #1 squash-merged into `candidate` (`203737e`) | — |
| P2 Documentation and architecture | PASS | PR #2 (`a29920a`); audit fixes on `fix/p4-audit` | — |
| P3 CI/CD | PASS (bootstrap scope) | PR #3 (`b9c34d4`), fix PR #4 (`882e8d3`); app-mode jobs untested until app code exists | GitHub App, signing key |
| P4 Infrastructure audit | PASS with BLOCKED items | [audit-session-01.md](audit-session-01.md) | See audit "Blocked" |
| P5 Logo round 1 | PASS | PR #8 (`20861af`), five candidates | — |
| P6 Logo refinement | PASS | Round 02 PR #9 (`4408fb5`), round 03 PR #10 (`acc5797`); owner approved E / p3 | — |
| P7 Visual identity and design foundations | PASS | Branch `design/final-identity`: logo system, tokens, Android icon and splash, marketing, graphic language, components, product studies, motion; [decision record](../design/brand-decision-record.md) | Social preview upload (manual, owner) |
| P8 Final audit and handoff | PASS | Infra checks all PASS (see below); [next-session.md](next-session.md) | — |

## Integration history

| PR | Into | Result | Commit |
|---|---|---|---|
| #1 governance | `candidate` | squash | `203737e` |
| #2 documentation | `candidate` | squash | `a29920a` |
| #3 CI/CD | `candidate` | squash | `b9c34d4` |
| #4 promote-job condition fix | `candidate` | squash | `882e8d3` |
| #5 negative test (broken link) | `candidate` | blocked by gate, closed unmerged | — |
| #6 promotion `candidate` → `main` | `main` | merge commit | `46e822d` |
| #7 P4 audit fixes | `candidate` | squash | `59bbcee` |
| #8 logo round 01 | `candidate` | squash | `20861af` |
| #9 logo round 02 | `candidate` | squash | `4408fb5` |
| #10 logo round 03 | `candidate` | squash | `acc5797` |
| #11 final identity and design system | `candidate` | squash | `5dad557` |
| #12 v0.1.0 MVP | `candidate` | open, awaiting owner review | — |

Promotion `candidate` → `main` stays **BLOCKED** by design until the automation GitHub App exists
(OQ-002): the promote job reports "automation app not configured" and `main` remains at `46e822d`.

## Last local verification (design/final-identity)

`bash scripts/ci/run_infra_checks.sh`: actionlint, shellcheck (14 files), compileall, workflow
policy, project mode, docs links, agent files, roadmap, design assets (including the asset
manifest), secret scan and 284 unit tests: all PASS. `design/tools/tokens_build.py --check`:
light, dark and AMOLED 71 PASS / 0 FAIL / 6 EXEMPT. Master `design/brand/logos/symbol.svg`
verified identical to `acc5797:design/brand/rounds/round-03/E/p3/symbol.svg` (root size only).

## Owner actions pending

See [open-questions.md](open-questions.md) (OQ-001 applicationId, OQ-002 automation GitHub App,
OQ-003 signing key). OQ-010 (logo) is closed. Social preview image: manual upload
([steps](../../design/marketing/github/README.md#social-preview-manual-step-owner)).
