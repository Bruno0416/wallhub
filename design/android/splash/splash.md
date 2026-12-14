# Splash screen: the launch fan

Specification for v0.7.0 (session 11.1), replacing the static v0.1.0 splash. Colour resources: [`res/`](res/).
Previews: [`preview-light.png`](preview-light.png), [`preview-dark.png`](preview-dark.png),
[`splash_icon_keylines.png`](splash_icon_keylines.png).

Sources relied on: developer.android.com/develop/ui/views/launch/splash-screen (sizes, animated icon limits, theme
attributes, exit listener) and the `androidx.core:core-splashscreen:1.2.0` styles (checked in the AAR: the plain
`Theme.SplashScreen` sets no icon background on any API level; only `Theme.SplashScreen.IconBackground` does).

## Decision

| Item | Value |
|---|---|
| Motion | The approved **launch fan**: the four swatches open around the hub and settle on the official symbol. Owner-approved native AnimatedVectorDrawable (session 11.1), not redesigned here. |
| Animated icon, API 31+ | `android/app/src/main/res/drawable-v31/launch_fan.xml`: 6 groups, 8 `objectAnimator`s, custom cubic `pathInterpolator`s, 710 ms envelope |
| Still icon, API 29-30 | `android/app/src/main/res/drawable/launch_fan.xml`: the final pose of the same five paths |
| `windowSplashScreenAnimationDuration` | `@integer/launch_fan_duration`: 710 (`values-v31`), 0 (`values`) |
| Icon background | **None**. Parent `Theme.SplashScreen`, no `windowSplashScreenIconBackgroundColor`; the mark is drawn straight on the window |
| `windowSplashScreenBackground` | `splash_background`: light **#F8F1FF** = `android.splash.background.light` = `palette.primary.96`; dark **#0E1A2B** = `android.splash.background.dark` = `brand.night` |
| Hub (pivot) colour | `splash_pivot`: light **#0E1A2B** = `android.splash.pivot.light` = `brand.night`; dark **#FFFFFF** = `android.splash.pivot.dark` = `brand.spark` |
| Swatch colours | Brand constants, never themed: mint #3DDBB5, azure #4F8BF0, violet #6F4DD1, lavender #B8A1FF. Dynamic colour (Material You) never applies to the splash |
| Exit | App-driven, 200 ms (see below) |
| Branding image | None |

`design/tools/android_build.py` writes `res/values{,-night}/splash_colors.xml` from the `android.splash.*` tokens
(single source: `design/system/tokens/wallhub.tokens.json`); the app copies them to
`android/app/src/main/res/values{,-night}/`. `Theme.App` (after the splash) uses the same `splash_background` as its
window background, so the hand-over never shows another colour.

## Relation to the master symbol

The launch fan drawables are the only Android copies of the symbol geometry besides the adaptive icon layers. They
come from the product's Figma file as cubic Bézier paths, where `design/brand/logos/symbol.svg` uses arcs; the
geometry is the same. Checked in session 11.1: rendered at 1080 px on the Night tile, the still drawable and the
master differ in 1 pixel (fuzz 2 %, RMSE 0.0004, anti-aliasing only). The only change made to the delivered XML is
the hub colour reference (`@color/splash_pivot`, a generated token, instead of a package-local colour).

`scripts/validation/check_design_assets.py` (run by preflight) guards the pair: same five paths and fills in the still
and animated drawables, swatches equal to the `brand.*` tokens, hub on `@color/splash_pivot`, every animator ending
on the still pose and starting from its group's value, the longest animator equal to `launch_fan_duration`, and no
splash icon background anywhere in the app resources.

## Icon fit

Without an icon background the platform draws the icon on a 288 dp canvas and masks it to a 192 dp circle. The
108-unit viewport maps to 288 dp, so the mask is a 36-unit radius around the centre. The symbol at rest reaches 31.9
units; the emblem's peak scale of 1.125 takes it to 35.9 units, inside the mask (`splash_icon_keylines.png`: cyan =
mask, magenta = rest, orange = peak). Measured on a 420 dpi emulator: symbol 386 px wide at rest, as computed.

## Behaviour

1. Cold start, and warm start without a task snapshot: the system shows the window colour and plays the fan once.
   The system's own window entry (the launcher icon expanding, or a fade) covers roughly the first 150 ms of the fan,
   so the visible part starts from a slightly open pose. Hot start and returns from the background never show it.
2. The splash stays only while the stored settings are read (`setKeepOnScreenCondition`), never to finish the
   animation: a fast start dismisses it mid-movement. There is no network wait and no added delay.
3. Exit (`SplashExit`, set with `setOnExitAnimationListener`): starts on the next frame, so the first screen has
   drawn below it, then over 200 ms (`PathInterpolator(0.3, 0, 1, 1)`) the splash window fades out while the mark
   fades over the first 75 % and grows by 4 %. The content underneath is revealed, not replaced.
4. Animations removed (all system scales 0, which is what "Remove animations" sets): the platform shows the still
   final pose, and the `ValueAnimator` of the exit ends at once.
5. API 29-30: `core-splashscreen` shows the still drawable on the same window colour (288 dp, no icon background).

### Exit comparison (session 11.1, emulator API 37)

| Option | Observed |
|---|---|
| System default (no listener) | Mark and window fade together in about 100 ms. With animations removed, one bare-window frame (#F8F1FF or #0E1A2B, the splash colour, no mark, no content) appeared before the first screen in 3 of 3 launches. |
| App exit without the frame deferral | Gradual reveal, no jump. With animations removed, the same bare frame in 2 of 3 launches. |
| App exit, deferred one frame (kept) | Gradual reveal, no jump, no flash; with animations removed, no bare frame in 5 of 5 launches. |

## What not to do

- No full-screen artwork, wordmark, text, tagline, progress indicator or branding image on the splash.
- No gradient, image or transparent window background; no disc, plate, tile or border behind the mark.
- No second drawable redrawing the symbol beyond the still and animated pair above; no baked mask.
- No animated icon over 1,000 ms; no change to the approved timings, pivots or curves.
- No dynamic colour on the splash; the swatch colours never change between modes.
- No custom splash `Activity`, no Compose splash, no artificial delay, no waiting for the network.
