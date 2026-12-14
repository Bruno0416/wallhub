# Motion library (extracted)

Expressive, interruptible, reduced-motion-aware animation helpers for Jetpack Compose (tokens,
presets, heroes, shared bounds, predictive back, feedback, shimmer). Since v0.6.0 it is no longer
part of this repository ([ADR-0028](../architecture/decisions/0028-extracted-kotlin-libraries.md)).

| | |
|---|---|
| Repository (private) | [Bruno0416/expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose) |
| Submodule | `external/expressive-motion-compose` (Gradle project `:motion`, directory `library/`) |
| Coordinates | `io.github.bruno0416:motion:0.1.0` (substituted by the included build) |
| Package | `io.github.bruno0416.motion` |
| Demo and benchmarks | `playground/` (former `motion-playground` sample) and `benchmarks/` (macrobenchmark) in that repository |

The full motion guide (concepts, API, presets, testing, performance, troubleshooting) lives in the
library repository: its `README.md` and `docs/`.

## Semantic motion roles (how the app picks motion)

Every animation in the app names *why* it moves with a library `MotionRole` and takes the role's
**spatial** spec (offset, scale, size, corner radius) or **effects** spec (alpha, colour,
progress) from `rememberMotionRole(role)`. Only spatial specs may overshoot; effects never do. No
call site hard-codes a duration or spring. Full API and guarantees: the motion repository's
`docs/api.md`, section "Motion roles".

| Role | Spatial | Effects | Used in the app for |
|---|---|---|---|
| `Press` | spring 4000 / 1.0 (about 105 ms) | spring 3800 / 1.0 | `pressFeedback` on wallpaper tiles, collection cards, the new-collection tile, tag pills, colour swatches (library default) |
| `Selection` | spring 700 / 0.75 (about 250 ms, small overshoot) | spring 1600 / 1.0 | drawer provider row colour, provider avatar shape and ring; the segmented-pills indicator uses the same spring |
| `Enter` | tween 300 ms, emphasized decelerate | tween 150 ms | bottom bar appearing, hidden-tags notice, inserted list items (fade) |
| `Exit` | tween 200 ms, emphasized accelerate | tween 150 ms | bottom bar hiding, notice dismissed, removed list items (fade) |
| `Spatial` | spring 500 / 0.85 (about 275 ms, under 1 % overshoot) | spring 1600 / 1.0 | list/grid placement (library grids, collections, downloads, hidden tags), expand/collapse sections of Search |
| `Emphasized` | spring 350 / 0.8 (about 340 ms) | spring 800 / 1.0 | reserved for large surfaces (heroes keep their own `MotionTransitions` presets) |
| `Playful` | spring 500 / 0.7 (about 315 ms) | spring 1600 / 1.0 | reserved (the favourite heart keeps its own tuned beat) |
| `Gesture` | spring 800 / 0.85 (about 220 ms) | spring 1600 / 1.0 | colour-wheel thumb grab |

Screen transitions stay on `MotionNavigation`: fade through between tabs and shared axis X for
push/pop, both 300 ms. Menus keep `rememberAnchoredReveal`; Material components keep the
`MotionScheme.expressive()` of the theme. Under reduced motion (`ANIMATOR_DURATION_SCALE == 0`) every
spatial spec snaps and effects become a 100 ms fade. Audit of every animated site: the v0.7.0
motion audit report (`build/deliverables/v0.7.0/reports/motion-audit.md`, generated, not
versioned).

## Predictive back contract (unchanged)

The roles do not touch predictive back. The contract stays as in
[interactions](../design/interactions.md) and the section below:

- Real gesture progress drives the viewer 1:1 with the finger (no added lag while the finger is
  down); screens use `MotionNavigation.predictivePop`.
- When a held gesture reports no progress for `GestureProgressTimeout` (100 ms), the viewer peeks
  toward 0.33 of the way (`GesturePeek`, 140 ms); real progress arriving later takes over smoothly.
- Cancel springs back from the current position; commit continues from the current progress into
  the rest of the 300 ms flight, with a single navigation.
- Both screen edges; no manufacturer or skin detection; one back handler per surface.

## SharedImageFlight (tile to viewer)

Kept as an anchor for older links. The wallpaper tile to viewer flight (`SharedImageFlight`,
`sharedImageAnchor`, `SharedImageFlightMath`) is documented in the motion repository's
`docs/api.md`, section "SharedImageFlight (tile to viewer)".

How the app builds, pins and updates the library: [library integration](../architecture/library-integration.md).
