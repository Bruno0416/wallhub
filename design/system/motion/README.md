# Motion specification

Motion for WallHub, mapped to the real `MorphMotion` tokens of morph_expressive 1.0.0
(`lib/foundations/interaction/morph_motion.dart`) and to the token file
([`../tokens/wallhub.tokens.json`](../tokens/wallhub.tokens.json), `motion.*`). No new durations or curves are invented here.
Curves are drawn in [`easing-curves.png`](easing-curves.png). The brand logo animation is specified in
[`logo-animation.md`](logo-animation.md).

## Token vocabulary (verified in the package source)

| Kind | Names |
|---|---|
| Durations | `short1..short4` 50/100/150/200 ms, `medium1..medium4` 250/300/350/400, `long1..long4` 450/500/550/600, `extraLong1..extraLong4` 700/800/900/1000; component-specific `chipDuration` 289, `chipStretchDelay` 77, `selectionStretchDelay` 90 |
| Effects curves (no overshoot; opacity, colour) | `enter` Cubic(0.12, 0.75, 0.12, 1.0), `exit` Cubic(0.62, 0, 0.96, 0.25), `standard` Cubic(0.72, 0, 0.17, 1.0), `standardDecelerate`, `standardAccelerate`, `emphasizedDecelerate`, `emphasizedAccelerate`, `linear` |
| Spatial curve (geometry only; overshoot) | `spatial` = `subtleOvershoot` Cubic(0.18, 0, 0.20, 1.085); `emphasized` Cubic(0.22, 0, 0.06, 1.0) when no overshoot is wanted |
| Springs (`MorphSpring` through `MorphMotion.springMotion`) | `dialogSpatial` 1800/0.98, `dialogEffects` 2100/1, `dropdownOpen` 650/0.94, `dropdownClose` 420/1, `connectedSelection` 350/0.89, `navigationSelection` 320/0.92, `navigationEffects` 480/1, `buttonMorph` 1150/0.82, `spatialFast` 1400/0.86, `spatialDefault` 700/0.86, `spatialSlow` 300/0.91, `aospSpatial` 380/1, `expressiveSpatialFast` 1150/0.82, `expressiveSpatialDefault` 720/0.84, `expressiveSpatialPress` 1050/0.81, `expressiveSpatialSlow` 300/0.94, `effectsFast` 3800/1, `effectsDefault` 1600/1, `effectsSlow` 800/1 |
| Reduced motion | `MorphMotion.reduceMotionOf(context)` and `MorphMotion.durationOf(context, d)` (returns `Duration.zero` when reduced), backed by `MorphMotionScope.reducedOf`, which is true when `MediaQuery.disableAnimations`, the platform `AccessibilityFeatures.disableAnimations` / `reduceMotion`, or the scope's own `reduceMotion` is set. `MorphMotion.sizeTransition` already skips `AnimatedSize` when reduced. |

Rules: spatial (overshooting) tokens move geometry only; opacity, colour and scrims use effects tokens. Use the component's own
Morph motion (springs and durations are built into the components) unless this table says otherwise. Nothing loops; no decorative
motion outside this table.

## Motion by interaction

| Interaction | Normal motion | Tokens | Reduced motion (`reduceMotionOf` true) |
|---|---|---|---|
| Drawer open / close | Panel slides in, scrim fades in; destination pill moves with `MorphNavigationDrawer` | spring `navigationSelection` (pill) and `navigationEffects` (colour); scrim opacity `effectsDefault`; the drawer destination animation uses `short4` through `durationOf` | Drawer appears instantly, scrim fades only (at most `short2`), no slide |
| Provider switch | Grid cross-fades to the new provider's own last state (filters, scroll, pages restored); header title cross-fades; no shared transition between providers' items; pagination state is per provider and per query, so nothing resets | opacity `standard`/`enter`, `medium2` (300 ms) out and in, no overshoot | Instant swap, no fade |
| Chip select | Container fill changes to `secondaryContainer`, check icon appears, shape pill stretches | chip motion `chipDuration` 289 ms + `chipStretchDelay` 77 ms for the trailing edge; colour with `effectsDefault` | Colour change and check appear instantly |
| Thumbnail to detail | Shared-element container transform: the tile grows to the full-bleed detail, image keeps its aspect | `MorphCardContainerTransform` with `spatialDefault` (700/0.86); content fades with `enter` over `medium2`; use only if it holds 60 fps on the target device, otherwise a fade-through | Fade-through of `short4` at most, no scale or position change |
| Detail open / close | Open = the container transform above; close (back or swipe down) reverses it and returns to the same grid scroll position; scrims and chrome fade | geometry `spatialDefault`, chrome opacity `effectsDefault`; exit uses `exit` curve | Instant cut or `short3` fade |
| Favourite toggle | Heart swaps outline to filled with a small scale pulse (1.0 to 1.15 to 1.0); optimistic, no snackbar outside selection mode | `expressiveSpatialPress` (1050/0.81) for the pulse; colour `effectsFast` | Icon swaps instantly, no pulse |
| Add to folder | Sheet or menu opens, row shows a check; snackbar "Added to <folder>" with Undo | menu `dropdownOpen` / `dropdownClose`; snackbar enters `medium2`, leaves `short4` (as `MorphSnackbarHost`) | Menu and snackbar appear and disappear without travel (fade at most) |
| Download progress / complete | Detail button turns into a determinate progress ring (`MorphProgressIndicator`), with cancel; on completion the ring resolves to a check and a snackbar appears; Library > Downloads shows the row | button morph `buttonMorph` (1150/0.82); ring value changes are not animated beyond the indicator's own; completion colour `effectsDefault` | Ring still updates (it is information, not decoration); the morph is instant |
| Dialog | Scale and fade in with the Morph dialog transition | spatial `dialogSpatial` (1800/0.98), effects `dialogEffects` (2100/1) | Fade only |
| Bottom sheet | Slides up with detents, scrim fades; drag follows the finger | `MorphBottomSheet` built-in motion (`spatialDefault`-class spring), scrim `effectsDefault` | Appears at the target detent, scrim fades |
| Theme change | Colours cross-fade; no layout motion | `medium2` (300 ms) with `standard` | Instant |
| Grid image appear | Thumbnail fades in on decode | token `motion.usage.gridImageFadeIn`: `short4` (200 ms), `enter` | None |
| Search open | Search bar expands into the search view | `MorphSearchAnchor` container transform, `spatialDefault` | Fade-through |
| Logo animation (cold start, About) | Swatches unfold from the pivot, 710 ms | see [`logo-animation.md`](logo-animation.md): `spatial` for rotation and scale, `enter` for opacity, `medium1`, `long1`, `short3` | Final frame at once |

## Rules

- One primary motion per interaction; secondary effects (fades) use effects tokens and never overshoot.
- 60 fps budget on the UI isolate: no expensive work (decoding, colour extraction, JSON) during any transition.
- Overshoot is limited to the small amounts the `spatial`/spring tokens produce; no bounce on lists or text.
- Every motion in this table has a reduced-motion behaviour; progress and state information are never removed, only their
  decoration.
- Tests: golden or widget tests set `MorphMotionScope(reduceMotion: true)` (or `MediaQuery(disableAnimations: true)`) and assert the
  final state is reached with zero duration.

## Evidence and limits

This is a specification. The token names and values above were read from the package source and the WallHub token file; the
curves are plotted in `easing-curves.png`. It was not measured on a device (no app exists yet); frame-time checks belong to
v0.1.0.
