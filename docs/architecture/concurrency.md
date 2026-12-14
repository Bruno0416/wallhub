# Concurrency

Threading, ownership and cancellation model of the core. Rules:
[`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Concurrency. Planned for v0.1.0.

## Execution contexts

| Context | Runs | Notes |
|---|---|---|
| Kotlin main thread | Composition, ViewModel state updates | No parsing, hashing, decoding, colour work, no I/O except trivial |
| Kotlin `Dispatchers.IO` | Blocking `nativeCall` / `nativeNextEvent` | The caller waits on a channel; bridge functions only forward to the core runtime |
| Core tokio runtime (multi-thread, 2-4 workers) | HTTP, session tasks, timers, orchestration | Never blocked: no sync I/O, no heavy CPU, no lock across `.await` |
| Blocking pool (`spawn_blocking`, max 8 threads) | SQLite calls, file I/O, directory scans, hashing of large files | SQLite uses a dedicated writer plus 3 readers ([data integrity](../data/integrity.md)) |
| Colour worker (semaphore, 2 permits) | Decode small thumbnail, quantise, classify | CPU bounded so the UI keeps cores free ([color-engine](color-engine.md)) |

## Ownership patterns

- **Session task per feed**: owns the session state and receives commands over a bounded `mpsc`
  (capacity 32; commands are coalesced, a full channel drops duplicate `LoadMore`). No shared
  mutable state, therefore no locks for pagination ([pagination](pagination.md)).
- **Services with small shared state** (`RateLimiter`, `ImageCache` index, `CredentialStore`,
  `JobRegistry`) use `std::sync::Mutex`/`RwLock` with critical sections that never contain `.await`
  and never do I/O.
- **Storage**: `Storage` holds one writer `Mutex<Connection>` and a reader pool; every call is a
  closure run in `spawn_blocking`. Long transactions are forbidden (short, bounded work).
- **Events out**: sessions send to the bridge `StreamSink` from their own task; a failed send
  closes the session or download listener.

## Cancellation

```mermaid
flowchart TD
    Core["Core shutdown token"] --> Feed["Feed session token"]
    Feed --> Page["Page request token"]
    Page --> Http["HTTP future / limiter wait"]
    Core --> Dl["Download job token"]
    Core --> Img["Image fetch token (per key, interest-based)"]
```

- `CancelToken` is tokio-util's `CancellationToken`; children are derived with `child_token()`.
- Every `await` point on I/O or the limiter is wrapped in `select!` with `token.cancelled()`.
- Cancelled work releases resources (temp file, in-flight map entry, limiter wait) in a drop guard,
  and never emits a success event.
- `JobRegistry` maps `JobId -> CancelToken` for bridge-addressable jobs (downloads, one-shot
  searches); entries are removed on completion.

## Ordering and idempotency

- Events of one session are totally ordered; the generation tags make cross-session reordering
  harmless.
- Commands are idempotent: `LoadMore` at a cursor already in flight is a no-op; `Cancel` of a
  finished job is a no-op; `feed_close` twice is safe.
- Time-dependent logic uses the injected `Clock`.

## Energy

No background services, timers or polling. Work exists only while the user interacts or a download
runs. Prefetch is one page deep and dropped under load. Colour analysis only runs for items the
user has seen or opened, never as a background crawl ([color-engine](color-engine.md)).

## Verification

Loom-style exhaustive tests are not used (proportionality). Instead: property tests of the session
state machine with random delays, `tokio::time::pause` tests for limiter/backoff, `cargo test`
under `RUST_TEST_THREADS=1` and multi-threaded variants for races, and a stress test of 50
concurrent `LoadMore` calls ([testing strategy](../engineering/testing-strategy.md)).

## Related

[rust-core](rust-core.md) · [rust-integration](rust-integration.md) · [performance](performance.md)
