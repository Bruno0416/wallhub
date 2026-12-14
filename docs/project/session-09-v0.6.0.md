# Session 09 — v0.6.0: discovery fixes, gated DeviantArt and extracted libraries

Branch `feat/v0.6.0` (local; no push, no PR, no GitHub Actions in this repository). Version
`0.6.0`, `version_code` 7. Status vocabulary as in [status.md](status.md). Scope:
[roadmap v0.6.0](../roadmap/v0.6.0.md).

## Scope

1. **UX-01** Explore fills itself with "Fits my screen" on, without repeated "Scan more" —
   decision D-0603.
2. **UX-02** Navigation drawer icons filled-first (Favourites, Collections, Downloads, Settings,
   About, provider settings) in the canonical row component, geometry unchanged.
3. **DeviantArt** as the third provider, implemented behind a closed gate — D-0601, ADR-0027.
4. **Library extraction**: Fluent Icons and motion into their own private repositories, consumed
   as pinned submodules — D-0602, ADR-0028, [library integration](../architecture/library-integration.md).
5. Roadmap item: Retry for a retired provider's verified download (`DownloadRecord.retryable`).

## Root cause of UX-01

Measured live against Wallhaven (8 requests, `date_added`, SFW, screens 1080x2400 and 1264x2780):

| Query | Rule | Matches on pages 1–4 |
|---|---|---|
| No `ratios`/`atleast` (0.5.0) | ≤25 % crop, no upscaling | 0, 0, 0, 0 of 96 |
| `ratios=portrait&atleast=720x1600` | ≤25 % crop, no upscaling | 1, 1, 1, 0 |
| `ratios=portrait&atleast=720x1600` | ≤40 % crop, ≤1.5× (0.6.0) | 20, 15, 8, 9 |

Three causes, three fixes: the rule was stricter than any common wallpaper (now Flexible, ≤1.5×);
the remote query ignored the screen (now `ratios` when no other orientation could pass, and
`atleast` = screen ÷ 1.5); the stored session kept the old rule (now moved to the current rule on
restore, and so are saved searches). The look-ahead continues once automatically
(`AUTO_SCAN_CYCLES = 1`) before the paused state offers "Keep looking", "Show portrait instead"
and "Reset filters". On the emulator the grid shows results within 1 s with the filter on, and
also with "4K or larger" added; a query with no results shows the honest empty state.

## Library repositories

| Repository | Visibility | Actions | `CI_ENABLED` | Runs | Pinned commit |
|---|---|---|---|---|---|
| [fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) | private | disabled (repo and both workflows) | `false` | 0 | `720d98d` |
| [expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose) | private | disabled (repo and both workflows) | `false` | 0 | `218c36f` |

Order followed for each: create private → verify admin → disable Actions → verify via API → set
`CI_ENABLED=false` → push `main` and `candidate` → disable each workflow → verify zero runs. No
tags, no releases, no packages. Re-enabling CI is documented in each repository
(`docs/reenable-ci.md`).

## Independent review

No P0. Findings and outcome:

| # | Severity | Finding | Outcome |
|---|---|---|---|
| 1 | P1 | A saved search with "Fits my screen" ran with the old strict rule and its old screen | Fixed: `runSavedSearch` applies `withCurrentFitPolicy`; test added |
| 2 | P2 | DeviantArt sign-in fails after process death during the Custom Tab | Documented as a gate prerequisite ([deviantart](../providers/deviantart.md#session-10-gaps-fixed-and-live-checks)); unreachable while the gate is closed |
| 3 | P2 | A refresh or code exchange finishing after Disconnect brought the grant back | Fixed: grant epoch, late pair discarded and revoked; concurrency test added |
| 4 | P2 | Remote CI does not check out the private submodules | BLOCKED: needs a read-only credential; documented in [library integration](../architecture/library-integration.md#future-ci) |
| 5 | P2 | Custom Tab task stack may create a second `MainActivity` | Documented as a gate prerequisite; needs device verification |
| 6 | P3 | An error callback without `state` ended the real flow | Fixed: errors need our state too (RFC 6749 §4.1.2.1); test extended |
| 7 | P3 | `ratios` inferred from the fit could drop images Flexible accepts on near-square screens | Fixed: `fit::implied_orientation` (only when even a square image exceeds the crop bound); test added |
| 8 | P3 | Tokens refreshed in the background are persisted only at the next `onStop` | Documented as a gate prerequisite |
| 9 | P3 | A Keystore failure after connecting is shown as a failed connection | Documented as a gate prerequisite |
| 10 | P3 | Three comments disagreed with the code | Fixed |

## Device checks (emulator, API 37)

| Check | Status | Evidence (`build/qa/v0.6.0/`) |
|---|---|---|
| Upgrade 0.5.0 → 0.6.0 keeps 5 favourites, 1 collection, 4 downloads | PASS | `after/drawer-*.png` |
| Explore with "Fits my screen": results within 1 s, no "Scan more" | PASS | `before/explore-fit-v050.png`, `after/e02-fit-sequence.png` |
| Strict combination (fit + 4K or larger) still fills | PASS | `after/e03-strict-sequence.png` |
| No results: honest empty state with Reset filters | PASS | `after/e03-no-results-s.png` |
| Drawer filled icons, light and dark, same geometry | PASS | `after/drawer-before-after.png`, `after/download-glyph-compare.png` |
| Font scale 2.0, 360 dp width | PASS | `after/dev-checks.png` |
| Landscape | PASS with a known limitation | `after/dev-landscape.png` (grid is short: no navigation rail yet) |
| Accessibility tree of the drawer (TalkBack labels) | PASS | gear buttons labelled, row icons decorative |
| Same visuals and hero motion with the extracted libraries | PASS | `after/libs-check.png` |
| Physical OnePlus | NOT APPLICABLE | not connected |

## Checks

| Check | Result |
|---|---|
| Rust: fmt, clippy `-D warnings`, `cargo test --workspace` | PASS, 357 tests |
| Android `:app` unit tests | PASS, 533 tests |
| Fluent Icons / motion unit tests (pinned submodules) | PASS, 13 / 64 |
| Android lint `:app:lintRelease` | PASS |
| Instrumented tests (API 37) | PASS, 120 of 121; 1 opt-in live E2E skipped by design |
| Script tests and validators | PASS, 407 Python tests |
| `scripts/ci/preflight.sh full` | READY on `ccdc8ad` |

The first full preflight (on `a2b8660`) failed its emulator smoke: the minified release build
crashed at launch because `AppContainer`'s start-up job could build the engine before the
DeviantArt client config (declared after `init`) was initialised. Fixed in `ccdc8ad` by declaring
it first; preflight then READY. Review APK `build/deliverables/v0.6.0/app-review.apk`, SHA-256
`ffc6ea651b143e2ef065f5b605663d6df0503087a0e307efae375be948f6851c`.

## Known limitations

- DeviantArt is not available to users: licence and `client_id` (D-0601).
- Remote CI of this repository needs submodule access before Actions return.
- Landscape keeps the bottom bar; an adaptive navigation rail is a later item.
- The libraries' API checks replace binary-compatibility-validator, which does not support AGP 9
  built-in Kotlin; Fluent's dump also lists `internal` declarations.
