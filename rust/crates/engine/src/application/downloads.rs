//! Original downloads: streaming to a temp file, validation, duplicate policy, commit through
//! the platform storage adapter (event `ReadyToCommit`, answered by `commit_done`/`commit_failed`).
//! Owner: downloads team (B3).
//!
//! Lifecycle of one download:
//!
//! `Queued` -> `Running` (streams into `<temp>/<id>.part`) -> validation -> rename to
//! `<temp>/<id>.<ext>` -> `AwaitingCommit` + `ReadyToCommit` event -> the platform adapter
//! publishes the file and answers `commit_done` (`Completed`, temp file deleted) or
//! `commit_failed` (`Failed`, the verified temp file is **kept** so a retry only re-commits).
//!
//! The original bytes are never modified. Credentials are never sent: the request carries no
//! authentication of any kind and the URL must belong to the provider's image hosts, before and
//! after redirects.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use md5::Md5;
use sha2::{Digest, Sha256};
use tokio::io::AsyncWriteExt;
use tokio::sync::{Semaphore, watch};

use crate::application::library::LibraryService;
use crate::data::providers::{ProviderRegistry, retired};
use crate::data::storage::{self, Storage, downloads as db, wallpapers};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    CommitRequest, DownloadEvent, DownloadEventKind, DownloadRecord, DownloadState,
    DuplicatePolicy, ErrorKind, WallpaperKey, WallpaperSummary,
};
use crate::domain::provider::{CancelToken, Provider};
use crate::infrastructure::net::{
    HttpClient, map_reqwest_error, redact_url, retry_after_ms, status_error,
};

pub type EventSink = Arc<dyn Fn(DownloadEvent) + Send + Sync>;

/// Maximum simultaneous transfers; the rest stay `Queued`.
const MAX_CONCURRENT: usize = 2;
/// Progress is reported every this many bytes...
const PROGRESS_BYTES: u64 = 256 * 1024;
/// ...or this often, whichever comes first.
const PROGRESS_INTERVAL: Duration = Duration::from_millis(150);
/// Hard cap for an original without a trustworthy length (512 MiB).
const MAX_ORIGINAL_BYTES: u64 = 512 * 1024 * 1024;
/// How long `cancel` waits for the transfer task to wind down.
const CANCEL_WAIT: Duration = Duration::from_secs(10);

pub struct DownloadManager {
    inner: Arc<Inner>,
}

struct Inner {
    storage: Storage,
    http: HttpClient,
    registry: Arc<ProviderRegistry>,
    temp_dir: PathBuf,
    sink: Mutex<Option<EventSink>>,
    active: Mutex<HashMap<i64, Arc<ActiveDownload>>>,
    permits: Arc<Semaphore>,
}

struct ActiveDownload {
    cancel: CancelToken,
    done: watch::Receiver<bool>,
}

/// Removes the download from the active table and wakes `cancel` waiters, even on panic.
struct ActiveGuard {
    inner: Arc<Inner>,
    id: i64,
    done: watch::Sender<bool>,
}

impl Drop for ActiveGuard {
    fn drop(&mut self) {
        self.inner
            .active
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .remove(&self.id);
        let _ = self.done.send(true);
    }
}

/// A fully received, validated file in the temp directory.
struct Verified {
    path: PathBuf,
    mime: &'static str,
    ext: &'static str,
    sha256: String,
    md5: String,
    bytes: u64,
}

impl DownloadManager {
    pub fn new(
        storage: Storage,
        http: HttpClient,
        registry: Arc<ProviderRegistry>,
        temp_dir: PathBuf,
    ) -> CoreResult<Self> {
        std::fs::create_dir_all(&temp_dir)?;
        Ok(Self {
            inner: Arc::new(Inner {
                storage,
                http,
                registry,
                temp_dir,
                sink: Mutex::new(None),
                active: Mutex::new(HashMap::new()),
                permits: Arc::new(Semaphore::new(MAX_CONCURRENT)),
            }),
        })
    }

