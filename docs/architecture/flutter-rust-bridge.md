# Flutter Rust Bridge integration

Contract design between Dart and the Rust core. Binding rules:
[`.agents/rules/flutter-rust-bridge.md`](../../.agents/rules/flutter-rust-bridge.md). Version and
toolchain decisions: [ADR-0002](decisions/0002-flutter-ui-rust-core.md),
[ADR-0016](decisions/0016-android-targets-and-toolchain.md). Planned for v0.1.0.

## 1. Version lock

`flutter_rust_bridge` (Dart package), the Rust crate `flutter_rust_bridge` and
`flutter_rust_bridge_codegen` are pinned to the **same exact version (2.13.0)**; `^` ranges are not
used for them. A CI step compares `pubspec.lock`, `Cargo.lock` and `flutter_rust_bridge_codegen --version`
and fails on mismatch. Upgrading is one PR: bump all three, regenerate, run all bridge tests. The
2.14 line is beta as of 2026-12-10 and is not used (source: crates.io API and FRB releases,
accessed 2026-12-10).
Integration backend: cargokit (FRB default); the native-assets backend is not used.

## 2. API shape

Location: `rust/crates/engine_bridge/src/api/*.rs`; Dart output `app/lib/core/bridge/generated/`.

| Kind | Rust signature pattern | Dart result |
|---|---|---|
| One-shot query/command | `pub async fn f(args) -> Result<T, BridgeError>` | `Future<T>` that throws `BridgeError` |
| Event flow | `pub async fn feed_open(.., sink: StreamSink<FeedEvent>) -> Result<FeedId, BridgeError>` | `Stream<FeedEvent>` plus returned id |
| Cancellable job | returns/accepts `JobId`; `pub fn cancel_job(JobId)` | Dart holds the id |
| Dart callback into Rust | `DartFnFuture<R>` argument (storage commit) | Dart closure |
| Sync | only trivial pure getters (`app_info()`); never I/O | direct value |

> **As implemented in v0.1.0:** see [ADR-0022](decisions/0022-bridge-api-shape-v010.md) —
> request/response feeds, one download event stream, commit handshake, FRB mirrors, no `freezed`.
> The sketch below is the original design.

Core operations (conceptual, final names fixed at implementation):

```rust
// core.rs
init_core(cfg: CoreConfigDto, committer: impl Fn(CommitRequest) -> DartFnFuture<CommitResult>) -> Result<CoreInfo, BridgeError>
set_credential(provider: String, secret: Option<String>) -> Result<(), BridgeError>   // memory only
set_runtime_hints(h: RuntimeHints)   // { battery_saver, metered, wifi_only }, from Dart on resume/change; gates prefetch and downloads
memory_pressure()                    // drops loaded pages of live feeds, keeps queries
// providers.rs
list_providers() -> Vec<ProviderDescriptorDto>
// feed.rs
feed_open(provider, query: SearchQueryDto, sink: StreamSink<FeedEvent>) -> Result<FeedOpened, BridgeError>
feed_load_more(feed: FeedId, generation: u64) / feed_retry(..) / feed_refresh(..) / feed_close(feed)
// images.rs
image_request(r: ImageRef, variant: ImageVariant) -> Result<ImageFile, BridgeError>   // path + dimensions
image_release(r: ImageRef, variant)                                                   // interest counting
// library.rs, downloads.rs (download_start, download_cancel, events stream), colors.rs, diagnostics.rs
```

### DTO rules

- Plain data only: structs/enums of `String`, integers, `bool`, `f32/f64`, `Vec`, `Option`, nested
  DTOs. No `Arc`, trait objects, `reqwest`/`rusqlite` types, `PathBuf` (use `String`).
- Identifiers cross as `(provider_id: String, external_id: String)`; local row ids as `i64`.
  Timestamps as `i64` epoch millis. Enums are Rust enums (generated sealed classes in Dart).
- Core domain types are exposed only when already plain; otherwise the bridge defines a DTO and a
  `From` conversion with a unit test per conversion (round-trip/mapping).
- Capability descriptors, filter definitions and error kinds are data, so the UI renders from them
  ([provider-system](provider-system.md)).
- DTOs never contain secrets. Credentials only travel in `set_credential` and are wrapped in
  `Redacted` immediately inside Rust.

## 3. Async, streams, cancellation

- FRB runs async Rust on its own thread pool by default; `engine` uses **its own** tokio
  runtime (created in `init_core`) and bridge functions `spawn` onto it via `core.runtime`, so core
  behaviour does not depend on FRB's executor.
- **Streams**: `StreamSink<T>` per feed and per download queue. Each has a documented end:
  feed stream ends on `feed_close`, on Dart cancelling the subscription (a failed `sink.add` is
  treated as close), or on core shutdown; the download stream lives for the app session.
  Events are small (`ItemsAppended` carries one page of summaries, about 24 items).
