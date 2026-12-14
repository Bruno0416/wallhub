# Session 10 — MVP finalization, disk cleanup, DeviantArt sign-in

Branch `feat/session-10` (local, from `feat/v0.6.0` at `15eaf35`; no push, no PR, no GitHub
Actions). Version unchanged: `0.6.0`, `version_code` 7. Decisions D-1001..D-1003 in
[decisions.md](decisions.md).

## Scope

1. Safe cleanup of build outputs, with a maintenance script and prevention
   ([disk maintenance](../engineering/disk-maintenance.md)).
2. DeviantArt client `86723`: separate account, content and distribution gates; sign-in testable
   in debug and review builds; content still closed (licence BLOCKED_PENDING_PERMISSION).
3. OAuth fixes OAuth-01..06 ([deviantart](../providers/deviantart.md#session-10-gaps-fixed-and-live-checks),
   [ADR-0027 amendment](../architecture/decisions/0027-oauth-account-tokens.md#amendment-2026-12-12-session-10)).
4. Explore: same gap above and below the filter chips.
5. Store research ([store readiness](../distribution/store-readiness.md)).

## Root causes

- **Disk.** Cargo never prunes: 308 stale copies of the `engine` test binary filled
  `rust/target/debug/deps` (19 GB of 31 GB); a merged agent worktree held 7.7 GB; the retired
  Flutter snapshot kept 5.7 GB of build output.
- **Redirect refused.** DeviantArt re-serialises the registered `scheme:/path` as
  `scheme://path` and appends `iss`; the exact comparison would have refused every real sign-in.
  Found by tapping Connect on the emulator and probing the live authorize endpoint.
- **Explore gap.** The 48 dp touch-height chip row was pinned to the top of its 56 dp band:
  4 dp above the chips, 12 dp below (8/16 for filter chips). The row is now centred and the band
  uses `exploreSectionGap` on both sides.

## Device checks

Emulator `Medium_Phone`, API 37, Chrome.

| Check | Result |
|---|---|
| DeviantArt absent from the drawer, Explore and Search; present only under Settings > Account sign-in tests ("Sign-in only · not offered for browsing") | PASS |
| Connect opens DeviantArt's own login page in a Custom Tab | PASS |
| Custom Tab in the app's task above the single `MainActivity` (OAuth-02) | PASS |
| Redirect activity disabled before, enabled only while pending, disabled after (OAuth-06) | PASS |
| App process killed while the tab is open; redirect to a cold start restores and settles the flow (OAuth-01) | PASS |
| A replayed redirect after the flow ended is not resolvable | PASS |
| A forged `state` while waiting keeps the real flow waiting | PASS |
| An invalid code is reported as "The authorization was not accepted" | PASS |
| Full sign-in with a real DeviantArt account (session 10.1, review build) | PASS |
| Restore after force stop; disconnect; no secrets in logcat | PASS |
| Real token refresh and revocation result | NOT VERIFIED |
| Physical OnePlus | NOT APPLICABLE (not connected) |

Evidence: `build/qa/session-10/oauth/`, `build/qa/session-10/explore-spacing/`.

## Explore spacing measurements

Measured from the accessibility tree (search bar bottom to chip top, chip bottom to first tile).

| Configuration | Above chips | Below chips |
|---|---|---|
| Before (v0.6.0 review build), 412 dp, dark | 4 dp | 12 dp |
| After, 412 dp, dark | 8 dp | 8 dp |
| After, 412 dp, light, font scale 1.3 | 8 dp | 8 dp |
| After, 360 dp, light | 8 dp | 8 dp |

(± 0.4 dp pixel rounding at 420 dpi.)

## Independent review

Adversarial review of `15eaf35..HEAD` (OAuth, storage, concurrency, gates, cleanup script):
0 P0, 0 P1, 1 P2, 4 P3.

| # | Severity | Finding | Resolution |
|---|---|---|---|
| ADV-1 | P2 | A failed start-up restore let the next `onStop` or account event delete the stored grant | Fixed: `persistChanged` waits for a successful restore; regression test |
| ADV-2 | P3 | Every `InvalidInput` redirect was silent, so a future redirect drift would leave the sign-in waiting with no error | Fixed: silent only while the real flow is still pending, otherwise "not accepted"; tests |
| ADV-3 | P3 | A persist waiting on a sign-in could hold back the shared download event stream | Fixed: account events conflated |
| ADV-4 | P3 | Cleanup guard missed Cargo/Gradle running inside the repository without its path in argv | Fixed: also checks each process's working directory |
| ADV-5 | P3 | Removing a clean worktree also removed its ignored files (`.env`, keystores) | Fixed: worktrees with ignored files other than build output are kept |

Accepted residual risks (documented, not fixed): the redirect activity can stay enabled after a
pending flow expires without a redirect, until the next start-up or sign-in action; the
receiver toggle assumes one account provider (true today); `iss` is checked only when present
(single authorization server, RFC 9207 allows it); a bridge error from `oauth_pending` right after
`oauth_start` leaves the flow to expire after 10 minutes.

## MVP release readiness (session 10.1)

Verdict: **functionally complete as a private MVP; not ready for public distribution.** No tag,
release, push or remote run was made.

| Area | State |
|---|---|
| Core features (Explore with real provider filters, search, detail viewer, favourites, collections, downloads to the gallery, colour search, settings, light/dark/Material You, English/Spanish) | Verified across sessions 05–10; preflight READY on `40f0f2a`, instrumented 120/121 (opt-in live E2E skipped) |
| Providers offered | Wallhaven (key optional) and Alpha Coders (user's own key); one at a time |
| DeviantArt | Sign-in works with the real client 86723 (debug and review builds only); browsing and downloads stay disabled |
| DeviantArt licence | BLOCKED_PENDING_PERMISSION: the API licence names Sta.sh only; issue #388 unanswered (R-04). Not to be offered publicly until DeviantArt confirms in writing |
| Production signing | Not created. Plan in [android signing](../release/android-signing.md); key, two offline backups and the SHA-256 needed first |
| Android developer verification | Not registered; limited (free, 50 devices) or full (US$25, ID) account to decide ([store readiness](../distribution/store-readiness.md)) |
| Private dependencies | Fluent Icons and motion libraries are private submodules; remote CI and any public source release need access or publication, and each needs a licence |
| CI/CD | GitHub Actions unused while the quota restriction holds; stacked branches `feat/v0.2.0`..`feat/session-10` not pushed; remote Candidate gate never run on this code |
| Repository licence and hosting | Proprietary, private; anonymous APK downloads need a public home |

Required before a public release: owner go-ahead; production key and backups; push through a PR
into `candidate` with the Candidate gate green; library access for CI; a public home and a
privacy policy; Android developer verification account; DeviantArt excluded (or written
permission).