    /// Marks `Running`/`Queued` rows of a dead process as failed (interrupted), deletes orphan
    /// temp files. Returns how many rows were marked.
    ///
    /// Kept: verified files of rows that are `AwaitingCommit`, or `Failed` with a recorded hash
    /// whose provider may still publish it (a failed commit that `retry` re-commits without
    /// downloading again: an active provider that authorises downloads, or a retired one that
    /// did). Any other retained file can never be committed: it is regenerable temp data and is
    /// deleted; its row stays `Failed` and is otherwise untouched. Files already published to
    /// shared storage are never touched. An `AwaitingCommit` row whose file vanished becomes
    /// `Failed` (`StorageFailure`).
    pub async fn recover_on_start(&self) -> CoreResult<u32> {
        let inner = &self.inner;
        let marked = inner
            .storage
            .call(|conn| db::mark_interrupted(conn, storage::now_ms()))
            .await?;
        let rows = inner.storage.call(|conn| db::list(conn)).await?;
        let keep: HashMap<i64, bool> = rows
            .iter()
            .map(|r| {
                let keep = r.state == DownloadState::AwaitingCommit
                    || (r.state == DownloadState::Failed
                        && r.sha256.is_some()
                        && inner.may_commit_retained(&r.summary.key.provider_id));
                (r.id, keep)
            })
            .collect();

        let dir = inner.temp_dir.clone();
        let present = tokio::task::spawn_blocking(move || -> CoreResult<Vec<i64>> {
            let mut present = Vec::new();
            let entries = match std::fs::read_dir(&dir) {
                Ok(e) => e,
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => return Ok(present),
                Err(e) => return Err(e.into()),
            };
            for entry in entries.flatten() {
                let path = entry.path();
                let Some(name) = path.file_name().and_then(|n| n.to_str()) else {
                    continue;
                };
                let id = name.split('.').next().and_then(|s| s.parse::<i64>().ok());
                let is_part = name.ends_with(".part");
                match id {
                    Some(id) if !is_part && keep.get(&id).copied().unwrap_or(false) => {
                        present.push(id);
                    }
                    _ => {
                        if path.is_file() {
                            let _ = std::fs::remove_file(&path);
                        }
                    }
                }
            }
            Ok(present)
        })
        .await
        .map_err(|e| CoreError::unexpected(format!("recover task: {e}")))??;

        for row in rows
            .iter()
            .filter(|r| r.state == DownloadState::AwaitingCommit && !present.contains(&r.id))
        {
            tracing::warn!(download = row.id, "verified file missing at start");
            inner
                .set_state(
                    row.id,
                    DownloadState::Failed,
                    Some(ErrorKind::StorageFailure),
                )
                .await?;
        }
        Ok(marked)
    }

    /// Replaces the event sink (one listener per app session).
    pub fn set_event_sink(&self, sink: EventSink) {
        *self.inner.sink.lock().unwrap_or_else(|p| p.into_inner()) = Some(sink);
    }

    /// Starts (or, by duplicate policy, reuses) a download of the original file.
    ///
    /// Returns the existing record when the wallpaper is already being downloaded or waiting to
    /// be committed, or when it is `Completed` and the policy is `Skip`. A `Missing` record never
    /// blocks a new download. Errors: `DownloadNotAuthorized` when the provider's terms do not
    /// authorise saving files (`Capabilities::download`), `ContentRestricted` when
    /// `original_url` is not an image URL of the wallpaper's provider.
    pub async fn start(&self, summary: WallpaperSummary) -> CoreResult<DownloadRecord> {
        let inner = &self.inner;
        inner.downloadable_provider(&summary)?;
        let policy = LibraryService::new(inner.storage.clone())
            .preferences()
            .await?
            .duplicate_policy;

        let key = summary.key.clone();
        let latest = inner
            .storage
            .call(move |conn| db::find_latest_by_key(conn, &key))
            .await?;
        if let Some(existing) = &latest {
            let reuse = match existing.state {
                DownloadState::Queued | DownloadState::Running | DownloadState::AwaitingCommit => {
                    true
                }
                DownloadState::Completed => policy == DuplicatePolicy::Skip,
                _ => false,
            };
            if reuse {
                return Ok(existing.clone());
            }
        }

        let copy_suffix = match &latest {
            Some(l) if l.state == DownloadState::Completed => {
                Some(to_base36(storage::now_ms().unsigned_abs()))
            }
            _ => None,
        };
        let name = display_name(&summary, copy_suffix.as_deref());
        let mime = summary.mime.clone();
        let row_summary = summary.clone();
        let inserted = inner
            .storage
            .call(move |conn| {
                let now = storage::now_ms();
                let wallpaper_id = wallpapers::upsert(conn, &row_summary, now)?;
                let id = db::insert(conn, wallpaper_id, &name, mime.as_deref(), now)?;
                db::get(conn, id)?.ok_or_else(|| CoreError::unexpected("inserted row missing"))
            })
            .await;
        let record = match inserted {
            Ok(r) => r,
            // A concurrent start of the same wallpaper won the race: share its download.
            Err(e) if e.kind == ErrorKind::AlreadyExists => {
                let key = summary.key.clone();
                return inner
                    .storage
                    .call(move |conn| db::find_latest_by_key(conn, &key))
                    .await?
                    .ok_or(e);
            }
            Err(e) => return Err(e),
        };
        inner.emit(changed_event(record.clone()));
        Inner::spawn_task(inner, record.clone());
        Ok(record)
    }

