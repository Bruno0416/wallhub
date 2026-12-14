# Session 11.1: native launch animation

Branch `feat/v0.7.0` (local; no push, no PR, no tag). Version stays `0.7.0` (`version_code` 8): a refinement of the
v0.7.0 candidate, no technical reason to bump. Decision D-1106 in [decisions.md](decisions.md); specification in
[`design/android/splash/splash.md`](../../design/android/splash/splash.md).

## Scope and result

| Item | Result |
|---|---|
| Approved launch fan (owner package `native-splash-v2`) integrated as a native AnimatedVectorDrawable on API 31+, still final pose on API 29-30 | Done; animation XML unchanged apart from the hub colour reference |
| No icon background, official colours in both modes, Material You never applied | Done; guarded by `check_design_assets.py` |
| Tokens stay the source: `splash_background` reused, new `android.splash.pivot` token for the hub | Done |
| Exit transition evaluated (system default vs app exit) | App exit kept: 200 ms, deferred one frame |
| Validation APK rebuilt, previous one kept | `build/deliverables/v0.7.0/session-11.1-splash/` |

## Root cause found on the way

With animations removed, the launch showed one frame of bare window (the splash colour, no mark, no content) between
the splash and the first screen, both with the system exit and with an app exit run at once; the old static splash
did not. Starting the app exit one frame after the hand-over lets the first screen draw below it first; with that,
no bare frame in 7 launches.

## Evidence

Deliverables (not in Git): `build/deliverables/v0.7.0/session-11.1-splash/` — `validation/app-0.7.0.apk`
(SHA-256 `d741a8be…e58635`, commit `d618294`), `reports/splash-report.md`, `recordings/` (before, after, exit
comparison), `screenshots/` (comparison with the approved preview, final pose vs master, contact sheets),
`reference/` (the approved previews).

| Check | Result |
|---|---|
| Final pose vs master symbol | Matches (anti-aliasing only) |
| Motion vs approved preview | Same poses at matched times, light and dark |
| Cold, warm, hot, light, dark, Material You, animations off, slow network, offline, rapid launches (emulator API 37) | PASS |
| Cold start `TotalTime`, 10 runs per mode | 250 / 251.5 ms median (before 248.5 / 251) |
| Kotlin unit tests, lintRelease | 669 passed; 0 errors (one new `VectorRaster` warning on the 288 dp still drawable) |
| Infra tests (validators) | 71 passed in `test_validators.py`, 5 new |
| Android 10/11 still fallback on a device | NOT VERIFIED: no API 29/30 image installed |
| OnePlus 15 (Android 17, ColorOS 17) | NOT APPLICABLE: not connected |

## Owner check on the OnePlus

Install `build/deliverables/v0.7.0/session-11.1-splash/validation/app-0.7.0.apk` with `adb install -r` (same
certificate; never uninstall, never `pm clear`). Then, launching from the home-screen icon:

1. Cold start in light and in dark mode: the four swatches open around the hub, no disc behind them, dark hub on
   the light window and white hub on the dark one, then a soft fade into Explore.
2. Open, go home, reopen: no splash. Open several times quickly: no second logo, no flash.
3. Developer options › animation scales off, or Accessibility › Remove animations: the still symbol, then the app at
   once. Restore the settings afterwards.
4. ColorOS specifics to watch: an icon plate or mask added by the launcher, a different exit animation, or the fan
   clipped at its widest moment.
