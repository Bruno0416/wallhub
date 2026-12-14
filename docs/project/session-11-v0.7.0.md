# Session 11 — v0.7.0, first public release candidate

Branch `feat/v0.7.0` (local, from `feat/session-10` at `89dd162`; no push, no PR, no tag, no
GitHub Actions). Version `0.7.0`, `version_code` 8. Decisions D-1101..D-1105 in
[decisions.md](decisions.md); scope in [roadmap v0.7.0](../roadmap/v0.7.0.md).

## Scope and result

| Item | Result | Where |
|---|---|---|
| UX-01 settings headers | Done | `GroupedList.ListSectionTitle`, `Dimens.sectionHeaderInset` |
| UX-02 cold-cache viewer | Done; 0 glitches in 9 recorded runs (before: one wrong-scale frame) | `ViewerLayers.kt`, `WallpaperViewer.kt` |
| UX-03 expressive motion | Done: semantic roles in the motion library, applied across the app; predictive back untouched | Library `feat/expressive-tuning` @ `a1d7b23`; [motion](../libraries/motion.md) |
| UX-04 exact tag search | Done (Wallhaven checked live; Alpha Coders by tests) | `TagSuggestionCache`, `ActiveTagSection` |
| UX-05 filters on results | Done | `ResultsFilterMatrix`, `WallpaperResultsRoute` |
| UX-06 fit card | Done | `FitCard.kt` |
| UX-07 overlay buttons | Done | `FrostedGlass.overlayButtonGlass`, `DetailChrome` |
| UX-08 hidden tags | Done | [ADR-0029](../architecture/decisions/0029-hidden-tags.md), [product](../product/hidden-tags.md), schema v6 |
| UX-09 expressive menus | Done | `shared/components/menu/` |
| UX-10 favourite | Done | `FavouriteToggle.kt` |
| UX-11 About | Done | `AboutRoute`, `brand_symbol.xml` |
| UX-12 tag pills | Done | `TagPills.kt` |
| DeviantArt paused | Done: no UI in release builds, OAuth redirect activity removed from paused variants | D-1102 |
| Distribution variants | Validation (`.review`, debug key, clean version) and unsigned production | [build and test](../engineering/build-and-test.md) |
| Open-source audit, Orion Store | Research and checklist only; nothing submitted | [store readiness](../distribution/store-readiness.md) |

## Root causes

- **UX-02.** Telephoto switches from the preview bitmap to its sub-sampled original in two steps:
  for one frame the original is laid out with the preview's size (about 1.15× larger and lower).
  A fitted stand-in now sits above the zoomable image and covers it until Telephoto reports its
  own decode in full quality plus two frames; the zoomable layer is hidden meanwhile (a first
  version without hiding it leaked the frame below the stand-in in one run). A user zoom reveals it
  at once.
- **Alpha Coders end of list.** The API documents 30 items per page and "fewer than 30 is the end";
  the engine now decides from the raw page size, never after local filtering removed items (D-1104).

## Independent review

One P1, four P2 and five P3 findings; all fixed with regression tests (`9df5984`, `9e9504a`):
an exact tag search emptied by its own hidden name on Alpha Coders; an out-of-order feed open after
the hidden-tag read (now reserved with a ticket); hidden names starting with `+`, `-`, `@`; a
length bound on Wallhaven exclusions (268 characters); "Hide tag" offered for providers that cannot
honour it; duplicate hide; menu item roles for TalkBack; stale rate-limit note; Kotlin/Rust
validation drift. Lint then flagged the non-exported OAuth activity with a VIEW filter, which led
to removing the activity from paused variants.

## Evidence

Deliverables (not in Git): `build/deliverables/v0.7.0/` — `validation/app-0.7.0.apk`,
`release/app-0.7.0-unsigned.apk`, `build-manifest.json`, `SHA256SUMS`, `screenshots/`,
`recordings/`, `reports/` (`qa-report.md`, `visual-review.md`, `performance.md`,
`provider-capabilities.md`, `distribution-readiness.md`, `motion-audit.md`).

| Check | Result |
|---|---|
| `scripts/ci/preflight.sh full --emulator emulator-5554` | READY on `af4a592` |
| Rust tests / Kotlin unit / motion library | 396 / 669 / 82 passed |
| Instrumented (API 37) | 127/128; opt-in live E2E skipped by assumption |
| `lintRelease` | 0 errors |
| Upgrade 0.6.0 → 0.7.0 (same certificate) | Library kept (3 favourites, 1 collection, 4 downloads) |
| First run on a clean AVD | Pass |
| Production variant start (scratch debug-signed copy, emulator only) | Pass, not debuggable |
| Physical OnePlus | NOT APPLICABLE (not connected) |
| Predictive back on device | NOT VERIFIED (adb injection too slow); code and tests unchanged |
| Alpha Coders live | NOT VERIFIED (no key on emulators by design) |

## Not done

- Saving a search from tag, colour or similar results.
- Glass for the two text chips over the image (load-more retry, viewer retry).
- The motion library commits (`ad671f6`, `9f5878b`, `b8e2ebf`, `a1d7b23`) exist only on the local
  submodule branch `feat/expressive-tuning`; the main repository pins `a1d7b23`. They must be pushed
  to the library repository before this branch can be cloned elsewhere.