    /// Cancels a transfer, or discards a verified file that was not committed yet. Returns once
    /// the transfer task has finished, so no late success can follow. Terminal states are a no-op.
    pub async fn cancel(&self, download_id: i64) -> CoreResult<()> {
        let inner = &self.inner;
        let active = inner
            .active
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .get(&download_id)
            .cloned();
        if let Some(active) = active {
            active.cancel.cancel();
            let mut done = active.done.clone();
            let _ = tokio::time::timeout(CANCEL_WAIT, done.wait_for(|d| *d)).await;
        }
        let record = inner.get(download_id).await?;
        if matches!(
            record.state,
            DownloadState::Queued | DownloadState::Running | DownloadState::AwaitingCommit
        ) {
            inner.remove_files(download_id).await;
            inner
                .set_state(download_id, DownloadState::Cancelled, None)
                .await?;
        }
        Ok(())
    }

    /// Re-runs a `Failed` or `Cancelled` download on the same row. When the verified file is
    /// still in the temp directory (failed commit) it is re-hashed and offered to the adapter
    /// again without downloading. Active downloads are returned unchanged; `Completed` and
    /// `Missing` rows are `InvalidInput` (use `start` to download again).
    ///
    /// A retired provider is never contacted again: only a commit-only retry is allowed, for a
    /// `Failed` row whose verified file is retained and whose provider authorised downloads
    /// when it was active. Anything else is `DownloadNotAuthorized`, with no request made.
    pub async fn retry(&self, download_id: i64) -> CoreResult<DownloadRecord> {
        let inner = &self.inner;
        let record = inner.get(download_id).await?;
        match record.state {
            DownloadState::Queued | DownloadState::Running | DownloadState::AwaitingCommit => {
                Ok(record)
            }
            DownloadState::Failed | DownloadState::Cancelled => {
                inner.ensure_retryable(&record).await?;
                let queued = inner
                    .set_state(download_id, DownloadState::Queued, None)
                    .await?;
                Inner::spawn_task(inner, queued.clone());
                Ok(queued)
            }
            DownloadState::Completed | DownloadState::Missing => Err(CoreError::new(
                ErrorKind::InvalidInput,
                "only failed or cancelled downloads can be retried",
            )),
        }
    }

    pub async fn list(&self) -> CoreResult<Vec<DownloadRecord>> {
        let rows = self.inner.storage.call(|conn| db::list(conn)).await?;
        let mut out = Vec::with_capacity(rows.len());
        for row in rows {
            out.push(self.inner.annotate(row).await);
        }
        Ok(out)
    }

    pub async fn find(&self, key: WallpaperKey) -> CoreResult<Option<DownloadRecord>> {
        let row = self
            .inner
            .storage
            .call(move |conn| db::find_latest_by_key(conn, &key))
            .await?;
        Ok(match row {
            Some(r) => Some(self.inner.annotate(r).await),
            None => None,
        })
    }

    /// Verified files waiting for the platform adapter (e.g. after a restart).
    pub async fn pending_commits(&self) -> CoreResult<Vec<CommitRequest>> {
        let rows = self
            .inner
            .storage
            .call(|conn| db::awaiting_commit(conn))
            .await?;
        let mut out = Vec::with_capacity(rows.len());
        for row in rows {
            if let Some(path) = self.inner.verified_file(row.id).await {
                out.push(commit_request(&row, &path));
            }
        }
        Ok(out)
    }

    /// The adapter published the file. Only valid for `AwaitingCommit` rows.
    pub async fn commit_done(
        &self,
        download_id: i64,
        content_uri: String,
    ) -> CoreResult<DownloadRecord> {
        let inner = &self.inner;
        inner
            .expect_state(download_id, DownloadState::AwaitingCommit)
            .await?;
        let record = inner
            .storage
            .call(move |conn| {
                db::set_completed(conn, download_id, &content_uri, storage::now_ms())?;
                db::get(conn, download_id)?
                    .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
            })
            .await?;
        inner.remove_files(download_id).await;
        inner.emit(changed_event(record.clone()));
        Ok(record)
    }

    /// The adapter could not publish the file. The download becomes `Failed` with `kind`; the
    /// verified temp file is kept so `retry` only re-commits it. Only valid for `AwaitingCommit`.
    pub async fn commit_failed(
        &self,
        download_id: i64,
        kind: ErrorKind,
    ) -> CoreResult<DownloadRecord> {
        let inner = &self.inner;
        inner
            .expect_state(download_id, DownloadState::AwaitingCommit)
            .await?;
        inner
            .set_state(download_id, DownloadState::Failed, Some(kind))
            .await
    }

    pub async fn mark_missing(&self, download_id: i64) -> CoreResult<DownloadRecord> {
        let inner = &self.inner;
        let record = inner
            .storage
            .call(move |conn| {
                db::set_missing(conn, download_id)?;
                db::get(conn, download_id)?
                    .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
            })
            .await?;
        inner.emit(changed_event(record.clone()));
        Ok(record)
    }

