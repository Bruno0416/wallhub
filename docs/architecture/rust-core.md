# Rust core

Internal design of `engine`: how it is initialised, structured and shut down. Rules are in
[`.agents/rules/rust.md`](../../.agents/rules/rust.md); module ownership in
[module-boundaries](module-boundaries.md). Planned for v0.1.0.

## Core object

One `Core` value is created by `init_core(CoreConfig)` and shared as `Arc<Core>`; it owns every
service. There are no `static` singletons except the `tracing` subscriber and the JNI registry.

```rust
// conceptual
pub struct CoreConfig {
    pub data_dir: PathBuf,      // from the Kotlin app (`context.filesDir`): library.db
    pub cache_dir: PathBuf,     // app cache dir: thumbs/, previews/, tmp/downloads/
    pub app_version: String,
    pub locale: String,         // BCP 47, for provider Accept-Language only if documented
    pub log_level: LogLevel,
    pub debug_base_urls: Option<HashMap<ProviderId, Url>>, // honoured only in debug builds (fixture server)
}

pub struct Core {
    runtime: Handle,                 // tokio runtime owned by the core
    storage: Storage,
    http: HttpClient,
    providers: ProviderRegistry,
    feeds: FeedManager,
    images: ImageCache,
    library: LibraryService,
    downloads: DownloadManager,
    colors: ColorService,
    credentials: CredentialStore,    // in-memory only
    jobs: JobRegistry,
}
```

Initialisation order (all steps fallible, each returns a typed error):

1. Install `tracing` subscriber with redaction layer ([observability](../engineering/observability.md)).
2. Create the tokio multi-thread runtime (`worker_threads = clamp(cores, 2, 4)`, `max_blocking_threads = 8`).
3. Open SQLite, set pragmas, run migrations ([migrations](../data/migrations.md)). Failure is fatal
   and surfaced as `BridgeError::Storage` with a recovery screen, never ignored.
4. Build `HttpClient`, `ProviderRegistry` (static descriptors), cache indexes (lazy directory scan
   in the blocking pool), services.
5. Mark stale downloads (`running` rows from a previous process become `failed(interrupted)`).

`shutdown()` cancels all jobs, flushes the log ring buffer and checkpoints WAL. Android may kill
the process without calling it; correctness never depends on it ([integrity](../data/integrity.md)).

## Provider and feed flow

```mermaid
sequenceDiagram
    participant D as Kotlin ViewModel
    participant B as engine_jni
    participant F as FeedManager
    participant P as Provider (wallhaven)
    participant N as net (limiter + client)
    D->>B: feed_open(provider, query, sink)
    B->>F: open(provider, query)
    F->>F: normalise query, create/reuse FeedSession, generation g
    F->>P: search(query, cursor, token)
    P->>N: GET /search (rate-limited, cancellable)
    N-->>P: JSON
    P-->>F: PageResult (normalised)
    F->>F: drop if generation != g, dedup, refine
    F-->>D: FeedEvent::ItemsAppended(g, items) via sink
```

## Conventions

- **Services take `&self` and are `Send + Sync`**; mutable state sits behind explicit owners
  (`Mutex` with short critical sections, never held across `.await`) or inside a session task that
  receives commands over an `mpsc` channel. Each `FeedSession` is such a task, which serialises
  its own state transitions without locks ([concurrency](concurrency.md)).
- **Errors**: `thiserror` enum per module; conversions in `error`; mapping to the bridge error in
  `engine_jni` ([error-handling](error-handling.md)).
- **Time**: injected `Clock` trait (system clock in prod, manual in tests) for TTLs, backoff and
  rate limiter; `tokio::time::pause` for async tests. Persisted times are Unix epoch milliseconds
  (`INTEGER`), UTC.
- **Ids**: local row ids are SQLite `INTEGER PRIMARY KEY`; `JobId`/`FeedId` are process-local
  monotonic `u64` (no `uuid` dependency).
- **No global mutable caches**: caches are fields of services with bounds ([cache](cache.md)).
- **Panics**: `panic = "unwind"` in release so `engine_jni` catches them (`catch_unwind`) and returns an `Unexpected` envelope; the core
  treats any caught panic as `internal` error, logs it, and keeps running. Poisoned mutexes are
  recovered (`into_inner`) because state is rebuildable.
- **`#![forbid(unsafe_code)]`** in `engine`; `engine_jni` denies it except in `jni_shim.rs`
  ([rust rules](../../.agents/rules/rust.md)).

## Testing hooks

`Core::new_for_test(TestConfig)` takes in-memory SQLite, temp dirs, a manual clock and a base URL
pointing at an in-process fixture server, so integration tests run the real services without a
network ([testing strategy](../engineering/testing-strategy.md)).

## Related

[concurrency](concurrency.md) · [networking](networking.md) · [rust-integration](rust-integration.md)
