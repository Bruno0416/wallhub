# Next session handoff

Purpose: let the next session continue without prior conversation context.
Updated at the end of session 15 (v0.7.0 empty states, same release).

## Session 15 summary

- Empty and error states now show their filled glyph on a Material 3 Expressive shape
  ([record](session-15-v0.7.0-empty-states.md)). Rebuilt into the same v0.7.0 release
  (`version_code` 9, title `v0.7.0`), merged into `main` by PR with a temporary admin bypass that
  was removed afterwards; the tag `v0.7.0` was moved to that merge by owner decision.
- `candidate` no longer exists on GitHub: `delete_branch_on_merge` deleted it when PR #14 merged.
  Recreate it from `main` (needs the owner, the ruleset blocks a direct push) or turn that
  repository setting off before the next promotion.

## Session 14 summary

- WallHub 0.7.0 is public: repository public, tag `v0.7.0` on `main` `72ae1bf` (squash PR #13 into
  `candidate`, promotion PR #14, both merged with a temporary admin bypass that was removed right
  after), GitHub release Latest with the production-signed APK. GitHub Actions stays disabled.
- Store screenshots now show 38 openly licensed artworks (CC BY / CC BY-SA) through the fixture
  server's gallery mode; credits in `design/marketing/store/CREDITS.md`.
- Owner reports (Spanish) in `build/deliverables/v0.7.0/public-release/reports/`.
- Next:
  1. Open a PR from `chore/post-release-v0.7.0` (verify_apk v3.1 regex fix + these docs) when the
     owner decides how to validate PRs while Actions stays off.
  2. Optional: send the Alpha Coders clarification email (draft in the licensing report).
  3. Store listings (Orion Store, F-Droid, IzzyOnDroid) need the owner's own accounts.

## Session 13 summary

- Same branch, on top of session 12: Explore reselect, AMOLED, ripple containment, About redesign
  with a privacy policy and a generated licence inventory, and rebuilt store screenshots
  ([record](session-13-v0.7.0-polish.md)). Preflight full READY on `cfa6cfc`.
- Next:
  1. The owner runs the finger checks on the OnePlus 15
     (`build/deliverables/v0.7.0/session-13/reports/qa-report.md`).
  2. The owner reads the Alpha Coders terms (R-02).
  3. The owner replaces or clears the Alpha Coders images in store slides 02, 04, 06 and 07.
  4. Then the session 12 publication steps.
- After any dependency change run `python3 scripts/release/licence_inventory.py write`; the
  preflight fails while the inventory is out of date.

## Session 12 summary

- Branch `fix/v0.7.0-release-candidate` on top of `feat/v0.7.0`: RC-01, RC-02, RC-03, README and
  store screenshots ([record](session-12-v0.7.0-rc.md)). Motion library submodule at `be68433` on
  its local branch `feat/expressive-tuning` (five commits not pushed).
- Next: owner validates predictive back on the OnePlus 15 with the script in
  `build/deliverables/v0.7.0/session-12/reports/predictive-back-regression.md`, then decides the
  licence, the production key and repository visibility (`reports/release-readiness.md`) before
  any PR, tag or release.

## Repository state

- Session 11 work is on the local branch `feat/v0.7.0` (from `feat/session-10`); the motion
  library submodule points to `a1d7b23` on its local branch `feat/expressive-tuning` (not pushed).
- Default branch `main`; integration branch `candidate`. Work branches go through a PR into
  `candidate`. Session 09 work is on the local branch `feat/v0.6.0`, on top of `feat/v0.5.0`, `feat/v0.4.0`,
  `feat/v0.3.0` and `feat/v0.2.0`
  (no push, no PR, no GitHub Actions while the quota restriction holds). Earlier branches stay
  buildable for their review APKs.
- Project mode: `app`. Version `0.7.0` (`version_code` 8) in [`project.toml`](../../project.toml).
- Clone with submodules: the Fluent Icons and motion libraries are pinned submodules under
  `external/` (`git submodule update --init --recursive`;
  [library integration](../architecture/library-integration.md), ADR-0028).