    /// Removes the history row only; the published file is untouched. An active transfer is
    /// cancelled first and any temp files are deleted.
    pub async fn remove_record(&self, download_id: i64) -> CoreResult<()> {
        self.cancel(download_id).await?;
        self.inner.remove_files(download_id).await;
        self.inner
            .storage
            .call(move |conn| db::delete(conn, download_id))
            .await
    }
}

impl Inner {
    fn emit(&self, event: DownloadEvent) {
        let sink = self.sink.lock().unwrap_or_else(|p| p.into_inner()).clone();
        match sink {
            Some(sink) => sink(event),
            None => tracing::debug!("download event dropped: no sink"),
        }
    }

    async fn get(&self, id: i64) -> CoreResult<DownloadRecord> {
        self.storage
            .call(move |conn| db::get(conn, id))
            .await?
            .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
    }

    async fn expect_state(&self, id: i64, expected: DownloadState) -> CoreResult<()> {
        let record = self.get(id).await?;
        if record.state == expected {
            Ok(())
        } else {
            Err(CoreError::new(
                ErrorKind::InvalidInput,
                format!("download is {:?}, expected {expected:?}", record.state),
            ))
        }
    }

    /// Persists a state change and emits `Changed`.
    async fn set_state(
        &self,
        id: i64,
        state: DownloadState,
        error: Option<ErrorKind>,
    ) -> CoreResult<DownloadRecord> {
        let record = self
            .storage
            .call(move |conn| {
                db::set_state(conn, id, state, error, storage::now_ms())?;
                db::get(conn, id)?.ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
            })
            .await?;
        let record = self.annotate(record).await;
        self.emit(changed_event(record.clone()));
        Ok(record)
    }

    /// The active provider of `summary`, checked to authorise downloads of its original URL.
    /// A retired provider is `DownloadNotAuthorized` (nothing is fetched from it again); an
    /// id that never existed is `NotFound`.
    fn downloadable_provider(&self, summary: &WallpaperSummary) -> CoreResult<Arc<dyn Provider>> {
        let id = &summary.key.provider_id;
        let provider = self
            .registry
            .get(id)
            .map_err(|e| match retired::retired(id) {
                Some(_) => retired_provider_error(),
                None => e,
            })?;
        ensure_download_authorized(provider.as_ref(), Some(summary))?;
        if !provider.is_image_url(&summary.original_url) {
            return Err(CoreError::new(
                ErrorKind::ContentRestricted,
                "original url is not an image host of the provider",
            ));
        }
        Ok(provider)
    }

    /// Whether a verified file of `provider_id` retained after a failed commit may still be
    /// published: the provider is active and authorises downloads, or it is retired and
    /// authorised them while it was active.
    fn may_commit_retained(&self, provider_id: &str) -> bool {
        match self.registry.get(provider_id) {
            // A retained file was verified after the item itself was authorised.
            Ok(provider) => ensure_download_authorized(provider.as_ref(), None).is_ok(),
            Err(_) => retired::retired(provider_id).is_some_and(|r| r.downloads_were_authorised),
        }
    }

    /// Sets `retryable` from the same rule `retry` enforces (`ensure_retryable`).
    async fn annotate(&self, mut record: DownloadRecord) -> DownloadRecord {
        record.retryable = matches!(
            record.state,
            DownloadState::Failed | DownloadState::Cancelled
        ) && self.ensure_retryable(&record).await.is_ok();
        record
    }

    /// Checks that a `Failed`/`Cancelled` row may run again (see `DownloadManager::retry`).
    async fn ensure_retryable(&self, record: &DownloadRecord) -> CoreResult<()> {
        let provider_id = &record.summary.key.provider_id;
        if retired::retired(provider_id).is_none() {
            return self.downloadable_provider(&record.summary).map(|_| ());
        }
        let commit_only = record.state == DownloadState::Failed
            && record.sha256.is_some()
            && self.may_commit_retained(provider_id)
            && self.verified_file(record.id).await.is_some();
        if commit_only {
            Ok(())
        } else {
            Err(retired_provider_error())
        }
    }

    fn part_path(&self, id: i64) -> PathBuf {
        self.temp_dir.join(format!("{id}.part"))
    }

    /// The verified `<id>.<ext>` file, if present.
    async fn verified_file(&self, id: i64) -> Option<PathBuf> {
        let prefix = format!("{id}.");
        let mut entries = tokio::fs::read_dir(&self.temp_dir).await.ok()?;
        while let Ok(Some(entry)) = entries.next_entry().await {
            let name = entry.file_name();
            let name = name.to_str()?;
            if name.starts_with(&prefix) && !name.ends_with(".part") {
                return Some(entry.path());
            }
        }
        None
    }

