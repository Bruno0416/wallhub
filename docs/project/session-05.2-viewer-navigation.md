# Session 05.2 — interactive predictive back, image stability, horizontal navigation

Still inside the unpublished 0.2.0 cycle (version name and code unchanged). Branch `feat/v0.2.0`,
local only (no push, no PR, no GitHub Actions).

## Diagnosis (phase A)

Evidence: owner recordings `45629.mp4` (cold) and `45628.mp4` (warm), emulator recordings and a
temporary per-frame geometry log (`ViewerDiag`, debug builds only; **removed**, no reference
remains in the sources).

Verified facts (API 37 emulator, Wallhaven, throttled network):

1. The hero carrier and the visible image were two different pipelines. The fitted stand-in
   (`heroBounds`, the thing that flies during a transition) requested thumbnail and preview at the
   viewport size, which is a Coil memory-cache miss against the grid's smaller decode; the
   Telephoto layer requested the preview with its own size. On a cold, throttled load the log shows
   `layer=None` (stand-in empty) while Telephoto already displays the preview (`shown=true`) for
   more than 10 s.
2. Every transition (open, pop, predictive back preview) hid the Telephoto layer
   (`zoomableVisible(transitioning) = false`) and let the shared-bounds overlay draw the stand-in.
   So the moment a back gesture started, the picture on screen was replaced by a different surface
   whose content depended on which of its layers had loaded: nothing, the grid tile's counterpart,
   the preview or the original. That surface swap is what changes geometry and resolution at the
   start of a gesture on a cold load, and it disappears once the original is cached (the stand-in
   and the zoomable layer then show the same, already decoded file) — matching the owner's
   cold/warm comparison.
3. The predictive back preview was not driven by the gesture: the bounds spring is seeked, so most
   of the geometry change happens in the first 25–40 % of the gesture, and the scene fade of
   `predictivePop` reveals Explore almost completely at about 25 %.

Not established: the exact pixel mechanics of the downward offset frame by frame in `45629.mp4` (the
overlay is not observable through layout coordinates). The fix removes the mechanism (the surface
swap and the overlay) instead of tuning it.

## Decisions

