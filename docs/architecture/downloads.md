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
| Android storage adapter (Kotlin, called through a Dart callback) | Writing the finished temp file into MediaStore or a SAF folder, free-space query, existence check of saved files |
| Dart | Start/cancel/retry intents, progress UI, choosing the SAF folder (Kotlin picker), forwarding adapter calls |

Rust does not use JNI. The adapter is registered at init as `StorageCommitter`, a Dart closure
passed through FRB (`DartFnFuture`); Dart implements it with a `MethodChannel` to Kotlin. If the
FRB callback proves unsuitable in the v0.1.0 spike, the fallback is an explicit event handshake
(`DownloadEvent::ReadyToCommit` then `downloads_commit_result`) with the same semantics.

```rust
// conceptual
pub trait StorageCommitter {
    async fn free_bytes(&self, target: Destination) -> Result<u64, CommitError>;
    async fn commit(&self, req: CommitRequest) -> Result<Committed, CommitError>;   // temp file -> final location
    async fn exists(&self, uri: &str) -> Result<bool, CommitError>;
    async fn is_metered(&self) -> Result<bool, CommitError>;
}
pub struct CommitRequest { pub temp_path: String, pub display_name: String, pub mime: String, pub destination: Destination }
pub enum Destination { MediaStorePictures { folder: String } /* Pictures/<folder>, default WallHub */, Saf { tree_uri: String } }
pub struct Committed { pub content_uri: String, pub final_name: String, pub bytes: u64 }
```

## 2. Destinations

| Android | Default | Optional |
|---|---|---|
| API 29+ (all supported devices; minSdk 29) | MediaStore `Images` with `RELATIVE_PATH = Pictures/<folder>` (default `WallHub`), `IS_PENDING=1` while writing, then `0`; no storage permission needed for files the app owns | User-chosen folder through the Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`, persisted URI permission); stored in `app_preferences` |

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
([schema](../data/schema.md)). `Validating` is transient and not persisted.

## 4. Flow

```mermaid
sequenceDiagram
    participant D as Dart
    participant M as DownloadManager
    participant N as net
    participant A as StorageCommitter (Dart -> Kotlin)
    D->>M: download_start(provider, id)
    M->>M: duplicate check (provider,id) then queue
    M->>A: free_bytes(destination), temp dir free space
    M->>N: GET original (no credentials on CDN host)
    N-->>M: stream chunks
    M->>M: write .part, sha256 incremental, emit progress (max 4/s)
    M->>M: validate magic bytes, size, hash dedup
    M->>A: commit(temp_path, name, mime, destination)
    A-->>M: content_uri
    M->>M: delete temp, row = succeeded, emit Succeeded
    M-->>D: DownloadEvent stream
```

## 5. Rules

- **Source**: `Provider::download_source` returns the original URL, expected size/MIME if known and
  whether the item is downloadable. Items with `PerItem` licence restrictions that forbid download
  are refused with `Unsupported`.
- **Temp file**: `<cache_dir>/tmp/downloads/<job>.part` on the same internal volume as the cache;
  deleted on success, failure, cancel and at startup if orphaned.
- **Free space**: needed = `2 x expected_size + 16 MiB` (temp copy plus final copy) using the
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
  items); there is no "download all/folder/page" action. **Wi-Fi only** (FR-DOWNLOAD-014): Dart
  passes the preference and the adapter's `is_metered()` answer at `download_start`; Rust refuses to
  start a metered download when the toggle is on and leaves the item `queued` with reason
  `waiting_for_unmetered` (re-evaluated on the next user action or app resume, no polling).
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
stalls and cancellation at each state; a fake `StorageCommitter` for success, space and failure;
Android instrumented/emulator test for the real MediaStore and SAF paths
([testing strategy](../engineering/testing-strategy.md)).

## Related

[local-library](local-library.md) · [security](security.md) · [`docs/data/schema.md`](../data/schema.md) · [error-handling](error-handling.md)