    /// Deletes the partial and the verified file of a download (best effort, logged).
    async fn remove_files(&self, id: i64) {
        let _ = tokio::fs::remove_file(self.part_path(id)).await;
        while let Some(path) = self.verified_file(id).await {
            if let Err(e) = tokio::fs::remove_file(&path).await {
                tracing::warn!(download = id, error = ?e.kind(), "could not delete temp file");
                break;
            }
        }
    }

    fn spawn_task(this: &Arc<Self>, record: DownloadRecord) {
        let (done_tx, done_rx) = watch::channel(false);
        let cancel = CancelToken::new();
        this.active
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .insert(
                record.id,
                Arc::new(ActiveDownload {
                    cancel: cancel.clone(),
                    done: done_rx,
                }),
            );
        let guard = ActiveGuard {
            inner: this.clone(),
            id: record.id,
            done: done_tx,
        };
        let inner = this.clone();
        tokio::spawn(async move {
            let _guard = guard;
            inner.run(record, cancel).await;
        });
    }

    /// Runs one download to a terminal state (or `AwaitingCommit`), recording the outcome.
    async fn run(&self, record: DownloadRecord, cancel: CancelToken) {
        let id = record.id;
        let outcome = self.execute(&record, &cancel).await;
        let _ = tokio::fs::remove_file(self.part_path(id)).await;
        let result = match outcome {
            Ok(()) => return,
            Err(e) if e.is_cancelled() => {
                self.remove_files(id).await;
                self.set_state(id, DownloadState::Cancelled, None).await
            }
            Err(e) => {
                tracing::warn!(download = id, kind = ?e.kind, detail = %e.detail, "download failed");
                self.set_state(id, DownloadState::Failed, Some(e.kind))
                    .await
            }
        };
        if let Err(e) = result {
            tracing::error!(download = id, kind = ?e.kind, "could not record download outcome");
        }
    }

    async fn execute(&self, record: &DownloadRecord, cancel: &CancelToken) -> CoreResult<()> {
        let id = record.id;
        let permit = tokio::select! {
            biased;
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            p = self.permits.clone().acquire_owned() => {
                p.map_err(|_| CoreError::unexpected("download permits closed"))?
            }
        };
        self.set_state(id, DownloadState::Running, None).await?;

        let (verified, reused) = match self.reuse_verified(record).await {
            Some(v) => (v, true),
            None => (self.transfer(record, cancel).await?, false),
        };
        drop(permit);
        if cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }

