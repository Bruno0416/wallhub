# Downloads

How an original wallpaper gets from a provider into the user's gallery: streaming, validation,
atomic commit through the Android storage adapter, progress, cancellation, duplicates and recovery.
Rules: [`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Downloads. Requirement area FR-DOWNLOAD
([requirements](../product/requirements.md#fr-download)); ids are cited inline. Planned for v0.1.0. WallHub has no bulk download
feature (ADR-0003 context, Wallhaven FAQ asks not to mass download).

## 1. Responsibilities

| Part | Owns |
|---|---|
| Rust `downloads` | Queue, state machine, streaming to a temp file, size/type/hash validation, duplicate policy, persistence of `downloads` rows, events |
| Android platform adapter (Kotlin `MediaStorePublisher` driven by `DownloadCommitter`) | Publishing the verified temp file into MediaStore, existence check of saved files |
| Kotlin app | Start/cancel/retry intents, progress UI, answering `ReadyToCommit` events and acknowledging them to the engine |

Rust does not call Android APIs. The commit is an explicit event handshake over the JNI bridge
([ADR-0024](decisions/0024-kotlin-rust-jni-bridge.md), [rust-integration](rust-integration.md)):

1. After validation the engine moves the row to `AwaitingCommit` and queues a
   `ReadyToCommit` event carrying a `CommitRequest { download_id, temp_path, display_name, mime }`.
2. Kotlin reads the event (`nativeNextEvent`), publishes the file with `MediaStorePublisher`, and
   calls `download_commit_done(download_id, content_uri)` or
   `download_commit_failed(download_id, kind)`.
3. `downloads_pending_commits` returns the requests still waiting, so an interrupted run is
   recovered at the next start; `download_mark_missing` records a completed download whose
   published file no longer exists.

The pre-flight free-space check described in section 5 is a design rule that the v0.1.0 engine
does not implement (no `free_bytes` call exists on the bridge); at publish time the platform adapter
maps `ENOSPC` to `InsufficientSpace`.

## 2. Destinations

| Android | Default | Optional |
|---|---|---|
| API 29+ (all supported devices; minSdk 29) | MediaStore `Images` with `RELATIVE_PATH = Pictures/<folder>` (the product folder name, injected as `BuildConfig.PRODUCT_NAME`), `IS_PENDING=1` while writing, then `0`; no storage permission needed for files the app owns | A user-chosen Storage Access Framework folder is not implemented in the native app (not in the v0.1.0 scope) |

Source: Android Developers, "Access media files from shared storage"
(<https://developer.android.com/training/data-storage/shared/media>, accessed 2026-12-10): on
Android 10+ no storage permission is needed for media the app owns; `IS_PENDING` gives exclusive
access until written; `RELATIVE_PATH` hints the location. Because `minSdk` is 29
([ADR-0016](decisions/0016-android-targets-and-toolchain.md)), there is no legacy
`WRITE_EXTERNAL_STORAGE` path.

## 3. State machine

```mermaid
stateDiagram-v2
    [*] --> Queued
    Queued --> Running: slot free (1 at a time)
    Running --> Validating: stream complete
    Validating --> Committing: checks pass
    Committing --> Succeeded: adapter ok
    Running --> Failed: network / size / space
    Validating --> Failed: type, size, hash mismatch
    Committing --> Failed: adapter error
    Queued --> Cancelled
    Running --> Cancelled
    Failed --> Queued: retry (manual)
    Succeeded --> [*]
    Cancelled --> [*]
    Failed --> [*]
```

`downloads.status` values: `queued, running, committing, succeeded, failed, cancelled`
([schema](../data/schema.md)); in the bridge model `Committing` is `AwaitingCommit` and
`Succeeded` is `Completed`, and `Missing` marks a completed download whose published file is gone.
`Validating` is transient and not persisted.

## 4. Flow

```mermaid
sequenceDiagram
    participant K as Kotlin (repository, committer)
    participant M as DownloadManager
    participant N as net
    participant A as MediaStorePublisher
    K->>M: download_start(summary)
    M->>M: duplicate check (provider,id) then queue
    M->>N: GET original (no credentials on CDN host)
    N-->>M: stream chunks
    M->>M: write .part, sha256 incremental, emit progress (max 4/s)
    M->>M: validate magic bytes, size, hash dedup
    M-->>K: event ReadyToCommit(download_id, temp_path, name, mime)
    K->>A: publish(temp_path, name, mime)
    A-->>K: content_uri
    K->>M: download_commit_done(download_id, content_uri)
    M->>M: delete temp, row = completed
    M-->>K: event Changed (nativeNextEvent)
```

## 5. Rules

- **Authorisation (v0.4.0)**: a download starts only when the provider declares
  `capabilities.download == Authorized` (Wallhaven and Alpha Coders since v0.5.0).
  `PendingPermission` and `DisplayOnly` (used by Wallpapers.com, ArtPexels and NexWall until their
  retirement in v0.5.0, and kept for future providers) are refused with `DownloadNotAuthorized` at `start`, `retry` and before the
  transfer, before any request; the app hides the action and offers "Open on <provider>". The
  status per provider comes from the [licence audit](../providers/license-audit.md). Items of a
  retired provider (CalyxOS; NASA SVS, Wallpapers.com, ArtPexels, NexWall since v0.5.0) cannot be
  downloaded again (only "Remove from list" is offered); existing files and records are kept.

- **Source**: `Provider::download_source` returns the original URL, expected size/MIME if known and
  whether the item is downloadable. Items with `PerItem` licence restrictions that forbid download
  are refused with `Unsupported`.
- **Temp file**: `<cache_dir>/tmp/downloads/<job>.part` on the same internal volume as the cache;
  deleted on success, failure, cancel and at startup if orphaned.
- **Free space** (design rule, not implemented in v0.1.0): needed = `2 x expected_size + 16 MiB` (temp copy plus final copy) using the
  provider-reported size or `Content-Length`; checked for the temp volume and the destination via
  the adapter. Failure: `InsufficientSpace` before any bytes are fetched.
- **Validation** (all must pass): HTTP 200; `Content-Type` in `image/jpeg|png|webp`; magic bytes
  match the type and the extension; body length equals `Content-Length` when present and does not
  exceed 100 MiB; if the provider reported an exact size and differs, the download fails as
  `SizeMismatch` (truncation). The final extension comes from the detected type, not the URL.
- **Progress**: events `{id, bytes_done, bytes_total?, state}` at most 4 per second and on state
  change; `bytes_total` unknown shows indeterminate progress.
- **Cancel**: `download_cancel(id)` cancels the token, the stream is dropped, `.part` removed,
  row `cancelled`. Cancel during `Committing` waits for the adapter (short) and then removes the
  committed file if cancellation was requested first.
- **Retry**: manual only, new attempt (`attempt + 1`), restarts from byte 0. HTTP range resume is not
  used in v0.1.0 because CDN support is undocumented; images are small. One automatic retry for
  transient transport errors (same policy as [networking](networking.md#retry-and-backoff)).
- **Concurrency** (FR-DOWNLOAD-013): one download at a time; user taps queue up (cap 10 waiting
  items); there is no "download all/folder/page" action. **Wi-Fi only** (FR-DOWNLOAD-014): not
  implemented in the v0.1.0 native app: `Preferences` has no such toggle and `ConnectivityMonitor`
  only exposes the metered state ([android-platform](android-platform.md#connectivitymonitor)).
  Tracked in the [parity matrix](../project/parity-matrix.md).
- **Duplicates**: by identity (FR-DOWNLOAD-005, FR-LIBRARY-011): a `succeeded` row for
  `(provider, external_id)` whose file still exists (`exists(uri)`) returns `AlreadyDownloaded` and the
  UI lets the user cancel or download again. By content (FR-LIBRARY-012, v0.2.0): after validation the
  `sha256` is stored; rows sharing a hash are surfaced as a **hint** ("same file as ...") through the
  `idx_downloads_sha256` lookup. Content duplicates are never merged, skipped or deleted
  automatically.
- **Reuse**: if the original is already complete in the preview cache and its hash/size check
  passes, the commit uses that file and no second fetch happens.
- **Names**: default template `<provider>-<external_id>.<ext>` (provider-id based per FR-DOWNLOAD-014),
  restricted to `[A-Za-z0-9._-]`; the destination folder name is a preference (default `WallHub`);
  MediaStore/SAF resolve name collisions.
- **Metadata**: the `downloads` row stores provider, external id, source page URL, final URI, MIME,
  bytes, `sha256`, timestamps, attempt and error code. No EXIF rewriting. Attribution text is shown in
  the app, not embedded.
- **Credentials**: the original is fetched without credentials unless the provider descriptor marks
  the host as credentialed for the item's purity. Wallhaven NSFW originals may require the key; this
  is unverified and tracked as an open question.
- **Incomplete downloads on startup**: rows `running`/`committing` become `failed(interrupted)`;
  `.part` files without a running job are deleted; a `committing` row whose temp file is gone is
  checked with `exists(uri)` and corrected to `succeeded` or `failed`.
- **No persistent service**: downloads run only while the process lives; the user sees `interrupted`
  after a kill and can retry ([android-integration](android-integration.md)).

## 6. Tests

State machine unit tests; fixture-server tests for truncation, wrong MIME, oversize, 404, slow
stalls and cancellation at each state; a fake `MediaStorePublisher` for success, space and failure (`DownloadCommitter` tests);
Android instrumented/emulator test for the real MediaStore path (`MediaStorePublisherTest`)
([testing strategy](../engineering/testing-strategy.md)).

## Related

[local-library](local-library.md) · [security](security.md) · [`docs/data/schema.md`](../data/schema.md) · [error-handling](error-handling.md)