- The frontend is the native Android app in `android/` (Kotlin, Jetpack Compose, Material 3
  Expressive) over the Rust `engine` through `engine_jni`
  ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md),
  [ADR-0024](../architecture/decisions/0024-kotlin-rust-jni-bridge.md)).
- Status and evidence: [status.md](status.md). Contracts, team scopes, the owner issue matrix
  (UX-01..UX-09) and per-step evidence: [session-05-v0.2.0.md](session-05-v0.2.0.md).
- Session 09 record (UX-01 root cause, library repositories, review, device checks):
  [session-09-v0.6.0.md](session-09-v0.6.0.md); decisions D-0601..D-0603 in [decisions.md](decisions.md).
- Session 08 record (scope, root causes, skills, review, evidence):
  [session-08-v0.5.0.md](session-08-v0.5.0.md); decisions D-0501..D-0503 in [decisions.md](decisions.md).
- Session 07 record (scope, review, evidence): [session-07-v0.4.0.md](session-07-v0.4.0.md);
  decisions D-0401..D-0405 in [decisions.md](decisions.md).
- Session 06 record (decisions D1–D11, bridge contract, evidence):
  [session-06-v0.3.0.md](session-06-v0.3.0.md).
- Local review deliverables (not in Git, not distributable): `build/deliverables/v0.6.0/` (and
  `v0.5.0/`, `v0.4.0/`, `v0.3.0/`, `v0.2.0/` for previous cycles)
  (`app-review.apk`, `SHA256SUMS`, `build-manifest.json`, `qa-report.md`, `screenshots/`,
  `recordings/`).

## Mandatory reading (in order)

1. [`AGENTS.md`](../../AGENTS.md) and [`.agents/README.md`](../../.agents/README.md)
2. [status.md](status.md), [open-questions.md](open-questions.md), [decisions.md](decisions.md)
3. [session-06-v0.3.0.md](session-06-v0.3.0.md), [catalogs](../architecture/catalogs.md),
   [CalyxOS](../providers/calyxos.md), [NASA SVS](../providers/nasa-svs.md),
   [colour engine](../architecture/color-engine.md); then
   [session-05-v0.2.0.md](session-05-v0.2.0.md)
4. [Alpha Coders](../providers/alpha-coders.md) and [risks](../roadmap/risks.md) (R-02)
5. [build-and-test.md](../engineering/build-and-test.md) (toolchain, commands, validation)

## Next steps (after session 11; do not publish without the owner)

1. Owner test of `build/deliverables/v0.7.0/session-11.1-splash/validation/app-0.7.0.apk` (the
   session-11 APK plus the launch animation) on the OnePlus as an upgrade (`adb install -r`, same
   certificate; never uninstall, never `pm clear`). Checklists: the session-11 final report,
   `reports/qa-report.md` and [session-11.1-splash.md](session-11.1-splash.md) (splash on ColorOS).
2. Things only a real device and the owner's key can confirm: Alpha Coders tag suggestions,
   `/tags/{id}` results and local hidden-tag filtering; predictive back feel (finger 1:1, peek,
   cancel, both edges); press-scale feel (UX-03).
3. Owner decisions blocking publication (`reports/distribution-readiness.md`): repository licence,
   public repositories (app and both libraries) or a public releases-only repository, production
   signing key and backup, Android developer verification account.
4. Push the motion library branch `feat/expressive-tuning` (commits `ad671f6`..`a1d7b23`) to the
   library repository before pushing `feat/v0.7.0`; then PR the stacked branches into `candidate`
   when the Actions restriction lifts.
5. Deferred: saving a search from tag/colour/similar results; glass for the two text chips over
   the image.
6. Session 11.1 record: [session-11.1-splash.md](session-11.1-splash.md). Session 11 record: [session-11-v0.7.0.md](session-11-v0.7.0.md). Session 10 record:
   [session-10-mvp-finalization.md](session-10-mvp-finalization.md).

## State at the end of session 05

- Alpha Coders (API 4.0) is the second provider, with bring-your-own personal keys, quota-aware
  client (30/min, 500/day, Retry-After, day budget), 200-page cap, catalogue (mobile default),
  tag suggestions, random single batch and local colour refinement from extracted palettes.
