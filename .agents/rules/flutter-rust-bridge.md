# Flutter Rust Bridge rules

Reference: [`docs/architecture/flutter-rust-bridge.md`](../../docs/architecture/flutter-rust-bridge.md).

- The bridge API lives only in `rust/crates/engine_bridge/src/api/`. It is thin: validate input,
  call `engine`, map results and errors. No business logic.
- Bridge DTOs are plain data (structs/enums of primitives, `String`, `Vec`, `Option`,
  nested DTOs). Core domain types are not exposed directly unless they are already plain data.
- One-shot operations are `async` functions returning `Result<T, BridgeError>`.
- Progress and event flows (downloads, paginated loading events) use FRB `StreamSink`. Each stream
  has a documented termination condition and is closed on cancellation.
- Cancellation: long operations take or return an operation id / opaque cancel handle; Dart
  cancels on dispose or supersession. Cancelled operations end with `BridgeError::Cancelled`,
  never with a late success that overwrites newer state.
- Every request that feeds a paginated list carries the `generation` id assigned by Rust; Dart
  ignores responses whose generation is stale.
- Large binary data (image bytes) crosses the bridge only when necessary, as `Vec<u8>`/zero-copy
  buffers; prefer passing file paths of cached files.
- Generated code (Dart in `app/lib/core/bridge/generated/`, Rust glue in `engine_bridge`) is **committed**
  and **verified in CI**: CI re-runs the pinned `flutter_rust_bridge_codegen generate` and fails on
  any diff (`git diff --exit-code`). Codegen version equals the `flutter_rust_bridge` runtime
  version on both sides.
- Never edit generated files by hand. Never hand-write Dart duplicates of DTOs.
- Bridge changes require: contract tests in Rust (serialization round-trip / mapping), a Dart test
  exercising the generated API with a test core, and an update of the bridge doc.
- Breaking a bridge signature is a breaking change for the app only (not public), but must still
  update every Dart call site in the same PR.