        let updated = if reused {
            self.set_state_quiet(id, DownloadState::AwaitingCommit)
                .await?
        } else {
            let (sha, md5) = (verified.sha256.clone(), verified.md5.clone());
            let (bytes, mime) = (verified.bytes, verified.mime);
            self.storage
                .call(move |conn| {
                    db::set_verified(conn, id, &sha, &md5, bytes, mime, storage::now_ms())?;
                    db::get(conn, id)?
                        .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
                })
                .await?
        };
        self.emit(changed_event(updated.clone()));
        let mut request = commit_request(&updated, &verified.path);
        request.display_name = with_extension(&request.display_name, verified.ext);
        request.mime = verified.mime.to_string();
        self.emit(ready_event(request));
        Ok(())
    }

    async fn set_state_quiet(&self, id: i64, state: DownloadState) -> CoreResult<DownloadRecord> {
        self.storage
            .call(move |conn| {
                db::set_state(conn, id, state, None, storage::now_ms())?;
                db::get(conn, id)?.ok_or_else(|| CoreError::new(ErrorKind::NotFound, "download"))
            })
            .await
    }

    /// A verified file left by a failed commit is reused when its hash still matches.
    async fn reuse_verified(&self, record: &DownloadRecord) -> Option<Verified> {
        let expected = record.sha256.clone()?;
        let path = self.verified_file(record.id).await?;
        let hashed = hash_file(path.clone()).await.ok();
        match hashed {
            Some((sha256, md5, bytes, head)) if sha256 == expected => {
                let (mime, ext) = sniff_image(&head)?;
                Some(Verified {
                    path,
                    mime,
                    ext,
                    sha256,
                    md5,
                    bytes,
                })
            }
            _ => {
                tracing::warn!(download = record.id, "retained file failed re-verification");
                let _ = tokio::fs::remove_file(&path).await;
                None
            }
        }
    }

    /// Streams the original into `<id>.part`, validates it and renames it to `<id>.<ext>`.
    async fn transfer(
        &self,
        record: &DownloadRecord,
        cancel: &CancelToken,
    ) -> CoreResult<Verified> {
        let id = record.id;
        let summary = &record.summary;
        let provider = self.downloadable_provider(summary)?;
        // Per-item providers resolve the original through their API (never the preview).
        let source = tokio::select! {
            biased;
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            s = provider.download_source(summary, cancel) => s?,
        };
        if !provider.is_image_url(&source.url) {
            return Err(CoreError::new(
                ErrorKind::ContentRestricted,
                "download source is not an image host of the provider",
            ));
        }
        let url = &source.url;

        // No headers beyond the client defaults: credentials never go to image hosts.
        let mut response = tokio::select! {
            biased;
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            r = self.http.inner().get(url).send() => r.map_err(map_reqwest_error)?,
        };
        if !provider.is_image_url(response.url().as_str()) {
            return Err(CoreError::new(
                ErrorKind::ContentRestricted,
                format!(
                    "redirected away from image hosts: {}",
                    redact_url(response.url().as_str())
                ),
            ));
        }
        let status = response.status();
        if !status.is_success() {
            return Err(status_error(status, retry_after_ms(response.headers())));
        }
        let content_type = response
            .headers()
            .get(reqwest::header::CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .map(|v| {
                v.split(';')
                    .next()
                    .unwrap_or("")
                    .trim()
                    .to_ascii_lowercase()
            })
            .unwrap_or_default();
        if !content_type.starts_with("image/") {
            return Err(CoreError::new(
                ErrorKind::IntegrityFailure,
                "response is not an image content type",
            ));
        }
        let content_length = response.content_length();
        if let (Some(declared), Some(length)) = (source.file_size, content_length)
            && declared != length
        {
            return Err(CoreError::new(
                ErrorKind::IntegrityFailure,
                "content length differs from the declared file size",
            ));
        }
        let total = content_length.or(source.file_size);

        tokio::fs::create_dir_all(&self.temp_dir).await?;
        let part = self.part_path(id);
        let mut file = tokio::fs::File::create(&part).await?;
        let mut hasher = Sha256::new();
        let mut md5 = Md5::new();
        let mut head: Vec<u8> = Vec::with_capacity(16);
        let mut sniffed: Option<(&'static str, &'static str)> = None;
        let mut done: u64 = 0;
        let mut last_report_bytes = 0u64;
        let mut last_report_at = Instant::now();

        loop {
            let chunk = tokio::select! {
                biased;
                _ = cancel.cancelled() => return Err(CoreError::cancelled()),
                c = response.chunk() => c.map_err(map_stream_error)?,
            };
            let Some(chunk) = chunk else { break };
            if head.len() < 16 {
                let take = (16 - head.len()).min(chunk.len());
                head.extend_from_slice(&chunk[..take]);
            }
            if sniffed.is_none() && head.len() >= 12 {
                sniffed = Some(sniff_image(&head).ok_or_else(not_an_image)?);
            }
            hasher.update(&chunk);
            md5.update(&chunk);
            file.write_all(&chunk).await?;
            done += chunk.len() as u64;
            if done > MAX_ORIGINAL_BYTES || total.is_some_and(|t| done > t) {
                return Err(CoreError::new(
                    ErrorKind::IntegrityFailure,
                    "received more bytes than declared",
                ));
            }
            if done - last_report_bytes >= PROGRESS_BYTES
                || last_report_at.elapsed() >= PROGRESS_INTERVAL
            {
                self.report_progress(id, done, total).await;
                last_report_bytes = done;
                last_report_at = Instant::now();
            }
        }
        file.flush().await?;
        file.sync_all().await?;
        drop(file);

        let (mime, ext) = match sniffed {
            Some(s) => s,
            None => sniff_image(&head).ok_or_else(not_an_image)?,
        };
        if done == 0 || total.is_some_and(|t| done != t) {
            return Err(CoreError::new(
                ErrorKind::IntegrityFailure,
                "received size differs from the expected size",
            ));
        }
        if cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }
        self.report_progress(id, done, Some(done)).await;

        let path = self.temp_dir.join(format!("{id}.{ext}"));
        tokio::fs::rename(&part, &path).await?;
        Ok(Verified {
            path,
            mime,
            ext,
            sha256: hex(&hasher.finalize()),
            md5: hex(&md5.finalize()),
            bytes: done,
        })
    }

    async fn report_progress(&self, id: i64, done: u64, total: Option<u64>) {
        let stored = self
            .storage
            .call(move |conn| db::set_progress(conn, id, done, total))
            .await;
        if let Err(e) = stored {
            tracing::warn!(download = id, kind = ?e.kind, "could not persist progress");
        }
        self.emit(DownloadEvent {
            kind: DownloadEventKind::Progress,
            download_id: id,
            bytes_done: done,
            bytes_total: total,
            record: None,
            commit: None,
        });
    }
}

fn changed_event(record: DownloadRecord) -> DownloadEvent {
    DownloadEvent {
        kind: DownloadEventKind::Changed,
        download_id: record.id,
        bytes_done: record.bytes_done,
        bytes_total: record.bytes_total,
        record: Some(record),
        commit: None,
    }
}