- **Cancellation** is not provided by FRB. The core owns `CancelToken`s (tokio-util
  `CancellationToken`): every job registers one in `JobRegistry`; `feed_close`, `cancel_job`,
  supersession by a new generation and core shutdown cancel them. Cancelled work ends with
  `BridgeError::Cancelled` or silently by dropping (for stream-fed work) and **never** emits a late
  success. Dart cancels on `ref.onDispose` and when a newer query supersedes.
- **Generation**: every `FeedEvent` carries `generation`. Dart discards events whose generation is
  not the one it currently holds; Rust additionally drops stale results before emitting
  ([pagination](pagination.md)).
- **Ordering**: events of one feed are emitted in order by the session task; Dart applies them
  sequentially in a notifier.

## 4. Errors

`BridgeError` is one enum with stable codes (see [error-handling](error-handling.md)): `Network`,
`RateLimited{retry_after_ms}`, `Unauthorized`, `NotFound`, `InvalidInput{field}`, `Storage`,
`Cancelled`, `Unsupported`, `Internal`. Messages are redacted, short and not localised; Dart maps
codes to localised strings. Stream errors are in-band `FeedEvent::LoadChanged(error(..))`, not
stream failures, so a failed page never kills the subscription.

## 5. Lifecycle and initialisation

1. `main()` calls `RustLib.init()` (FRB library load) once.
2. A Riverpod `engineProvider` (`FutureProvider`, bound in `app/bootstrap/dependencies.dart`) calls `init_core` with directories
   (`path_provider`), reads stored credentials from `flutter_secure_storage` and calls
   `set_credential` for each configured provider, registers the storage-commit callback, then
   resolves. UI shows a splash until it completes; failure shows a recovery screen with log export.
3. Providers depend on `engineProvider`; none call the bridge before it resolves.
4. App backgrounded: running downloads continue only while the process lives (no service,
   [android-integration](android-integration.md)); feeds are paused implicitly (no polling).
5. Dart hot restart: FRB reinitialises; `init_core` is idempotent and returns the existing core
   when called twice with the same config (debug convenience).

## 6. Minimising copies

- Images never cross as bytes in normal flows: Rust writes to the cache and returns a file path;
  Flutter reads the file with `Image.file`/`ResizeImage` ([ADR-0018](decisions/0018-image-loading-and-thumbnail-cache.md)).
- Pages cross as one `Vec<WallpaperSummary>` per event. A summary has only fields needed for the
  grid (ids, thumbnail refs, dimensions, small flags); detail fields load on demand.
- If bytes must cross (for example an export), return `Vec<u8>` from an async function so FRB uses
  its zero-copy path for byte buffers (FRB docs, "zero-copy"); never pass large buffers on the sync API.
- No chatty per-item calls for grid data: one event per page, `image_request` per visible tile only
  with interest counting and a concurrency cap in Rust ([cache](cache.md)).

## Generated code validation

Generated Dart and Rust glue are committed. CI (`scripts/ci/`) runs, with pinned versions:

1. version equality check (section 1);
2. `flutter_rust_bridge_codegen generate` then `git diff --exit-code` over `app/lib/core/bridge/generated/`,
   `rust/crates/engine_bridge/src/frb_generated.rs`;
3. `cargo test -p engine_bridge` (DTO conversion round-trips, error mapping table);
4. Dart test using the generated API against a mocked `RustLibApi` and, in integration tests,
   against a real core with fixtures.

Codegen needs libclang on the runner (FRB ffigen requirement); see
[troubleshooting](../engineering/troubleshooting.md).

## 7. Generated code and freezed / build_runner

FRB 2.x translates a Rust `enum` with data into a `@freezed sealed class` in Dart (source:
<https://cjycode.com/flutter_rust_bridge/guides/types/translatable/simple-correspondence> and
<https://cjycode.com/flutter_rust_bridge/guides/types/translatable/detailed/enum>, accessed 2026-12-10). Consequently the
generated code in `app/lib/core/bridge/generated/` may require `freezed_annotation` (runtime) and `freezed` + `build_runner` (dev
dependencies), and codegen may run `build_runner` to emit `*.freezed.dart`. Not confirmed from the docs: whether
`flutter_rust_bridge_codegen generate` invokes `build_runner` itself and which exact packages/versions are needed.
**Verify in the M2 spike**, then record the result here and in [dependencies](../engineering/dependencies.md). Project rule
([ADR-0005](decisions/0005-state-management-riverpod.md)): no hand-written `freezed`/`build_runner` code; they appear only
as generated-bridge tooling. Generated files stay committed with the CI diff check.

## Related

[rust-core](rust-core.md) · [concurrency](concurrency.md) · [`.agents/rules/flutter-rust-bridge.md`](../../.agents/rules/flutter-rust-bridge.md)
