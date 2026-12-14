# Rust rules

Applies to everything under `rust/`. Architecture: [`docs/architecture/rust-core.md`](../../docs/architecture/rust-core.md).

## Style and tooling

- Edition and MSRV are pinned in `rust/Cargo.toml` (`rust-version`) and `rust/rust-toolchain.toml`.
- `cargo fmt --check`, `cargo clippy --workspace --all-targets -- -D warnings`, and
  `cargo test --workspace` must pass. `#[allow(clippy::…)]` requires a justification comment.
- `Cargo.lock` is committed. CI uses `--locked`.
- `unsafe` is forbidden in our crates (`#![forbid(unsafe_code)]` / `deny`) except the JNI exports
  in `engine_jni/src/jni_shim.rs`.


## Layout (ADR-0023)

- Crates `engine` (no JNI, no Android) and `engine_jni` (JNI bridge, [ADR-0024](../../docs/architecture/decisions/0024-kotlin-rust-jni-bridge.md)). `engine/src`: `domain` (model, errors,
  colour/fit rules, provider port; no I/O crates) ← `application` (library, downloads, feeds) ←
  `data` (providers, SQLite storage) and `infrastructure` (HTTP, image cache); `runtime.rs` wires
  them. Conversions from I/O error types live with their adapter (`data::storage`).
- No product name in crate, module, type or function names; user-visible strings such as the
  HTTP User-Agent are supplied by the app configuration.

## Errors

- Library errors use `thiserror` enums per module (`ProviderError`, `StorageError`,
  `DownloadError`…). No `anyhow` in library APIs.
- Errors crossing the bridge are mapped to one bridge error enum with stable codes
  (`network`, `rate_limited{retry_after}`, `unauthorized`, `not_found`, `invalid_input`,
  `storage`, `cancelled`, `unsupported`, `internal`). Never leak raw provider messages that may
  contain secrets.
- No `unwrap()`/`expect()` on runtime input. Allowed in tests and for proven invariants with a
  comment.

## Logging

- `tracing` with structured fields. Spans per bridge call. Redact credentials via a dedicated
  `Redacted<T>` wrapper whose `Debug`/`Display` prints `***`.

## Concurrency

- One `tokio` multi-thread runtime owned by the core, created once at init.
- Every long operation accepts a cancellation token and checks it at await points.
- Shared state uses explicit owners (`Arc<Mutex/RwLock>` with short critical sections, or
  message passing). Never hold a lock across `.await`.
- CPU-heavy work (image decode, colour extraction, hashing) runs in `spawn_blocking` or a bounded
  worker pool; never on the async I/O threads.

## SQLite

- Library: `rusqlite` with the bundled SQLite ([ADR-0004](../../docs/architecture/decisions/0004-sqlite-rusqlite.md)).
- Only `engine::data::storage` runs SQL. Queries are static strings with bound parameters; never
  `format!` user input into SQL.
- Schema changes only through ordered migrations (`docs/data/migrations.md`), each tested
  from the previous version with fixture data. Migrations are forward-only and transactional.
- Pragmas at open: `journal_mode=WAL`, `foreign_keys=ON`, `busy_timeout`, `synchronous=NORMAL`.
- One writer connection + read connections; writes are short transactions.
- No image BLOBs; store files on disk and paths/metadata in SQL.

## Networking

- One shared `reqwest::Client` (rustls, no OpenSSL) with timeouts (connect, read, total),
  a WallHub `User-Agent`, gzip, and connection pooling.
- Per-provider rate limiter and backoff honouring `Retry-After` and documented quotas.
- Every request is cancellable and tagged with the query generation that issued it.
- Credentials are attached by the provider module from the secure-storage value passed in at
  call time; never cached in logs or SQLite.

## Cache

- Bounded caches (entries and bytes) with explicit TTLs documented in `docs/architecture/cache.md`.
- Cache keys include provider id, normalized query, and credential *presence* (not value).
- Cache invalidation on credential change and on schema/version change.

## Downloads

- Stream to a temporary file in app storage, verify size/type/(hash when provided), then commit
  through the Android storage adapter (MediaStore `IS_PENDING` or SAF); never expose a partial file.
- Check free space before starting; handle cancellation and resume/retry explicitly; clean up
  partial files on failure.
- Download originals only when the provider allows it.

## Colour engine

- Colour maths in OKLab/OKLCH; distances documented with thresholds in
  `docs/architecture/color-engine.md`.
- Heuristic classifications (e.g. "pastel") are labelled as estimates in the UI contract.
- Only analyse images already fetched legitimately (thumbnails/originals the user viewed or
  downloaded). Never crawl a catalogue to build colour indexes.

## Tests

- Unit tests beside the code (`#[cfg(test)]`); integration tests in `tests/`.
- Providers tested against recorded JSON fixtures and a local mock HTTP server; no live network
  in deterministic test suites. Live contract tests are `#[ignore]` and run only on demand.
