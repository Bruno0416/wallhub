# Splash screen (Android 12+ SplashScreen API)

Specification for v0.1.0. Reference resources: [`res/`](res/). Previews: [`preview-light.png`](preview-light.png),
[`preview-dark.png`](preview-dark.png), [`splash_icon_keylines.png`](splash_icon_keylines.png).

Sources relied on (checked 2026-12-10): developer.android.com/develop/ui/views/launch/splash-screen (dimensions, animation
requirements, theme attributes, `androidx.core:core-splashscreen:1.2.0`) and
developer.android.com/develop/ui/views/launch/icon_design_adaptive (108 dp canvas, 66 dp safe zone).

## Decision

| Item | Value |
|---|---|
| Icon drawable | `@drawable/ic_launcher_foreground` (the adaptive foreground VectorDrawable, 108 dp viewport, transparent). One drawable for launcher and splash: no copy to drift. |
| Icon mode | **With icon background** (240 x 240 dp canvas, visible area a 160 dp circle) |
| `windowSplashScreenIconBackgroundColor` | token `android.splash.iconBackground` = `brand.night` **#0E1A2B**, light and dark. Keeps the approved Night look and the white hub/mint swatch readable on a light window. |
| `windowSplashScreenBackground`, light | **#F8F1FF** = token `android.splash.background.light` = `palette.primary.96` (the lavender-tinted tone of the primary palette). Calm, lavender-tinted near-white. |
| `windowSplashScreenBackground`, dark | **#0E1A2B** = token `android.splash.background.dark` = `brand.night`: same as the icon tile, so the disc dissolves into the window and only the symbol is seen. |
| Animation | **None** in v0.1.0 (static icon, system into-app motion and exit fade). Optional AVD later, see below. |
| Branding image | None (the design guidelines recommend against it). |

The three values are read from the `android.splash.*` tokens by `design/tools/android_build.py` and `android_render.sh` (single source: `design/system/tokens/wallhub.tokens.json`). Light/dark come from `res/values/` and `res/values-night/` colours (`splash_colors.xml`), theme attributes in
`res/values-v31/splash_theme.xml`. The window background must be a single opaque colour, as the API requires.

## Icon fit (computed)

The platform masks the icon to a circle with diameter two thirds of the icon canvas.

- With icon background: canvas 240 dp, circle **160 dp**. The foreground is a 108 dp layer scaled by 240 / 108 = 2.222.
  Safe circle (66 dp) becomes 146.7 dp, below 160. The symbol's measured maximum radius is 31.9 dp, i.e. 70.9 dp, a
  diameter of **141.8 dp**, leaving **9 dp** to the 160 dp edge on each side. Passes (see `splash_icon_keylines.png`:
  cyan dashed = 160 dp circle, magenta = symbol extent).
- Without icon background (not used): canvas 288 dp, circle 192 dp; the symbol would be 170 dp wide. It also fits, but the
  white hub would vanish on the light window, hence the Night tile.

## Behaviour on transition

1. The system draws the window colour and the icon during process start (cold or warm start only; never on hot start).
2. When the first Flutter frame is ready the splash is dismissed with the system exit animation (icon and window fade).
   Do not install a custom exit animation in v0.1.0. If a custom one is added, at most 200 ms, fade only, and it must hand
   over to a first Flutter frame that already has the same background colour.
3. Never keep the splash on screen to show the logo or for "branding time" (`setKeepOnScreenCondition` only while real
   startup work, such as opening the database and loading the first state, is outstanding, with a time limit).

Optional later: an `AnimatedVectorDrawable` of the logo animation
([`design/system/motion/logo-animation.md`](../../system/motion/logo-animation.md)): icon area 432 dp (4 x 108), inner 288 dp visible,
duration at most 1,000 ms (the logo animation is 710 ms), delayed start at most 166 ms. Not part of v0.1.0.

## Devices below Android 12 (minSdk 29 means Android 10 and 11)

The platform API does not exist there. Use the `androidx.core:core-splashscreen` compat library (`Theme.SplashScreen`,
`windowSplashScreenBackground`, `windowSplashScreenAnimatedIcon`, `postSplashScreenTheme`) so API 29-30 show the same icon on the
same colour, or fall back to a `windowBackground` layer-list with the colour and the centred foreground drawable. Whichever is
chosen in v0.1.0, verify against the Flutter embedding (a FlutterActivity has its own launch-theme handling) on an API 29/30
and an API 34+ device or emulator before calling it done; this document is a design specification, not evidence of that.

## What NOT to do

- No full-screen artwork, no wordmark or text, no taglines, no progress bars or spinners on the splash.
- No gradient or image window background; no transparency in the window colour.
- No second drawable that redraws the symbol; no baked mask, no rounded-square tile inside the drawable (the system masks it).
- No icon larger than the 160 dp circle (anything outside is cut), no animated icon over 1,000 ms.
- No different brand colours in dark mode (the symbol colours never change), no dynamic colour on the splash.
- No branding image at the bottom, no custom splash `Activity`, no artificial delay.
