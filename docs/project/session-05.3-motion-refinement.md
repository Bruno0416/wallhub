# Session 05.3 — viewer motion refinement (still 0.2.0)

Scope: motion only. The hero transition between a grid tile and the wallpaper viewer, and the
predictive back that drives it. Engine, providers, SQLite, Search, Explore layout, Library,
Settings, visual identity and colours are unchanged. Local branch `feat/v0.2.0`; no push, no PR,
no GitHub Actions.

## Problems and verified causes

Measured on the emulator (API 37, 1080x2400) with a per-frame log of the flight state (removed
before commit) and per-frame analysis of screen recordings.

| Problem | Verified cause |
|---|---|
| Open and close felt slow | The viewer used the shared `WallpaperHero` token (400 ms) with `Emphasized`, and the hold of the source scene matched it. |
| Remainder after a released back felt mechanical | After release the flight followed the entry transition's linear tween: a constant-speed slide to the tile. |
| Cancel froze about 1.2 s, then jumped to the viewer | The platform drops the back progress to `0` as soon as the finger moves back toward the edge, and Navigation 3 seeks the transition there in one frame (`seekTo` with the new progress, then `snapTo` on release). The flight followed that transition, so it snapped; no frame was drawn in between. Present before this session too (baseline recording). |

## Changes

- `MotionTokens.Transition.ViewerFlight` = 300 ms (reduced motion: 150 ms crossfade). Used by the
  viewer flight and by the hold of the source scene (`AppNavHost`). `WallpaperHero` (400 ms) stays
  for the other heroes.