- Owner issues UX-01..UX-09 are implemented and checked on emulators (API 37 and API 31).
- Two independent audits (engine and app) found no P0; every P1/P2 and the visible P3 items were
  fixed with regression tests.
- `scripts/ci/preflight.sh full` was READY on `5739759`; later commits only touch docs.

## State after session 05.1

- Wallpaper Detail follows the app theme (light/dark, Material You), the tile-to-viewer hero is a
  fitted `heroBounds` stand-in (no thumbnail flash on predictive back, cancel restores the
  viewer), swipe up opens the info sheet, double tap zooms 2.5x of the fitted size. Root causes
  and evidence: [status.md](status.md#session-051-detail-viewer-stabilization-still-020).
- Known limitation: the predictive back preview reaches most of the return transition by about
  40% of the gesture (the hero bounds spring is seeked, not linear). Continuity is kept; tuning a
  gesture-linear bounds spec is optional polish.

## State after session 05.2

- Predictive back follows the finger (`SharedImageFlight`), the viewer has one image surface and
  pages horizontally through the opening session. This resolves the 05.1 limitation above.
  Record and contracts: [session-05.2-viewer-navigation.md](session-05.2-viewer-navigation.md).
- Verified locally: unit, instrumented (API 37, 94 tests), lint, `scripts/ci/preflight.sh full`
  READY on `2dd58aa`; recordings in `build/deliverables/v0.2.0/recordings/s052/`. Re-run preflight
  full on the final SHA before any candidate push (this docs commit follows it).
- Still to do: exercise the pager from Downloads, tag/similar Results and Alpha Coders on a device
  (unit-tested only; Alpha Coders needs the owner's key in the install).
- Known limit: sequence ids are lost after process death (single-wallpaper viewer then).

## State after session 05.3

- Viewer motion refined (300 ms `Emphasized` open and close; predictive back follows the finger,
  cancel springs back from the release position, commit continues from it). Record:
  [session-05.3-motion-refinement.md](session-05.3-motion-refinement.md).
- Open items found while verifying, both pre-existing: a back gesture in the first ~200 ms of the
  opening shows the grid until release (Navigation 3 interrupting the push); one frame can draw
  the original at the wrong scale when it replaces the preview (viewer image layer).

## State after session 06

- v0.3.0 implemented as a local review build: CalyxOS Wallpapers (207 items, 3 collections) and
  NASA SVS (60 items, 4 page collections plus 2 thematic) as curated providers over embedded
  versioned indexes, explicit on-device refresh, credits and licences, OKLab palette search
  (Any / Full palette), saved palettes (schema v3), tones, "Find similar colours" from details.
- Evidence and QA: [status.md](status.md) and [session-06-v0.3.0.md](session-06-v0.3.0.md).
- Known limits: tones-v1 thresholds are engineering values (96 of 207 CalyxOS items are
  Monochrome); greys and near-neutrals pass the 0.10 OKLab bound, so a palette search also
  matches neutral posters; 26 CalyxOS items have no author in `sources.yml`; the viewer does not
  retry a failed full-resolution load by itself when the connection comes back.

## Next steps

1. Owner review of the 0.3.0 review APK, screenshots, recordings and `qa-report.md`.
2. Re-verify NASA SVS after its move to science.nasa.gov (announced for 2026-12-16): page API,
   file host (`assets.science.nasa.gov`), and run "Check for updates" on a device. Update
   [nasa-svs.md](../providers/nasa-svs.md) and the builder hosts if URLs change.
3. Calibrate tones-v1 on a labelled sample before relying on Monochrome / Pastel in marketing.
4. Carried from 0.2.0: live Alpha Coders check with the owner's key, R-02 terms decision, free-space
   pre-flight, API 29/30 glass check, API 31 jank, Flutter removal, OQ-002, OQ-003.
   **Do not start v0.4.0. Do not publish v0.2.0 or v0.3.0.**

## Waiting on the owner

1. Review the 0.3.0 review APK and QA report.
2. R-02 terms decision and a personal Alpha Coders key for the live check.
3. OQ-001 confirmation, OQ-002 automation GitHub App and OQ-003 production signing key.