fn ready_event(request: CommitRequest) -> DownloadEvent {
    DownloadEvent {
        kind: DownloadEventKind::ReadyToCommit,
        download_id: request.download_id,
        bytes_done: 0,
        bytes_total: None,
        record: None,
        commit: Some(request),
    }
}

/// A failure while the body streams in is an interrupted transfer (reset, truncation, bad
/// framing), not a malformed provider answer; the record offers a plain retry.
fn map_stream_error(e: reqwest::Error) -> CoreError {
    let mapped = map_reqwest_error(e);
    if matches!(
        mapped.kind,
        ErrorKind::InvalidResponse | ErrorKind::ConnectionFailure
    ) {
        tracing::warn!(detail = %mapped.detail, "download body stream interrupted");
        return CoreError::new(
            ErrorKind::DownloadInterrupted,
            "download stream interrupted",
        );
    }
    mapped
}

fn not_an_image() -> CoreError {
    CoreError::new(
        ErrorKind::IntegrityFailure,
        "file content is not a supported image",
    )
}

fn commit_request(record: &DownloadRecord, path: &Path) -> CommitRequest {
    let ext = path.extension().and_then(|e| e.to_str()).unwrap_or("");
    let mime = record
        .mime
        .clone()
        .or_else(|| ext_mime(ext).map(str::to_string))
        .unwrap_or_else(|| "application/octet-stream".to_string());
    CommitRequest {
        download_id: record.id,
        temp_path: path.to_string_lossy().into_owned(),
        display_name: with_extension(&record.display_name, ext),
        mime: ext_mime(ext).map(str::to_string).unwrap_or(mime),
    }
}

fn ext_mime(ext: &str) -> Option<&'static str> {
    match ext {
        "jpg" => Some("image/jpeg"),
        "png" => Some("image/png"),
        "webp" => Some("image/webp"),
        "gif" => Some("image/gif"),
        _ => None,
    }
}

/// Detects a supported raster format from the first bytes: `(mime, extension)`.
pub(crate) fn sniff_image(head: &[u8]) -> Option<(&'static str, &'static str)> {
    if head.starts_with(&[0xFF, 0xD8, 0xFF]) {
        Some(("image/jpeg", "jpg"))
    } else if head.starts_with(&[0x89, 0x50, 0x4E, 0x47]) {
        Some(("image/png", "png"))
    } else if head.len() >= 12 && &head[0..4] == b"RIFF" && &head[8..12] == b"WEBP" {
        Some(("image/webp", "webp"))
    } else if head.starts_with(b"GIF87a") || head.starts_with(b"GIF89a") {
        Some(("image/gif", "gif"))
    } else {
        None
    }
}

pub(crate) fn hex(bytes: &[u8]) -> String {
    use std::fmt::Write;
    let mut s = String::with_capacity(bytes.len() * 2);
    for b in bytes {
        let _ = write!(s, "{b:02x}");
    }
    s
}

/// SHA-256, MD5, length and first bytes of a file, computed off the async threads.
async fn hash_file(path: PathBuf) -> CoreResult<(String, String, u64, Vec<u8>)> {
    tokio::task::spawn_blocking(move || {
        use std::io::Read;
        let mut file = std::fs::File::open(&path)?;
        let mut hasher = Sha256::new();
        let mut md5 = Md5::new();
        let mut buf = vec![0u8; 64 * 1024];
        let mut total = 0u64;
        let mut head = Vec::with_capacity(16);
        loop {
            let n = file.read(&mut buf)?;
            if n == 0 {
                break;
            }
            if head.len() < 16 {
                let take = (16 - head.len()).min(n);
                head.extend_from_slice(&buf[..take]);
            }
            hasher.update(&buf[..n]);
            md5.update(&buf[..n]);
            total += n as u64;
        }
        Ok((hex(&hasher.finalize()), hex(&md5.finalize()), total, head))
    })
    .await
    .map_err(|e| CoreError::unexpected(format!("hash task: {e}")))?
}

fn to_base36(mut n: u64) -> String {
    const DIGITS: &[u8; 36] = b"0123456789abcdefghijklmnopqrstuvwxyz";
    if n == 0 {
        return "0".into();
    }
    let mut out = Vec::new();
    while n > 0 {
        out.push(DIGITS[(n % 36) as usize]);
        n /= 36;
    }
    out.reverse();
    String::from_utf8(out).unwrap_or_default()
}

/// Keeps only `[A-Za-z0-9._-]`, neutralises `..` and leading dots, bounds the length.
fn sanitize_component(raw: &str) -> String {
    let mut s: String = raw
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || c == '.' || c == '_' || c == '-' {
                c
            } else {
                '_'
            }
        })
        .collect();
    while s.contains("..") {
        s = s.replace("..", "_");
    }
    let s = s.trim_start_matches('.');
    s.chars().take(80).collect()
}

