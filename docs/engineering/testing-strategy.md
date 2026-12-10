# Testing strategy

How WallHub is tested across Rust, the bridge, Dart, widgets, goldens, integration and emulator
smoke. Binding rules: [`.agents/rules/testing.md`](../../.agents/rules/testing.md) (required tests
per change type, determinism, honesty). Requirement-to-test planning:
[`docs/product/traceability.md`](../product/traceability.md), which defines the stable test-group
handles used below. Nothing exists yet; all tests are planned for v0.1.0 and built together with the
code they cover.

## 1. Pyramid

```mermaid
flowchart TD
    Smoke["Emulator smoke (T-E2E) - few, against local fixture server"]
    Int["Flutter integration + bridge tests with a real core and fixtures"]
    Wid["Widget and golden tests (T-W) - many, fake bridge"]
    RI["Rust integration (T-RI) - fixtures + in-process mock server"]
    RU["Rust unit and property tests (T-RU) - most"]
    RU --> RI --> Wid --> Int --> Smoke
```

| Layer | Handle | Scope | Runs on |
|---|---|---|---|
| Rust unit/property | `T-RU-*` | Pure logic: query builders, normalisers (from fixtures), pagination state machine, rate limiter, cache LRU, colour maths, classifiers, migrations, redaction | Every PR (`cargo test`) |
| Rust integration | `T-RI-*` | Real services against the in-process fixture server and in-memory/temp SQLite: provider flows, pagination cases, downloads with a fake `StorageCommitter`, failure injection | Every PR |
| Bridge contract | `T-RI-*` (bridge) | DTO round trips, error-code mapping table, stream termination, cancellation | Every PR |
| Dart unit | `T-W-*` (notifiers) | Riverpod notifiers with a mocked `RustLibApi` (stale generation, cancellation, error keeps results) | Every PR (`flutter test`) |
| Widget and golden | `T-W-*` | Each state (loading, ready, empty, error, offline, auth), capability-driven controls, accessibility semantics, text scale, themes | Every PR |
| Flutter integration | `T-E2E-*` | `integration_test` with the real Rust core (host or emulator) against the fixture server | Candidate pushes |
| Emulator smoke | `T-E2E-*` | Install the signed/candidate APK on an API 35 x86_64 emulator, cold start, browse fixture provider, search, favorite, download to MediaStore, kill and restart | Candidate and main (release) |
| Contract (live) | `T-RI-*` tagged `#[ignore]` | Real provider APIs, one call per endpoint, to detect drift | On demand only; never gates a release |
| Manual device | `T-MD-*` | Performance on a reference device, TalkBack, gallery visibility, kill/restore | Before release, evidence recorded |
| CI static | `T-CI-*` | Lints, lockfiles, FRB diff, manifest permissions/services, secret scan, dependency review | Every PR |

## 2. Determinism

- No live network in deterministic suites. Providers are tested against **recorded JSON fixtures**
  (`rust/crates/wallhub_core/tests/fixtures/<provider>/`, trimmed real responses with date and
  endpoint, no keys) and an **in-process mock HTTP server** (`axum`-based, dev-dependency).
- The same server is exposed as `examples/fixture_server.rs` for the emulator: it serves
  provider-shaped routes plus image files, with scripted behaviour (delay, status, truncated body,
  `Retry-After`, redirects) selected by a query/path convention documented in the file header. Debug
  builds receive `debug_base_urls` through `CoreConfig` and cleartext is allowed only to
  `10.0.2.2`/`127.0.0.1` through the debug network security config.
- Time: injected `Clock` and `tokio::time::pause` in Rust tests; `FakeAsync`/`clock` in Dart. No test
  sleeps on wall-clock time.
- Randomness: fixed seeds (colour K-means seed 42; property tests record their seed on failure).
- Tests are independent and order-free; temp dirs per test.

## 3. What each Rust area must prove

