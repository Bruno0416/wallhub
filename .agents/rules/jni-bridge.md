# JNI bridge rules

Reference: [`docs/architecture/rust-integration.md`](../../docs/architecture/rust-integration.md),
[ADR-0024](../../docs/architecture/decisions/0024-kotlin-rust-jni-bridge.md).

- The bridge lives in `rust/crates/engine_jni` (Rust) and `android/app/.../core/bridge` +
  `core/model` (Kotlin). It is thin: validate input, call `engine`, serialise result or error. No
  business logic in either side of the bridge.
- **Contracts are defined once, in Rust.** Bridged types are the `engine` domain serde types.
  Kotlin mirrors them as `@Serializable` classes in `core/model`; never hand-write a second schema
  or a duplicate model of a bridged type outside `core/model`.
- **Golden fixtures verify the mirror.** A Rust test writes one JSON sample per bridged type to
  `rust/crates/engine_jni/tests/fixtures/` (`UPDATE_FIXTURES=1` to write; drift fails otherwise).
  The Kotlin `ContractFixturesTest` decodes strictly (unknown keys fail) and re-encodes each file.
  A Rust field not mirrored in Kotlin must fail a test. Commit fixtures, Rust and Kotlin together.
- **Wire format.** Four JNI functions on `NativeEngine`: `nativeInit`, `nativeCall`,
  `nativeCancel`, `nativeNextEvent`. Payload is a JSON object keyed by the Rust parameter names;
  methods keep snake_case names; the result is an envelope `{"ok": value}` or
  `{"err": {"kind", "retry_after_ms"}}`. Errors carry a typed `ErrorKind` and never internal text.
- New fields are additive (`#[serde(default)]` in Rust, a default in Kotlin). A breaking change
  updates every Kotlin call site and the method table in `rust-integration.md` in the same PR.
- **No SQLite from Kotlin.** Only the Rust core opens the database. Kotlin never parses provider
  JSON, never builds provider URLs and has no provider HTTP client; the Rust core is the only
  network stack (images included: Coil asks the engine for a cached file).
- **Threading.** Call `nativeCall` and `nativeNextEvent` only from `Dispatchers.IO`, never from the
  main thread. The engine has one runtime; Kotlin never blocks it.
- **Cancellation by request id.** Each call gets a unique id (Kotlin `AtomicLong`); coroutine
  cancellation calls `nativeCancel(id)`; the engine returns `Cancelled`, which is never shown to the
  user and never overwrites newer state. Requests that feed a paginated list carry the `generation`
  assigned by Rust; stale responses are dropped.
- **Events are a pull queue.** Download events are read with `nativeNextEvent(timeoutMs)` by one
  long-lived IO loop shared through `shareIn(WhileSubscribed)`; the engine queue is bounded and
  drops the oldest progress event first. There are no push callbacks from Rust into Kotlin.
- **Large data does not cross the bridge.** Images travel as absolute file paths of cached files.
- **Safety and secrets.** Unsafe code only in `jni_shim`; panics become `Unexpected`; payloads,
  results and secrets are never logged. API keys are passed in memory per call
  (`set_credential`) and never persisted by Rust ([security](security.md)).
- Bridge changes require: Rust dispatch test, regenerated fixtures, Kotlin contract test, a fake in
  `FakeEngineClient` where needed, and an update of the method table in `rust-integration.md`.