fn with_extension(name: &str, ext: &str) -> String {
    let stem = match name.rsplit_once('.') {
        Some((stem, e)) if e.len() <= 5 && e.chars().all(|c| c.is_ascii_alphanumeric()) => stem,
        _ => name,
    };
    if ext.is_empty() {
        stem.to_string()
    } else {
        format!("{stem}.{ext}")
    }
}

/// `<provider>-<external id>[-<copy suffix>].<ext>`, restricted to `[A-Za-z0-9._-]`.
fn display_name(summary: &WallpaperSummary, copy_suffix: Option<&str>) -> String {
    let provider = sanitize_component(&summary.key.provider_id);
    let id = sanitize_component(&summary.key.external_id);
    let id = if id.is_empty() {
        "wallpaper".to_string()
    } else {
        id
    };
    let ext = summary
        .mime
        .as_deref()
        .and_then(|m| match m.to_ascii_lowercase().as_str() {
            "image/jpeg" | "image/jpg" => Some("jpg".to_string()),
            "image/png" => Some("png".to_string()),
            "image/webp" => Some("webp".to_string()),
            "image/gif" => Some("gif".to_string()),
            _ => None,
        })
        .or_else(|| {
            url::Url::parse(&summary.original_url).ok().and_then(|u| {
                let last = u.path_segments()?.next_back()?.to_string();
                let (_, e) = last.rsplit_once('.')?;
                let e = e.to_ascii_lowercase();
                (matches!(e.as_str(), "jpg" | "jpeg" | "png" | "webp" | "gif"))
                    .then(|| if e == "jpeg" { "jpg".to_string() } else { e })
            })
        })
        .unwrap_or_else(|| "jpg".to_string());
    let base = if provider.is_empty() {
        id
    } else {
        format!("{provider}-{id}")
    };
    match copy_suffix {
        Some(s) => format!("{base}-{s}.{ext}"),
        None => format!("{base}.{ext}"),
    }
}

/// Refuses a download the provider's terms do not authorise (`Capabilities::download`). Checked
/// at start, retry and transfer, so neither the UI nor a stale queue can bypass it.
/// A retired provider is never asked for a file again.
fn retired_provider_error() -> CoreError {
    CoreError::new(
        ErrorKind::DownloadNotAuthorized,
        "provider is retired: nothing is downloaded from it again",
    )
}

///
/// `PerItem` providers authorise each item: a known availability other than `Available` is
/// refused here, before any request. An unknown one (a snapshot read back from storage, which
/// does not keep it) defers to the provider, whose `download_source` asks its API and fails with
/// `DownloadNotAuthorized` when the item may not be saved. With `summary` `None` (a file already
/// verified after authorisation) the provider-level answer counts.
fn ensure_download_authorized(
    provider: &dyn Provider,
    summary: Option<&WallpaperSummary>,
) -> CoreResult<()> {
    use crate::domain::model::{DownloadAuthorization, DownloadAvailability};
    match provider.descriptor().capabilities.download {
        DownloadAuthorization::Authorized => Ok(()),
        DownloadAuthorization::PerItem
            if summary.is_none_or(|s| {
                s.download_availability
                    .is_none_or(|a| a == DownloadAvailability::Available)
            }) =>
        {
            Ok(())
        }
        _ => Err(CoreError::new(
            ErrorKind::DownloadNotAuthorized,
            "provider terms do not authorise downloads",
        )),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sniffs_supported_formats() {
        assert_eq!(
            sniff_image(&[0xFF, 0xD8, 0xFF, 0xE0]).map(|s| s.1),
            Some("jpg")
        );
        assert_eq!(
            sniff_image(&[0x89, 0x50, 0x4E, 0x47, 0x0D]).map(|s| s.1),
            Some("png")
        );
        assert_eq!(
            sniff_image(b"RIFF\x00\x00\x00\x00WEBPVP8 ").map(|s| s.1),
            Some("webp")
        );
        assert_eq!(sniff_image(b"GIF89a....").map(|s| s.1), Some("gif"));
        assert_eq!(sniff_image(b"<html><body>"), None);
        assert_eq!(sniff_image(b"RIFF\x00\x00\x00\x00WAVEfmt "), None);
    }

    #[test]
    fn sanitizes_names() {
        assert_eq!(sanitize_component("../../etc/passwd"), "____etc_passwd");
        assert_eq!(sanitize_component("a b/c\\d:e"), "a_b_c_d_e");
        assert_eq!(sanitize_component(".hidden"), "hidden");
        assert_eq!(with_extension("wallhaven-x.png", "jpg"), "wallhaven-x.jpg");
        assert_eq!(with_extension("noext", "jpg"), "noext.jpg");
    }

    #[test]
    fn base36_roundtrip_shape() {
        assert_eq!(to_base36(0), "0");
        assert_eq!(to_base36(35), "z");
        assert_eq!(to_base36(36), "10");
    }
}
