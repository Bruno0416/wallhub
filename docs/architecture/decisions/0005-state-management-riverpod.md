# 0005. Manual Riverpod 3 for presentation state

- **Status:** Superseded by [ADR-0026](0026-native-android-frontend.md) (presentation state is now Kotlin `ViewModel` + `StateFlow`). Kept as history.
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0002](0002-flutter-ui-rust-core.md), [ADR-0017](0017-pagination-model.md), [state-management.md](../state-management.md), [.agents/rules/android.md](../../../.agents/rules/android.md)

## Context

The Flutter app holds presentation state only; logic is in Rust. Requirements that shape the choice:

- Independent exploration state per provider (query, filters, results, cursor, scroll), switched from a drawer without
  resetting the others ([ADR-0003](0003-single-active-provider.md)).
- FRB exposes async functions and streams (downloads, loading events); state must map to them without boilerplate.
- Tests must replace the bridge with fakes.
- Minimal tooling: no hand-written `build_runner`/`freezed` code or `build_runner` step of our own. FRB-generated code may itself need `freezed` and `build_runner` (see Follow-ups).

Facts (pub.dev, checked 2026-12-10): `flutter_riverpod` 3.5.0 (MIT, Dart ^3.12); `riverpod_generator` 4.0.10 exists but is optional.

## Decision

Use `flutter_riverpod` 3.x with **manually written** `Notifier`, `AsyncNotifier`, `StreamProvider` and `.family`
providers. Do not use `riverpod_generator`, `riverpod_annotation`, `build_runner` or `freezed` in hand-written code. Conventions
are in [state-management.md](../state-management.md): family keyed by provider id, immutable state, bridge reached
only through an abstract facade overridden in tests, `select` for fine-grained rebuilds, scroll offsets stored in
state but applied through widget `ScrollController`s.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Riverpod with codegen | Adds `build_runner` and generated files for little gain; a second generation pipeline beside FRB |
| flutter_bloc 9 | Needs manual instance lifecycle per provider and more boilerplate for query/filter/cursor; no family equivalent |
| signals / ChangeNotifier | No built-in family, disposal or async state; would reimplement Riverpod |
| Provider + own notifiers | Superseded by Riverpod; weaker testing and async support |

## Consequences

- Positive: per-provider isolation by construction; direct mapping of FRB futures and streams; simple fakes; no codegen.
- Negative / costs: slightly more boilerplate than codegen; `family` and `ref` usage conventions must be kept by review.
- Follow-ups: if Riverpod mutations leave experimental status they may be adopted for favourite/download actions
  (needs a note here, not a new ADR, if the decision is unchanged).
- Follow-up (2026-12-10, amendment, decision unchanged): FRB 2.x translates a Rust `enum` with data into a
  `@freezed sealed class` in the generated Dart (source: <https://cjycode.com/flutter_rust_bridge/guides/types/translatable/detailed/enum>,
  accessed 2026-12-10). The generated bridge code under `app/lib/core/bridge/generated/` may therefore require `freezed_annotation`
  (runtime) and `freezed` plus `build_runner` (dev) and a `build_runner` run inside the codegen step. Whether the codegen
  invokes `build_runner` itself, and the exact dev dependencies, was not confirmed from the docs: verify in the M2 spike
  and record the result in [rust-integration.md](../rust-integration.md). The rule here applies to hand-written code
  only: no `riverpod_generator`, no `freezed` for state, no hand-run `build_runner`.
