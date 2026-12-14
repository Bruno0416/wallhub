# Session 07: v0.4.0 provider expansion, catalogue cleanup and expressive refinement

Record of session 07 (2026-12-11), branch `feat/v0.4.0` (local only: no push, no PR, no GitHub
Actions, no tags, no release). Scope: [v0.4.0](../roadmap/v0.4.0.md). Decisions D-0401..D-0405 in
[decisions](decisions.md); licence gate in the [licence audit](../providers/license-audit.md).

## Scope delivered

| Area | Result |
|---|---|
| Wallpapers.com | Daily pick, random one at a time, keyword lookup (max 60, no paging); optional key; credit link; download `PendingPermission` |
| ArtPexels | User's key + `x-app-package`; search, categories/sub-categories, orientation, four sorts, page pagination; download `PendingPermission` |
| NexWall | Keyless preview (demo endpoint, cached 30 min, own budget); with key: search (min 2 chars), categories, four sorts, pages, quota from headers; download `DisplayOnly`; short-lived image cache |
| Download authorisation | `Capabilities::download` enforced by the engine (`DownloadNotAuthorized`) at start, retry and transfer; UI hides saving in detail, menu and downloads and offers "Open on <provider>" |
| CalyxOS retirement | Registry, drawer, settings, bundled index, builder adapter, tests removed; retired-provider table keeps name and image host; schema v4 flag; stored index deleted at start |
| Library names | `provider_names` (active + retired) for library, collections, downloads, detail |
| Filled-first | Grouped list rows draw `IconPair.filled`; every call site migrated |
| Docs | Provider documents, licence audit, decisions, open questions, risks, roadmap v0.4.0/v0.5.0, migrations, downloads, bridge method table, CHANGELOG, README |

## Team and scopes

Orchestrator (this session): contracts (domain model, provider port, registry, retired table,
cache retention, download gate, migration v4, bridge), CalyxOS removal, docs, integration,
QA. Subagents with disjoint write scopes, no git operations: Wallpapers.com, ArtPexels, NexWall
(Rust modules and their tests), catalogue tests port to NASA SVS, Android discovery/detail
surfaces, Android settings/drawer/icons. Web research was done by the orchestrator only
(subagents cannot fetch pages in this environment).

## Evidence

| Check | Command | Result |
|---|---|---|
| Rust format | `cargo fmt --all -- --check` | PASS |
| Rust lint | `cargo clippy --workspace --all-targets -- -D warnings` | PASS (no issues) |
| Rust tests | `cargo test --workspace` | PASS (466 after the review fixes) |
| Bridge fixtures | `UPDATE_FIXTURES=1 cargo test -p engine_jni --test fixtures`, then without | PASS |
| Kotlin unit tests | `./gradlew :app:testDebugUnitTest` | PASS (517 tests, 0 failures) |
| Android lint | `./gradlew :app:lintDebug` | PASS (0 errors) |
| Instrumented | `./gradlew :app:connectedDebugAndroidTest` (API 37, `.dev` package) | PASS (110; the live download E2E is opt-in with `-e e2e true` and was skipped) |
| Full preflight | `scripts/ci/preflight.sh full` | READY on the final SHA (report under `build/preflight/`) |
| Architecture / secrets / agents | `scripts/validation/check_*.py` | PASS |

## Independent review

A reviewer without the session's context read the diff. No P0.

| # | Sev | Finding | Outcome |
|---|---|---|---|
| 1 | P1 | Short-lived image sweep ran only on NexWall fetches | Fixed: swept on any image fetch; test |
| 2 | P1 | Saved items of providers without a detail endpoint broke after a restart | Fixed: `has_detail_lookup` + library snapshot fallback; test |
| 3 | P1 | NexWall spent a daily request per opened item | Fixed: listed items answer from the list response; test |
| 4 | P1 | Keyless NexWall showed Search, sort and collections it cannot honour | Fixed: key prompt in Search, hint chip in Explore, key setup in Results |
| 5 | P2 | Demo budget kept in memory, no single-flight | Documented ([nexwall](../providers/nexwall.md#known-limitations)) |
| 6 | P2 | Demo penalty survived adding a key | Fixed: limiter reset on credential change |
| 7 | P2 | `DownloadAuthorization` defaulted to authorised | Fixed: `PendingPermission` in Rust and Kotlin |
| 8 | P2 | Missing refusal and sweep tests | Fixed: retry refusal and sweep tests |
| 9-13 | P3 | `.part` names, save-again default, empty tags, Results notices, credit host | Fixed |
| 14 | P3 | Downgrade to 0.3.x refused after migration 4 | Documented ([migrations](../data/migrations.md)) |

Found during emulator QA and fixed: Wallpapers.com showed "Licence unknown" (now the provider's
terms), the "Open on Wallpapers.com" button truncated (now "Open page" with the full accessible
name), tiles and the viewer read "Wallpaper, Wallpaper" / "Wallpaper, " for unknown sizes, and
the display-only settings text suggested downloading.

Emulator scenarios E01-E10, screenshots and the APK are recorded in the QA report of the
deliverables folder and summarised in [status](status.md).

## Related

[Status](status.md) - [Next session](next-session.md) - [Licence audit](../providers/license-audit.md)