- **One image surface.** The viewer never swaps surfaces for a transition. Telephoto draws the
  image; a fitted stand-in shows only until Telephoto displays its first frame. Both use the same
  resources (thumbnail from the grid's memory cache as placeholder, then preview, then original).
- **No shared-element overlay for the wallpaper hero.** The flight between the grid tile and the
  viewer is a transform of the viewer itself, computed from two rectangles in root coordinates
  and a progress value (`SharedImageFlight`, motion library). The grid tile only publishes its
  bounds and hides while its wallpaper is in flight.
- **Progress contract.** The viewer's flight progress is the entry's navigation transition:
  `0 = detail fully open`, `1 = at the source tile`. During a predictive back the transition is
  seeked by the system gesture progress, and the flight animation is a linear tween over the
  transition duration, so geometry is proportional to the gesture progress. A programmatic open or
  pop uses the same transition with emphasized easing.
- **Chrome and backdrop.** The chrome fades out over the first 40 % of the flight progress; the
  backdrop alpha is `1 - progress`.
- **Pager.** `HorizontalPager` over the session that opened the detail (`WallpaperSequence`), keyed
  by `provider:id`, one `DetailViewModel` for the settled page only (metadata, favourite, download
  and the original are loaded only for that page).

## Shared contracts

### `shared/sequence` (owner: sequence team)

```kotlin
/** Paging status of a sequence as the viewer sees it. */
enum class SequencePaging { Idle, Loading, Failed, End }

@Immutable
data class SequenceSnapshot(val items: List<WallpaperSummary>, val paging: SequencePaging)

/** The ordered wallpapers a detail viewer can page through: the session that opened it. */
interface WallpaperSequence {
    val snapshot: StateFlow<SequenceSnapshot>
    /** Asks for the next page; a no-op while loading, at the end, or after a failure. */
    fun loadMore()
    /** Retries a failed next page. */
    fun retry()
    /** The viewer settled on [key]: the source may bring it into view for the return transition. */
    fun reveal(key: WallpaperKey)
}

/** Live sequences by id, owned by AppContainer. Ids are not saved across process death. */
class WallpaperSequenceRegistry {
    fun register(sequence: WallpaperSequence): String
    fun get(id: String): WallpaperSequence?
    fun unregister(id: String)
}
```

- Sources: Explore feed, Results, Favourites, Collection detail, Downloads. Each ViewModel exposes
  `val sequence: WallpaperSequence` built from its own state (no new engine calls, same provider,
  same query, seed and paging).
- Routes keep `onOpenWallpaper(summary)` and gain the sequence:
  `onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit`. `AppEntries` registers the
  sequence and pushes `WallpaperDetail(summary, origin, sequenceId)`.
- The detail unregisters its sequence id when its entry leaves the back stack.

### Motion library: `SharedImageFlight` (owner: motion team)

```kotlin
/** Bounds of shared images by key, in root coordinates, and which key is in flight. */
@Stable class SharedImageRegistry {
    fun boundsOf(key: Any): Rect?
    var inFlight: Any?
}
val LocalSharedImageRegistry: ProvidableCompositionLocal<SharedImageRegistry?>

/** On a grid tile: publishes its bounds; draws nothing while [key] is in flight. */
fun Modifier.sharedImageAnchor(key: Any): Modifier

/** Pure geometry: where the picture is drawn at [progress]. */
object SharedImageFlightMath {
    fun frame(fitted: Rect, target: Rect?, progress: Float, targetCornerPx: Float): FlightFrame
}
/** Modifier on the full-viewport viewer: applies the frame (scale, translation, clip, alpha). */
fun Modifier.sharedImageFlight(state: SharedImageFlightState): Modifier
```

Geometry (all in root coordinates): fitted rect `F` (image fitted in the viewport), target `T`
(tile). Destination rect `R(p) = lerp(F, T, p)`; uniform scale `s(p) = lerp(1, max(Tw/Fw, Th/Fh), p)`
(crop, the scaled picture always covers `R`); the picture is centred on `R(p)` and clipped to
`R(p)` with corner radius `lerp(0, tileRadius, p)`. Without a visible target the fallback keeps
the picture centred, scales to `lerp(1, 0.85, p)` and fades to `lerp(1, 0, p)`: no invented
coordinates.

### Navigation

`WallpaperDetail` has its own entry role (`Viewer`): push, pop and predictive pop use
`EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished` (the source stays
fully drawn below, the viewer draws its own scrim and flight). Other destinations keep their
transitions.

## Gesture priorities

| State | Gesture | Owner |
|---|---|---|
| Fitted | horizontal drag | pager (Telephoto passes it on at fit; pager scroll is also disabled while zoomed) |
| Fitted | vertical up | `swipeUpToOpen` |
| Any | system edge swipe | predictive back (system) |
| Zoomed (incl. a zoom animation) | drag, pinch, double tap | Telephoto; pager and swipe-up disabled |
| Info sheet open | everything | the sheet (modal) |
| Back while zoomed | back | resets the zoom (not predictive) |

## Ownership during the session

| Area | Files | Owner |
|---|---|---|
| Viewer image lifecycle | `features/details/presentation/widgets/WallpaperViewer.kt`, `ViewerLayers.kt` | Opus |
| Detail screen integration, pager | `features/details/presentation/screens/*`, new `DetailPager` | Opus |
| Motion library flight, tiles, nav transitions | `libraries/motion/**`, `ExploreTile.kt`, `LibraryWallpaperGrid.kt`, `AppNavHost.kt`, `BackStackLogic.kt`, `AppRoot.kt` | Sonnet (motion) |
| Sequences | `shared/sequence/**`, source ViewModels and routes, `AppEntries.kt`, `Routes.kt`, `AppContainer.kt` | Sonnet (sequence) |
| QA, audit | tests, recordings | Sonnet (QA) after integration |

## Pager state and preload policy

- `HorizontalPager` (`WallpaperPager.kt`), page key `provider:id`, `beyondViewportPageCount = 1`:
  neighbours show their preview only.
- One `DetailViewModel` for the settled page, held in a scoped `ViewModelStore` that is replaced
  when the settled page changes. Originals, metadata, favourite and download state therefore
  load only for the settled page.
- Prefetch (`PagerRules.shouldLoadMore`): when the settled page is within 3 of the end and the
  sequence is idle, the viewer calls `loadMore()`. No wrap-around: the last page stays the last.
- A failed load-more shows a chip with retry at the last page (`ViewerStatus`); retry calls
  `WallpaperSequence.retry()`.
- Accessibility: custom actions "previous" and "next" (localized en, es) page without gestures.
- The settled page is reported with `reveal(key)` so the source scrolls its tile into view; the
  return flight then targets that tile.

## Hero fallback

When the tile of the settled wallpaper is not on screen (the user paged far from the opened one,
or the source scrolled), there is no target rectangle. The viewer does not invent coordinates: it
stays centred, scales to 0.85 and fades out with the progress.
`SharedImageFlightMath` covers this case (`SharedImageFlightMathTest`).

## Final gesture priority

Sheet > zoomed (pan and pinch only) > fitted (horizontal = pager, swipe up = details, double tap
= zoom). Screen edges belong to the system predictive back; in immersive mode an edge swipe does
not page (`ignoreEdgeSwipes`). The table above is the contract.

## Verification

Emulator API 37 (Wallhaven, throttled network where noted). Status PASS means observed on the
emulator in this session.

| Check | Result |
|---|---|
| Cold cache: no vertical shift, no surface swap at the start of a back gesture | PASS |
| Partial back at several gesture positions follows the finger; cancel restores the viewer | PASS |
| Original arriving mid-gesture (throttled network, gesture held): identical bounds | PASS |
| Pager: swipe A to B to C, back flies to C's tile | PASS |
| Zoomed pan does not page; immersive edge swipe does not page | PASS |
| Sequence sources on device: Explore, colour Results, Favourites (including unfavouriting the page on screen) | PASS |
| Collection pager on device: pages, stops at the last item (no wrap), back flies to the current tile | PASS |
| Sequence sources Downloads, tag and similar Results | Unit tests only (`DownloadsViewModelTest`, `FeedSequenceTest`); not exercised on the emulator |
| Alpha Coders pager on device | BLOCKED: the review install has no Alpha Coders key; the pager is provider-agnostic (`FeedSequenceTest`) |
| Details sheet: swipe-up opens, content scrolls, horizontal drag on the sheet does not page, back closes it, second back navigates | PASS |
| Zoomed: vertical pan, swipe-up pans instead of opening the sheet, back resets zoom first | PASS |
| Back from the right edge (held, cancelled) and toolbar back button | PASS |
| Remote pagination: 30 swipes through colour results, back reveals the current tile, filters kept | PASS |
| Page whose layers all failed (offline, uncached) still pages; the error card no longer swallows swipes | PASS |
| Unit tests: app 383, motion 26, fluent-icons 6 | PASS (0 failures) |
| Instrumented suite on API 37 (94 tests, `WallpaperPagerTest` and `DetailDownloadE2ETest` with `e2e=true` included) | PASS |
| Android lint | 0 errors (warnings pre-existing) |
| `scripts/ci/preflight.sh full` on `2dd58aa` | READY (release lint first caught `Transition.isSeeking`, a restricted API; replaced by the navigation event dispatcher state) |
| Frame stats, debug build on emulator (pager swipes, held back, commit) | 508 frames, 1.77 % janky, p50 17 ms, p90 18 ms, p99 23 ms |

Recordings: `build/deliverables/v0.2.0/recordings/s052/` (A cold original mid-gesture, B partial
back and cancel, C commit, D pager then back to the current tile, E zoom and pan do not page,
F1 colour results pager with favourites, F2 favourites with unfavourite in the viewer, G remote
pagination and reveal, H details sheet, H2 zoomed vertical pan, I right edge and button back,
J collection pager). Screenshots: `build/deliverables/v0.2.0/screenshots/s052/`.

## Independent audit (fixed)

| Finding | Severity | Fix |
|---|---|---|
| Favourites and Collections: a failed next page was not recorded, so the viewer asked again in a loop | P1 | `moreFailed` in state, projected as `SequencePaging.Failed`; automatic requests stop until retry |
| Sequence ids restarted at 1 in a new process and could match a restored back-stack id | P2 | Ids carry a per-process nonce |
| The detail ViewModel store was tied to composition (lost on Results round trip or config change) | P2 | `PageStoreHolder`, an entry-scoped ViewModel holding the current page's store |
| The session dropping the wallpaper on screen collapsed or shifted the pager | P2 | Last list holding the current wallpaper stays until another page settles; index re-synced by key |
| Retry key leaked to every later page | P2 | Reset per page |
| Off-screen neighbour pages were visible to screen readers | P3 | `clearAndSetSemantics` on inactive pages |
| Reveal requests replayed one per swiped page | P3 | Conflated channel (Favourites, Collections) |

Accepted, not changed: no debounce before a settled page loads its original (a settled page is one
the user stopped on; the previous page's loads are cancelled); the flight reads the tile's bounds per
frame and falls back if the tile has not published them yet (not observed on the emulator).

## Final decisions and limits

- Temporary diagnostics (`ViewerDiag`) are removed.
- Downloads are a complete list (no paging); `loadMore` is a no-op there.
- Sequence ids live in memory only and are not restored after process death (the viewer then
  opens as a single wallpaper); ids carry a per-process nonce so a restored id never matches.
- `heroBounds` remains for the search bar and collection covers; only the wallpaper hero moved to
  `SharedImageFlight` ([motion library](../libraries/motion.md#sharedimageflight-tile-to-viewer)).
- Not established: the exact pixel mechanics of the original shift; the mechanism was removed.

Related: [status](status.md), [next session](next-session.md),
[interactions](../design/interactions.md), [android-app](../architecture/android-app.md).
