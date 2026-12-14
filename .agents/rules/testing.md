# Testing rules

Strategy: [`docs/engineering/testing-strategy.md`](../../docs/engineering/testing-strategy.md).

## Required tests per change type

| Change | Required |
|---|---|
| Rust domain/service logic | Unit tests for normal, edge and error paths |
| Provider module | Fixture normalization tests, query-builder tests per capability, pagination edge cases, mock-server integration test |
| SQLite migration | Upgrade test from previous schema with fixture data; integrity check (`PRAGMA foreign_key_check`, `integrity_check`) |
| Bridge API | Rust dispatch test + regenerated golden fixtures + Kotlin contract test (`ContractFixturesTest`) |
| ViewModel | Unit test with `FakeEngineClient` (stale generation, cancellation, error keeps results) |
| Screen | Compose UI tests for each state (loading, ready, empty, error, offline, auth) |
| Platform adapter | Instrumented test on an emulator (MediaStore, Keystore) plus JVM tests for the pure logic |
| Visual component | Previews/screenshots (light, dark, large text) in the PR |
| CI/release script | Unit tests in `scripts/tests/` with fixtures and mocked `gh`/network |
| Bug fix | A regression test that fails before the fix |

## Determinism

- Deterministic suites never call real provider APIs, never depend on wall-clock time without
  injection, and never depend on test order.
- External API contract tests are separate, opt-in (`#[ignore]` / tagged), and cannot decide a
  release.
- Smoke tests on the emulator use a local fixture server, not Wallhaven.

## Honesty

- Never delete, skip (`skip:`, `#[ignore]` added to a previously passing test), or loosen
  assertions to make CI pass. If a test is wrong, fix the test in its own commit and explain why.
- Report results with the real command and output. Tests that could not run are BLOCKED or
  NOT APPLICABLE, never PASS.
- Flaky tests are bugs: open an issue, do not retry-until-green.
