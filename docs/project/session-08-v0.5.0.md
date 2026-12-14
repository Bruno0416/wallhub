# Session 08 — v0.5.0: provider consolidation and expressive UX polish

Branch `feat/v0.5.0` (local; no push, no PR, no GitHub Actions). Version `0.5.0`,
`version_code` 6. Status vocabulary as in [status.md](status.md).

## Scope

1. Keep Wallhaven and Alpha Coders; retire NASA SVS, Wallpapers.com, ArtPexels and NexWall
   without losing personal data (CalyxOS stays retired) — decision D-0501.
2. DeviantArt as the third provider only if its terms allow it — gate result D-0502.
3. Navigation drawer: provider rows present from the first frame of the opening.
4. Favourite button: one geometry and one optical heart size in both states, natural animation,
   one shared component.
5. Library: swipe between Favourites, Collections and Downloads with an indicator that follows the
   drag — D-0503.
6. UI and motion polish with the Impeccable and UI UX Pro Max skills (two review passes).

## Results

| Item | Status | Evidence |
|---|---|---|
| Retirement migration (schema v5, flags only; favourites, folders, downloads, history kept) | PASS | `storage_v5` tests; 0.4.0 → 0.5.0 upgrade on the emulator kept 5 favourites, 1 collection, 4 downloads (`build/qa/v0.5.0/after/library-favourites.png`) |
| Saved items of retired providers open without a crash; NexWall shows no image | PASS | `detail-calyxos-from-library.png`, `detail-nexwall-retired.png`; no `FATAL EXCEPTION` in logcat |
| Dead code removed (catalogue machinery, `catalog_builder`, tone classifier, short-lived cache, 3 bridge methods, Kotlin catalogue feature) | PASS | Commit `20180e7`; bridge 57 methods |
| DeviantArt | BLOCKED | D-0502: licence wording ("solely … to access Sta.sh"), issue #388 unanswered, no owner `client_id`; no code |
| Drawer rows from the first frame (root cause: rows were read when the open animation ended) | PASS | `before/drawer-before-frames.png` vs `after/drawer-after-frames.png`; `DrawerViewModelTest` |
| Favourite toggle geometry (root cause: the glass was drawn over the 48 dp touch target, the on disc over 40 dp) | PASS | `after/heart-compare.png`, `after/final/heart-final-compare.png`; `FavouriteToggleTest` |
| Library swipe, tab taps, scroll kept, detail and predictive back | PASS | `after/r03-r04-library-swipe-tap.mp4`, `s1.txt`/`s2.txt`, `after/final/r06-summary.png`; `LibrarySectionsTest` (10) |
| Themes: light, dark, Material You (green seed) | PASS | `after/final/r07-summary.png` |
| Offline drawer, large text (font scale 1.3) | PASS | `after/final/offline-largetext-summary.png` |

## Checks

| Check | Status | Result |
|---|---|---|
| Rust fmt, clippy `-D warnings`, `cargo test --workspace` | PASS | 301 tests, 0 failed |
| Android unit tests (`:app`, `:libraries:motion`) and lint | PASS | 548 tests, 0 failed; lint without errors |
| Instrumented tests (emulator API 37, `.dev` package) | PASS | 121 run: 120 passed, 1 opt-in live E2E skipped by design (assumption) |
| `scripts/ci/preflight.sh full` | READY | `build/preflight/<sha>/report.txt` |

## Root causes and fixes

