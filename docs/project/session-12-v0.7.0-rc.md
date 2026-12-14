# Session 12: v0.7.0 final release candidate

Branch `fix/v0.7.0-release-candidate` (local, from `feat/v0.7.0`; no push, no PR, no tag). Version
stays `0.7.0` (`version_code` 8).

## Scope and result

| Item | Result | Commit |
|---|---|---|
| RC-02 (P0): slow and held predictive back gestures were cancelled | Fixed in the motion library: a closed anchored reveal at rest is never visible, so closed dropdowns of the screen behind no longer compose a focusable popup for one frame | `be68433` (motion), `6e04e3e` |
| RC-01 (P1): favourite heart showed an outline over the red fill | One glyph at rest (Regular in `onSurfaceVariant`, Filled in the fixed favourite red), crossfade only while the beat runs; tonal glass at 0.75 for contrast | `bfa0b5d` |
| RC-03 (P1): chips of one row had different families and heights | `PillSurface` family for every chip and dropdown anchor; `Dimens.chipHeight` 36 dp; geometry tests on the real `QuickFilters` | `512b21b` |
| README and store screenshots | User-facing README; store compositions from real searches on the live Wallhaven and Alpha Coders APIs (`design/marketing/store/`) | this session |

## RC-02 root cause

`AnchoredRevealState.isVisible` was `expanded || panel > 0 || panel.isRunning`. A newly composed
closed dropdown ran a no-op animation for one frame, so it composed its `Popup(focusable = true)`.
During a back gesture Navigation 3 composes the previous screen (Explore, whose filter row has
dropdowns); the popups took window focus and the system logged `Navigation window gone` and
`triggerBack=false`. Quick flicks that ended before the popups appeared still worked, which hid
the bug on the device. The refactor of `SharedImageFlight` and `GestureProgressFallback` since
`def6dd9` was checked and is equivalent.

## Evidence

Deliverables (not in Git): `build/deliverables/v0.7.0/session-12/`.

- Instrumented suite on the API 37 emulator: 136 cases, 135 PASS, 1 SKIPPED (pre-existing
  assumption in `DetailDownloadE2ETest`).
- Back matrix on the emulator: before 0/8 commits (9 popups per gesture), after 26/26 rows correct
  (`qa/reports/`). Physical validation on the OnePlus 15: pending (not connected); script in
  `reports/predictive-back-regression.md`.
- RC-03 measurements: before 40 dp anchors and about 31 dp chips; after 36 dp for all seven
  controls (38 dp at font scale 2.0, all equal).
- RC-01 contrast: off heart at least 3.76:1 over white and black pictures in both themes; the red
  heart on the glass can fall to about 1.5–1.9:1 in extreme cases, so the state is also carried by
  the glyph shape (filled vs outline).

## Known issues

- `deviantart_oauth::disconnecting_during_a_refresh_does_not_bring_the_grant_back` failed once
  under load and passed 8/8 alone and in a full `--no-fail-fast` run: a 100 ms timing assumption.
  DeviantArt is out of scope this session; left as is.
- The motion library commits `ad671f6..be68433` are local only; a public build needs them pushed.