| Area | Must be proven by tests |
|---|---|
| Query builder | Every capability produces the exact documented parameters; unsupported values rejected; `topRange` only with toplist; colour mapping table |
| Normaliser | Fixture in, expected summary out; unknown/missing fields tolerated; hostile URLs dropped |
| Pagination | The 15 mandatory cases in [pagination](../architecture/pagination.md#4-cases) plus the property-based state machine |
| Rate limiter, retry | Token bucket maths, `blocked_until`, daily quota, backoff schedule with manual clock |
| Cache | LRU eviction by size, atomic writes, single-flight, interest counting, invalidation on credential change |
| Storage | Migrations ([migrations](../data/migrations.md)), constraints, collector never removes referenced rows, WAL kill/recover |
| Downloads | State machine, validation failures, cancel at every state, duplicate rules, orphan cleanup, fake adapter |
| Device fit | Class boundaries and exact-arithmetic cases: see [fit-my-screen boundary tests](../product/requirements.md#specification-hypotheses-to-validate-on-real-devices-in-m6m9) |
| Colour | Maths reference values, nearest-of-29 table test, classifier golden set with recorded precision, determinism |
| Redaction | A fake key never appears in captured logs, URLs, errors or DB |
| Bridge | Mapping of every `BridgeError` code; stream ends on cancel/close; no secret in any DTO |

## 4. Dart and UI

- The generated API is wrapped behind Riverpod providers; tests override them with fakes
  (`ProviderContainer`).
- Widget tests cover capability-driven rendering (a provider without a capability shows no control;
  `LocalRefinement` shows the "refines loaded results" label), the content/load state matrix and
  semantics.
- Goldens: Flutter default test fonts, fixed device size and pixel ratio, light and dark, text scale
  1.0 and 2.0 for key screens. `--update-goldens` is only run deliberately and reviewed in the PR.
- UI smoke selectors use semantics identifiers/keys, never localised literal strings (lesson from
  the Prism emulator work, [troubleshooting](troubleshooting.md#emulator-smoke-lessons)); smoke forces
  the English locale.

## 5. Commands per layer

| Layer | Command (from repo root) |
|---|---|
| Rust format/lint | `cargo fmt --manifest-path rust/Cargo.toml --check` and `cargo clippy --manifest-path rust/Cargo.toml --workspace --all-targets --locked -- -D warnings` |
| Rust tests | `cargo test --manifest-path rust/Cargo.toml --workspace --locked` |
| Rust live contract (opt-in) | `WALLHUB_LIVE=1 cargo test --manifest-path rust/Cargo.toml -p wallhub_core -- --ignored` |
| Rust deny/audit | `cargo deny --manifest-path rust/Cargo.toml check` and `cargo audit` once adopted |
| FRB verification | `flutter_rust_bridge_codegen generate` then `git diff --exit-code -- app/lib/src/rust rust/crates/wallhub_bridge/src` |
| Dart analyse/test | `cd app && flutter analyze && flutter test` |
| Flutter integration | `cd app && flutter test integration_test -d <emulator>` with the fixture server running |
| Emulator smoke | `scripts/tests/` entry point (owned by DevOps/QA), documented there |
| Docs/agents validation | `python3 scripts/validation/check_docs.py` and `check_agents.py` |

Exact CI wiring is in `docs/release/` and [`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md).

## 6. Pagination case test map

The 15 cases map to test groups so the traceability matrix can reference them. The first column is
the test function in `rust/crates/wallhub_core/tests/pagination_cases.rs`.

| Test | Case | Handle |
|---|---|---|
| `typing_while_pending` | 1 | `T-RI-PAGING-CONCURRENCY` (new) |
| `provider_switch_before_response` | 2 | `T-RI-PROVIDER-DOWN-ISOLATION`, `T-RI-PAGING-CONCURRENCY` |
| `filter_change_during_page_load` | 3 | `T-RI-PAGING-CONCURRENCY`, `T-RU-GENERATION` |
| `return_to_explored_provider` | 4 | `T-RU-SNAPSHOT-LRU`, `T-RI-PAGING-CACHE` (new) |
| `connection_lost_during_pagination` | 5 | `T-RI-PAGING-END-EMPTY-DUP-401-429-OFFLINE` |
| `http_429` | 6 | `T-RI-PAGING-END-EMPTY-DUP-401-429-OFFLINE`, `T-RU-RATELIMIT` |
| `repeated_images_across_pages` | 7 | `T-RI-PAGING-END-EMPTY-DUP-401-429-OFFLINE` |
| `local_filter_empties_page` | 8 | `T-RU-LOOKAHEAD` |
| `random_seed_preservation` | 9 | `T-RI-RANDOM-SEED` |
| `end_of_results` | 10 | `T-RI-PAGING-END` |
| `retry_after_error` | 11 | `T-RI-PAGING-END-EMPTY-DUP-401-429-OFFLINE` |
| `stale_cache` | 12 | `T-RI-PAGING-CACHE` (new) |
| `api_key_changed_or_removed` | 13 | `T-RI-401`, `T-RI-PAGING-CACHE` |
| `out_of_order_cancelled_response` | 14 | `T-RU-PAGINATION-SM`, `T-RU-GENERATION` |
| `simultaneous_scroll_events` | 15 | `T-RI-PAGING-CONCURRENCY`, `T-W-SCROLL-RESTORE` |

`T-RI-PAGING-CONCURRENCY` and `T-RI-PAGING-CACHE` are mapped in the
[traceability matrix](../product/traceability.md) (FR-PAGINATION-001..-005, FR-PROVIDER-008/-009).

## Traceability

Approach: every test carries the requirement ids it covers in a doc comment or test description
(`// covers: FR-PAGINATION-003, FR-PAGINATION-005` in Rust; `// covers:` comment or test `tags:` in
Dart). A validation script (`scripts/validation/check_traceability.py`, owned by QA/DevOps, planned)
extracts the ids and checks two things: every `Must` requirement in
[`requirements.md`](../product/requirements.md) appears in at least one test of a version that has
shipped, and every id found in a test exists. [`traceability.md`](../product/traceability.md) holds the
planning view (requirement to story to planned test group); the script produces the actual coverage
report. Coverage percentage is not a gate; requirement coverage is.

## 7. Evidence and honesty

Results are reported as PASS / FAIL / BLOCKED / NOT APPLICABLE with the real command and output.
Flaky tests are bugs, tracked as issues, never retried until green. A test is not skipped or
loosened to pass CI ([testing rules](../../.agents/rules/testing.md)).

## Related

[coding-standards](coding-standards.md) · [troubleshooting](troubleshooting.md) · [observability](observability.md) ·
[pagination](../architecture/pagination.md)
