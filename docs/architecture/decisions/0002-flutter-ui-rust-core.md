# 0002. Flutter UI with a Rust core connected by Flutter Rust Bridge

- **Status:** Superseded by [ADR-0026](0026-native-android-frontend.md) (the Flutter UI and Flutter Rust Bridge parts; the embedded Rust core part stays in force). Kept as history.
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [overview](../overview.md), [rust-integration](../rust-integration.md), NFR-MAINTAINABILITY-002, NFR-PERFORMANCE-007, ADR-0008, ADR-0016

## Context

WallHub is a single-owner Android app with logic that is concurrency-heavy (cancellable paged
loading, rate limiting, downloads), data-heavy (SQLite library, caches) and CPU-heavy (colour
extraction). The UI uses the owner's `morph_expressive` Flutter design system. The owner already
maintains Rust code (Huegen) and wants business logic that is testable without a device. Facts
checked on 2026-12-10: Flutter Rust Bridge 2.13.0 is the stable 2.x release (2.14 is beta);
cargokit is its default Android integration; FRB has no built-in cancellation, supports
`StreamSink`, async functions, opaque types, zero-copy `Vec<u8>` and Dart callbacks.

## Decision

1. The UI (rendering, navigation, presentation state, platform glue) is Flutter/Dart.
2. All business logic, HTTP, provider normalisation, pagination, caching, persistence, downloads
   and colour processing live in a Rust core (`engine`) reached through a thin
   `engine_bridge` crate and **Flutter Rust Bridge 2.13.0** (exact, same version for Dart package,
   Rust crates and codegen), cargokit backend, generated code committed and verified in CI.
3. Contracts are defined once in Rust and generated for Dart; Dart never parses provider JSON and
   never opens SQLite.
4. Cancellation is implemented by the core (own tokens); FRB's executor is not relied on for core
   behaviour ([rust-integration](../rust-integration.md)).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| All Dart (`dio`, `drift`, isolates for heavy work) | Colour/image work and download streaming need isolates and manual cancellation; logic is harder to test deterministically; duplicates what Huegen already provides in Rust; provider models would be hand-written in Dart |
| Native Kotlin + Jetpack Compose | Loses the owner's Morph design system and Flutter skills; no reuse of Huegen |
| Flutter with Kotlin business logic over platform channels | Stringly-typed channels, no shared contract generation, Kotlin and Dart both needed for logic |
| Flutter + Rust through hand-written `dart:ffi` or UniFFI | Manual binding maintenance and async/stream handling; FRB generates this |
| FRB with the native-assets backend | Newer (since 2.13.0 beta), cargokit remains the default for compatibility; revisit later |
| Rust-only UI | Not in the owner's design direction |

## Consequences

- Positive: testable core on the host with fixtures; one contract source; no CPU-heavy work on the
  UI isolate; reuse of Rust colour code; small blast radius for provider-specific code.
- Negative / costs: two toolchains (Flutter + Rust/NDK), codegen step and diff check, FRB version
  lock, larger APK than pure Dart, build pitfalls ([troubleshooting](../../engineering/troubleshooting.md)).
- Follow-ups: validate cargokit build with NDK 28.2 and FRB `DartFnFuture` callback in the v0.1.0
  spike; keep a fallback handshake for the storage-commit callback ([downloads](../downloads.md)).