| Problem | Root cause | Fix |
|---|---|---|
| Drawer opened empty, then rows popped in | Rows loaded in a `LaunchedEffect` keyed on `currentValue == Open`, i.e. after the animation | ViewModel reads rows at start-up; refresh keyed on `targetValue`; equal states do not recompose |
| Heart circle larger when off | `frostedGlass` sat in the outer modifier before `IconButton`'s minimum touch size | `FavouriteToggle`: fixed 48 dp target, 40 dp disc in both states, crossfade in a fixed box |
| Tab tap left a 1 px sliver of the middle page | Spring-driven `animateScrollToPage` across two pages stopped short | `animateToPageExactly` in `:libraries:motion` |
| Drawer shortcut from Explore showed Favourites | The first composition took the pending request as applied | Numbered one-off request consumed by the Library |
| Library lost its section, scroll and loaded lists after a visit to Explore | One decorated display stack: Navigation 3 cleared the state of entries outside it on every tab switch | Each tab stack decorated separately (`rememberDecoratedNavEntries`); hidden tabs keep state and ViewModels |
| Drawer did not close on a scrim tap; TalkBack's dismiss did nothing | `gesturesEnabled = false` also disables `onDismissRequest` | `gesturesEnabled = drawerState.isOpen`; `ModalDrawerSheet(drawerState)` for predictive back |
| Provider badge text about 3:1 on white images | Glass tint 0.42 instead of the approved `opacity.badgeBackdrop` 0.62 | `Opacity.BadgeBackdrop` |

## Skills used

- **Impeccable** (`impeccable context`, `craft-floor.md`, `audit.native.md`, `android.md`,
  `polish.md`, `animate.md`, `clarify.md`): first native audit 14/20 (2 P1, 8 P2, 3 P3); fixes in
  commits `5d5bc57` and `c700369`; second pass recorded below.
- **UI UX Pro Max** (`pro-rules.md` pre-delivery checklist, `quick-reference.md` §1, §2, §7, §9;
  `search.py` with `--stack jetpack-compose` and `--domain ux`): content-jump guidance (reserve
  space, stable container) applied to the drawer; touch, reduced-motion and label checks. The
  HorizontalPager query returned no database match; general guidance was labelled as fallback.
- Discarded because they would change the approved identity: removing the frosted glass, a border
  on the white "on" disc, changing the white disc with the red heart, cards or borders in the
  drawer. Deferred: adaptive navigation rail (out of scope for 0.5.0).

## Second UI review

Second Impeccable native audit and UI UX Pro Max checklist on the fixed build: 15/20
(accessibility 3, performance 3, theming 4, platform 3, adaptivity 2). Every first-pass fix was
confirmed. New findings fixed: tiles shrank under the finger when a scroll started and when the
heart was tapped (press feedback now follows the clickable's delayed `PressInteraction`, a new
`pressFeedback(interactionSource)` in `:libraries:motion`); a failed download without Retry said
"try again" (now says the source no longer allows saving); the scrim ignored taps while the
drawer was still opening; a stale string comment. Left as documented polish (P3): item animations
in the Collections grid and Downloads list, the badge falling back to the raw provider id before
names load. Not checked on device: font scale 2.0, landscape, narrow widths, a TalkBack walk.

## Independent review

A reviewer without session context read `c8825f9..HEAD`: 1 P1 (drawer shortcut from Explore landed
on the wrong section), 1 P2 (a verified download of a retired provider could never be committed and
its temp file was kept forever), 4 P3 (haptic on ignored taps, pulse on data load, favourite label
model, drawer refresh race). All fixed (`5d5bc57`, `a1a6393`, `c700369`) with regression tests.
The Rust retirement and upgrade path passed every check (no cascades, NexWall images never
fetched, no contract drift).

## Performance (emulator, API 37, software GPU)

| Scenario | Frames | Janky | p50 | p90 | p99 |
|---|---|---|---|---|---|
| Library: 4 swipes, 3 tab taps, 1 scroll | 335 | 2.99 % | 16 ms | 16 ms | 19 ms |
| Drawer: 5 open/close cycles | 345 | 3.19 % | 16 ms | 16 ms | 17 ms |

Raw output: `build/qa/v0.5.0/after/final/gfx-library.txt`, `gfx-drawer.txt`. The pager indicator
and the favourite animation read their progress only in layout/draw (no recomposition per frame).

## Known limitations

- A failed download of NASA SVS or CalyxOS whose file was verified before the upgrade can be
  published by the engine (commit-only retry), but the Downloads screen does not offer Retry for
  retired providers; exposing it needs a contract change.
- No adaptive navigation rail on medium and expanded widths.
