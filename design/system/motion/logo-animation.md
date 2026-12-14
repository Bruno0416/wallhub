# Logo animation

> **Android splash:** superseded by the approved native launch fan (session 11.1), specified in
> [`design/android/splash/splash.md`](../../android/splash/splash.md). This document keeps the original Flutter-era
> choreography for reference; it is not used by the Android app.

The only brand animation: the "Swatch Fan" symbol unfolds from its pivot. Used for the in-app launch/about moment and,
optionally, the Android 12+ splash icon. Master geometry is never altered: every frame is the master shapes moved by a
transform, and the last frame is the master pose.

## Choreography

The fan is built from one rotation: swatches 1 to 3 are the same shape turned 24 degrees apart about the hub centre
(measured from the master: pivot (40.87, 75.37), step 24.16 degrees, i.e. 24 within the master's rounding). So the animation
needs no new geometry.

| Step | Element | Motion | Start | Duration | Curve (MorphMotion) |
|---|---|---|---|---|---|
| 1 | hub (white dot) | scale 0 to 1 about its centre, opacity 0 to 1 over 150 ms | 0 ms | 250 ms (`medium1`) | `spatial` (subtleOvershoot) / `enter` |
| 2 | swatch 4 (front card) | scale 0.55 to 1 about the pivot, opacity 0 to 1 over 150 ms | 60 ms | 450 ms (`long1`) | `spatial` / `enter` |
| 3 | swatch 3 | rotate +24 to 0 degrees about the pivot, opacity 0 to 1 over 150 ms | 140 ms | 450 ms | `spatial` / `enter` |
| 4 | swatch 2 | rotate +48 to 0 | 200 ms | 450 ms | `spatial` / `enter` |
| 5 | swatch 1 | rotate +72 to 0 | 260 ms | 450 ms | `spatial` / `enter` |

Total **710 ms** (limit 900 ms; Android splash limit 1,000 ms). Swatches start stacked behind the front card (rotation
folds them into its slot) and open counter-clockwise, each 60 ms after the previous one. Paint order stays the master's
(swatch 1 at the back, swatch 4 and the hub in front). Overshoot of `spatial` is about 3 percent of the travel, i.e. at most
about 2 degrees past the final angle for swatch 1, then it settles.

## Mapping to MorphMotion (morph_expressive 1.0.0)

Source: `lib/foundations/interaction/morph_motion.dart`.

- Geometry (rotation, scale) uses `MorphMotion.spatial` = `Cubic(0.18, 0.0, 0.20, 1.085)` (the only overshooting token, allowed
  on geometry only).
- Opacity uses `MorphMotion.enter` = `Cubic(0.12, 0.75, 0.12, 1.0)`: no overshoot, stays in 0..1.
- Durations are `MorphMotion.medium1` (250), `long1` (450), `short3` (150).
- If the Flutter implementation prefers springs over cubics: use `MorphMotion.expressiveSpatialFast` (stiffness 1150, damping
  0.82) for the hub and `MorphMotion.spatialDefault` (700 / 0.86) for the swatches; the damping gives the same small
  overshoot. Cubics are the specification; the preview and the frame strip use them.
- Implementation hint (v0.1.0): one `AnimationController` of 710 ms and `Interval`s per the table, driving `Transform.rotate`
  about the pivot alignment; no per-frame path morphing, no shaders, no heavy work on the UI isolate.

## Final frame, static fallback, reduced motion

- **Final frame = master**: verified by rendering the frame at 710 ms and the master composite at 1080 px:
  0 differing pixels ([`logo-animation-final-check.txt`](logo-animation-final-check.txt)). All transforms end at identity.
- **Static fallback**: the master symbol itself (`design/brand/logos/symbol.svg`, or in Android terms the composite of
  `design/android/adaptive-icon/`). Used wherever the animation cannot run (failed asset, screenshots, widget tests).
- **Reduced motion**: `MorphMotion.reduceMotionOf(context)` true (system "remove animations", app setting or scope) means
  show the static final frame immediately: duration `Duration.zero`, no fade-in, no stagger. A very short opacity fade
  (at most `short3`) of the finished symbol is allowed, no travel. The Android splash needs no handling: it is static.
- The animation plays once per cold start. It never loops, never blocks navigation, and is skipped on warm starts.

## Light and dark

The symbol always sits on its Night tile (`brand.night` #0E1A2B) because the hub is white and the mint swatch has little
contrast on near-white. Light and dark surfaces therefore change only what surrounds the tile, never the symbol colours.
The preview shows both: the light `surface` and the dark `surfaceContainerLowest` token surfaces.

## Files

| File | What |
|---|---|
| [`logo-animation.svg`](logo-animation.svg) | SMIL preview on both surfaces (the only file in the repository allowed to use SMIL; never shipped). Open in a browser. Checked in headless Chromium: animates and rests on the master pose. |
| [`logo-animation-frames.png`](logo-animation-frames.png) | Frame strip, 11 frames, both surfaces |
| [`logo-animation.gif`](logo-animation.gif) | The same timeline as a GIF (dark surface) |
| [`logo-animation-final-check.txt`](logo-animation-final-check.txt) | Last frame vs master comparison |

Regenerate everything: `python3 design/tools/android_logo_anim.py` (needs `rsvg-convert` and ImageMagick 7). The timeline is
the `TRACKS` table in that script; SMIL, frames and GIF are generated from the same functions.

## Android splash

For the Android 12+ splash an `AnimatedVectorDrawable` with this choreography is possible (group `rotation` with
`pivotX=40.87`, `pivotY=75.37`, `alpha`, `scaleX/scaleY`), but it is **not** the v0.1.0 default: see
[`design/android/splash/splash.md`](../../android/splash/splash.md). The animation here belongs to the Flutter side.
