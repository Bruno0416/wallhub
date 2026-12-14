# 0024. Kotlin to Rust bridge: raw JNI with JSON envelopes

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Supersedes:** [ADR-0022](0022-bridge-api-shape-v010.md) and the Flutter Rust Bridge integration
  (see [ADR-0026](0026-native-android-frontend.md))
- **Related:** [ADR-0025](0025-ratio-faithful-thumbnails.md),
  [rust-integration](../rust-integration.md),
  [session 04 plan](../../project/session-04-native-migration.md)

## Context

The UI moves from Flutter to native Kotlin/Compose (`android/`). The Rust engine
(`rust/crates/engine`) stays: it owns HTTP, providers, pagination, SQLite, downloads and colour
maths. The Flutter Rust Bridge generates Dart only, so a new bridge to the JVM is needed. The
bridge must carry: about 43 request/response methods, cancellation of in-flight calls, a stream
of download events, typed errors without internal text, and no dependency on Android types in
Rust. A sibling project (Prism Mobile) already ships a raw JNI plus JSON bridge.

## Decision

A new crate `rust/crates/engine_jni` (`cdylib` `libengine_jni.so`, plus `rlib` for host tests)
exports four JNI functions on `io.github.bruno0416.app.core.bridge.NativeEngine`:

| Kotlin | Behaviour |
|---|---|
| `nativeInit(configJson): String` | Idempotent. Builds the core and the event sink. |
| `nativeCall(requestId, method, payloadJson): String` | Blocking. Runs the method on the engine runtime. |
| `nativeCancel(requestId)` | Aborts the task of that request. |
| `nativeNextEvent(timeoutMs): String?` | Blocking pull of the next download event. |

1. **Wire format.** Payload: JSON object whose keys are the Rust parameter names; methods keep the
   snake_case names of the former FRB API. Result: envelope `{"ok": value}` or
   `{"err": {"kind": "<ErrorKind>", "retry_after_ms": <u64|null>}}`. `()` results are `null`.
   Types are the existing `engine::domain::model` serde types; no second schema.
2. **Typed on the Kotlin side through fixtures.** `core/model` mirrors every bridged type as
   `@Serializable` classes. A Rust test writes one JSON sample per type to
   `rust/crates/engine_jni/tests/fixtures/` (`UPDATE_FIXTURES=1` to write, drift fails
   otherwise); a Kotlin unit test decodes (strictly: unknown keys fail) and re-encodes each file
   and compares. A Rust field that is not mirrored fails the Kotlin build.
3. **Cancellation.** Each call gets a request id (Kotlin `AtomicLong`). The call is spawned on the
   engine runtime and its `AbortHandle` is stored by id; `nativeCancel(id)` aborts it and the
   blocked `nativeCall` returns `{"err":{"kind":"Cancelled"}}`. A cancel that arrives before the
   call registered is remembered (bounded set) and applied on registration. Kotlin cancellation
   (`CancellationException` while awaiting) calls `nativeCancel`. Dispatch awaits engine futures
   directly (no nested spawn), so aborting drops the real work (HTTP request included).
4. **Events.** The core's download event sink pushes serialised `DownloadEvent` into a bounded
   queue (512). When full, the oldest `Progress` event is dropped first; state changes and commit
   requests survive. One long-lived Kotlin IO loop calls `nativeNextEvent(500)` and is shared
   with `shareIn(WhileSubscribed)`; while nobody listens, events stay in the engine queue.
5. **Threading.** One engine runtime (`Core`), created once. `nativeCall` and `nativeNextEvent`
   block the calling thread, so Kotlin calls them only from `Dispatchers.IO`; the engine
   runtime is never blocked by them (the caller waits on a std channel, never `block_on`).
   Blocking IO inside the engine uses `spawn_blocking` as before.
6. **Safety.** `catch_unwind` around every entry point and task panics surface as `Unexpected`;
   unsafe code exists only in `jni_shim` (the `jni_mangle` exports), everything else is
   `#![deny(unsafe_code)]`. Payloads, results and secrets are never logged.
7. **Debug fixture server.** `nativeInit` accepts an optional `debug_base_urls` map honoured only
   by debug engine builds, as the FRB bridge did.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Flutter Rust Bridge | Generates Dart only; there is no Kotlin target. |
| UniFFI (Kotlin via JNA) | Generates typed Kotlin, but adds JNA (an extra native library and reflection), a UDL/proc-macro surface over every engine type, a code generation step in the build and weaker control over cancellation and the event stream. The engine types already derive serde; a second type system is duplicated work. |
| Raw JNI with hand-written typed signatures (one JNI function per method, jobject marshalling) | Large unsafe surface, verbose, easy to break; JSON strings give one entry point per concern. |
| gRPC/HTTP loopback to a Rust server | Needs a listening socket and a service-like lifecycle, against the "no persistent service" scope. |
| **Raw JNI + JSON envelopes (chosen)** | Four functions, one dependency (`jni`), serde types reused unchanged, typing enforced by golden fixtures, precedent in a sibling project, cancellation and events fit naturally. |

## Consequences

- Positive: small unsafe surface, no code generation, fixtures make drift a test failure on both
  sides, the host test-suite exercises the full JSON path without a JVM.
- Negative / costs: JSON encode/decode on every call (payloads are small; images never cross the
  bridge, only file paths); a Kotlin model change is manual (guarded by the fixture test).
- Follow-ups: remove `engine_bridge` and the Flutter app once parity is verified; wire an Android
  log sink for `tracing` if field diagnostics are needed.