- `ViewerTransitionProgress` (motion library) separates four regimes: held gesture (gesture
  progress, direct; a jump of more than 0.15 animates with the responsive spring), cancel
  (responsive spring from the value and velocity on screen to `0`), commit (`Emphasized`
  continuation from the value on screen, timed by the navigation transition so it lands when
  navigation ends), and programmatic open or close (`Emphasized` over 300 ms). Contract:
  [motion library](../libraries/motion.md#sharedimageflight-tile-to-viewer).
- The app passes the dispatcher's gesture progress (`gestureProgress`) instead of a boolean. One
  back handler (Navigation 3); no restricted or internal API.
- `SharedImageRegistry`: only the anchor instance that published a key may withdraw it (a new
  instance of the same tile, at the same bounds, could lose its bounds to the old instance's
  dispose). Unit-tested; no visible bug was shown to depend on it.

## Final timings and curves

| Movement | Duration | Curve |
|---|---|---|
| Open (tap on tile) | 300 ms | `Emphasized` (0.2, 0, 0, 1) |
| Close (button or system back without gesture) | 300 ms | `Emphasized` |
| Held predictive back | follows the finger | gesture progress, 1:1 |
| Released and committed | rest of the 300 ms transition | `Emphasized` from the value on screen |
| Released and cancelled | spring, about 170 to 250 ms from 50 % | responsive spring (1400, damping 0.9) |
| Reduced motion | 150 ms | crossfade; cancel spring critically damped |

## Before and after (frames with motion, recordings)

| Scenario | Before (`2dd58aa` review build) | After |
|---|---|---|
| Open | about 295 to 383 ms | about 250 ms |
| Commit after holding at 50 % | about 250 ms, linear | about 200 ms, 12 frames, eased |
| Cancel after holding at 50 % | about 1250 ms with 3 frames (freeze, then snap) | about 250 ms, 14 frames, continuous |

Frame log of a cancel after the change: 0.405 → 0.355 → 0.256 → 0.165 → 0.101 → 0.055 → 0.028
→ 0.013 → 0.005 → 0 (one frame each, about 16 ms).

## Verification

| Check | Result |
|---|---|
| Held at 10 / 25 / 50 / 75 % (x = 115, 280, 560, 840 px) | PASS: geometry proportional; screenshots `screenshots/motion-final/` |
| Cancel from 25, 50 and 75 % | PASS: continuous return, viewer, zoom state and page kept |
| Commit from different positions (slow, fast fling, 50 %) | PASS: continues from the release position, one navigation |
| Finger back and forth, repeated cancels | PASS: follows both directions; no stuck state |
| Cold and warm cache open and back | PASS: no vertical shift during the flight or the gesture, original resolution kept (see the open finding below) |
| Tile not visible after paging | PASS: scale and fade fallback, never another wallpaper's tile |
| Unit (app 383, motion 33), lint (app debug, motion release) | PASS |
| Frame stats, review build, 15 transitions (`dumpsys gfxinfo`) | 862 frames, p50 16 ms, p90 17 ms, p95 20 ms, p99 32 ms, 8.7 % janky (4.6 % legacy), 0 missed vsync. Emulator; adb-injected input inflates the input-latency counter |

Recordings (not in Git): `build/deliverables/v0.2.0/recordings/motion-final/`.

## Predictive back without platform progress (OnePlus 15, ColorOS 17)

On a OnePlus 15 (CPH2749, Android 17 / SDK 37, ColorOS 17.0, gesture navigation, default
animation scales) the viewer did not move during a held back gesture; on the API 37 emulator it
follows the finger. Diagnosis with real finger gestures, layer by layer:

| Layer | API 37 emulator | OnePlus 15 / ColorOS 17 |
|---|---|---|
| A. Framework (`OnBackAnimationCallback`, plain Activity probe, no AndroidX) | `onBackStarted`, continuous `onBackProgressed` 0 to ~0.5, cancel or invoke | `onBackStarted` with real touch and edge, then only ~2 `onBackProgressed` at start and ~2 at release, all `progress = 0` with x frozen; cancel and invoke correct. No touches, focus or lifecycle events reach the window during a 19 s gesture |
| B. AndroidX navigationevent | `InProgress`, progress follows | `InProgress`, progress `0` throughout |
| C. Navigation 3 | seeks the transition | fraction stays `0`; nothing reset or discarded |
| D. Motion | follows | received `0`, applied `0`; programmatic 300 ms close on commit |

System logs (`ShellBackPreview`) show the same path for every app tested: `TYPE_CALLBACK`,
`dispatchOnBackStarted`, "Trigger back without dispatching to animator", then cancel or invoke.
ColorOS intercepts a 72 px strip at each edge in its own gesture window. First divergence: layer
A. targetSdk 35 behaves the same. No public API gives the app the finger position during the
gesture; gesture exclusion rects were rejected because they would add a competing back handler.

Fix (motion library, behaviour-based, no vendor checks): if a held gesture reports only zero
progress for 100 ms, the flight peeks to 0.33 in 140 ms; cancel springs back with the existing
responsive spring; commit continues from the value on screen; progress arriving later takes over
without a jump (`ViewerProgressMath.handoff`). Devices that report progress are unchanged.

Results:

- OnePlus, real finger (logs): long hold then cancel, peek 0.33 reached at 161 ms, smooth return
  to 0; hold and commit, continuation 0.33 to 1 with no frame jump over 0.2; short cancel, same as
  long; 140 ms flick commit, peek interrupted at 0.27 and continued to 1, one navigation each.
- API 37 emulator: continuous progress follows the finger exactly as before (no peek); with
  delayed progress, peek to 0.33 then hand-off 0.33 to 0.61 by finger, commit continued to 1.
- Remaining difference: on ColorOS the viewer does not follow the finger and does not react to
  crossing the threshold mid-gesture; it shows a fixed preview. The system's own edge arrow is
  still drawn by ColorOS.

## Known limitation

A back gesture started during the first ~200 ms of the opening flight shows the grid instead of
the shrinking viewer until release; the final state is correct (one navigation, tile restored).
Navigation 3 interrupts the running push with a seek, and the viewer scene, although composed
and drawing, is not visible. Reproduced on the build before this session (`4727ee7`), so it is
not a regression. Fixing it inside the app would need a second back handler, which the brief
rules out. A gesture started 300 ms or more after the tap behaves normally.

## Open finding (not introduced here)

When the original replaces the preview at rest, one frame (about 16 ms) can show the sharp
original drawn at a larger scale and lower position over the preview; the next frame is correct.
A frame-by-frame scan finds the same single-frame pattern in the session 05.2 recordings
(`recordings/s052/` B, C, D, F1, G), so it predates this session. It belongs to the viewer's image
layer (preview to original swap), not to the flight. Not investigated further here.
