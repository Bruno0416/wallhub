//! Thumbnail/preview disk cache (LRU, bounded, single-flight). Owner: downloads team (B3).
//!
//! Layout: `<dir>/thumbs/<sha256(url)>`, `<dir>/previews/<sha256(url)>` and
//! `<dir>/originals/<sha256(url)>`. The UI renders the returned absolute path directly. Thumbnails
//! and previews share one size budget; originals (full-resolution viewer cache) have their own
//! budget, semaphore and LRU, so neither side ever evicts the other. This cache is temporary and
//! unrelated to user downloads. Rules:
//!
//! - The URL must be an image URL of the named provider (`Provider::is_image_url`), also after
//!   redirects; otherwise `ContentRestricted`. No credentials are sent.
//! - Concurrent requests for the same URL share one network fetch (single-flight).
//! - Caps: 6 simultaneous thumbnail fetches, 2 previews, 2 originals. Max size 5 / 40 / 160 MiB.
//! - Dropping the `fetch` future (cancellation) removes the partial `.part` file.
//! - A 404 is remembered in memory for a few minutes (`NotFound` without a request).
//! - Disk usage is bounded (default 512 MiB for thumbnails+previews, 512 MiB for originals). Least recently used files are evicted first;
//!   recency is tracked in memory and persisted through the file modification time on every hit.
//!   The directory is scanned lazily, once, on the first use.
//! - Earlier versions stamped the copies of short-lived images (retired NexWall, whose licence
//!   requires withdrawn content to go within 7 days) with a period (`r<period>-<sha>`). No
//!   provider caches that way any more: such leftovers are deleted by the first scan.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use futures_util::FutureExt;
use futures_util::future::{BoxFuture, Shared};
use sha2::{Digest, Sha256};
use tokio::io::AsyncWriteExt;
use tokio::sync::{OnceCell, Semaphore};

use crate::application::downloads::{hex, sniff_image};
use crate::data::providers::ProviderRegistry;
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{CacheStats, ErrorKind, ImageKind};
use crate::infrastructure::net::{HttpClient, map_reqwest_error, retry_after_ms, status_error};

pub const DEFAULT_LIMIT_BYTES: u64 = 512 * 1024 * 1024;
/// 8 MiB: saved items of the retired NASA SVS catalogue have no smaller rendition than the
/// original, which can exceed 5 MiB.
pub const MAX_THUMB_BYTES: u64 = 8 * 1024 * 1024;
const MAX_PREVIEW_BYTES: u64 = 40 * 1024 * 1024;
/// Largest original accepted by the viewer cache (8K PNGs reach ~100 MB).
const MAX_ORIGINAL_BYTES: u64 = 160 * 1024 * 1024;
/// Default budget of the originals bucket.
pub const DEFAULT_ORIGINAL_LIMIT_BYTES: u64 = 512 * 1024 * 1024;
const ORIGINAL_CONCURRENCY: usize = 2;
const THUMB_CONCURRENCY: usize = 6;
const PREVIEW_CONCURRENCY: usize = 2;
const NEGATIVE_TTL: Duration = Duration::from_secs(5 * 60);
/// Subdirectory and budget bucket (0 = thumbnails+previews, 1 = originals).
const SUBDIRS: [(&str, usize); 3] = [("thumbs", 0), ("previews", 0), ("originals", 1)];
const BUCKETS: usize = 2;

type Flight = Shared<BoxFuture<'static, CoreResult<String>>>;

/// A registered transfer: its shared future, a unique id and how many callers wait for it.
struct FlightEntry {
    flight: Flight,
    id: u64,
    waiters: usize,
}

pub struct ImageCache {
    inner: Arc<Inner>,
}

struct Inner {
    dir: PathBuf,
    http: HttpClient,
    registry: Arc<ProviderRegistry>,
    limits: [AtomicU64; BUCKETS],
    max_original: AtomicU64,
    scanned: OnceCell<()>,
    indexes: [Mutex<Index>; BUCKETS],
    flights: Mutex<HashMap<String, FlightEntry>>,
    next_flight: AtomicU64,
    negative: Mutex<HashMap<String, Instant>>,
    thumbs: Semaphore,
    previews: Semaphore,
    originals: Semaphore,
}

#[derive(Default)]
struct Index {
    entries: HashMap<PathBuf, Entry>,
    total: u64,
    tick: u64,
}

struct Entry {
    size: u64,
    used: u64,
}

impl Index {
    fn touch(&mut self, path: &Path) {
        self.tick += 1;
        if let Some(e) = self.entries.get_mut(path) {
            e.used = self.tick;
        }
    }

    fn insert(&mut self, path: PathBuf, size: u64) {
        self.tick += 1;
        if let Some(old) = self.entries.insert(
            path,
            Entry {
                size,
                used: self.tick,
            },
        ) {
            self.total -= old.size;
        }
        self.total += size;
    }

    /// Removes least recently used entries (never `keep`) until the total fits `limit`.
    fn evict(&mut self, limit: u64, keep: &Path) -> Vec<PathBuf> {
        let mut victims = Vec::new();
        if self.total <= limit {
            return victims;
        }
        let mut order: Vec<(u64, PathBuf)> = self
            .entries
            .iter()
            .filter(|(p, _)| p.as_path() != keep)
            .map(|(p, e)| (e.used, p.clone()))
            .collect();
        order.sort();
        for (_, path) in order {
            if self.total <= limit {
                break;
            }
            if let Some(e) = self.entries.remove(&path) {
                self.total -= e.size;
                victims.push(path);
            }
        }
        victims
    }
}

/// True for a copy stamped by the former short-lived caching (`r<period>-<sha>`, see the module
/// documentation). Current names are bare SHA-256 hex digests and never start with `r`.
fn is_legacy_short_lived(name: &str) -> bool {
    name.strip_prefix('r')
        .and_then(|rest| rest.split_once('-'))
        .is_some_and(|(period, digest)| {
            !period.is_empty() && period.bytes().all(|b| b.is_ascii_digit()) && !digest.is_empty()
        })
}

impl ImageCache {
    pub fn new(
        dir: PathBuf,
        http: HttpClient,
        registry: Arc<ProviderRegistry>,
    ) -> CoreResult<Self> {
        for (sub, _) in SUBDIRS {
            std::fs::create_dir_all(dir.join(sub))?;
        }
        Ok(Self {
            inner: Arc::new(Inner {
                dir,
                http,
                registry,
                limits: [
                    AtomicU64::new(DEFAULT_LIMIT_BYTES),
                    AtomicU64::new(DEFAULT_ORIGINAL_LIMIT_BYTES),
                ],
                max_original: AtomicU64::new(MAX_ORIGINAL_BYTES),
                scanned: OnceCell::new(),
                indexes: [Mutex::default(), Mutex::default()],
                flights: Mutex::new(HashMap::new()),
                next_flight: AtomicU64::new(0),
                negative: Mutex::new(HashMap::new()),
                thumbs: Semaphore::new(THUMB_CONCURRENCY),
                previews: Semaphore::new(PREVIEW_CONCURRENCY),
                originals: Semaphore::new(ORIGINAL_CONCURRENCY),
            }),
        })
    }

    /// Overrides the thumbnail+preview disk limit (default 512 MiB).
    pub fn with_limit_bytes(self, limit: u64) -> Self {
        self.inner.limits[0].store(limit, Ordering::Relaxed);
        self
    }

    /// Overrides the originals disk limit (default 512 MiB).
    pub fn with_original_limit_bytes(self, limit: u64) -> Self {
        self.inner.limits[1].store(limit, Ordering::Relaxed);
        self
    }

    /// Overrides the largest original accepted (default 160 MiB).
    pub fn with_max_original_bytes(self, max: u64) -> Self {
        self.inner.max_original.store(max, Ordering::Relaxed);
        self
    }

    /// Returns the absolute path of the cached file, fetching it when missing.
    ///
    /// Errors: `ContentRestricted` (URL is not an image URL of `provider_id`), `NotFound`
    /// (provider unknown or 404), `IntegrityFailure` (not an image or too large), plus network
    /// kinds from the transport.
    pub async fn fetch(&self, provider_id: &str, url: &str, kind: ImageKind) -> CoreResult<String> {
        let inner = &self.inner;
        if !inner.registry.is_image_url(provider_id, url)? {
            return Err(CoreError::new(
                ErrorKind::ContentRestricted,
                "url is not an image host of the provider",
            ));
        }
        inner.ensure_scanned().await?;

        let sub = subdir(kind);
        let key = hex(&Sha256::digest(url.as_bytes()));
        let path = inner.dir.join(sub).join(&key);

        if inner.hit(&path, bucket(kind)).await {
            return Ok(path.to_string_lossy().into_owned());
        }
        let flight_key = format!("{sub}/{key}");
        if inner.is_negative(&flight_key) {
            return Err(CoreError::new(
                ErrorKind::NotFound,
                "image not found (cached)",
            ));
        }

        let (flight, id) = {
            let mut flights = inner.flights.lock().unwrap_or_else(|p| p.into_inner());
            match flights.get_mut(&flight_key) {
                Some(entry) => {
                    entry.waiters += 1;
                    (entry.flight.clone(), entry.id)
                }
                None => {
                    let this = inner.clone();
                    let (url, provider_id) = (url.to_string(), provider_id.to_string());
                    let (fk, p) = (flight_key.clone(), path.clone());
                    let id = inner.next_flight.fetch_add(1, Ordering::Relaxed);
                    let fut: BoxFuture<'static, CoreResult<String>> = Box::pin(async move {
                        // Dropped on completion and on cancellation alike.
                        let _guard = FlightGuard {
                            inner: this.clone(),
                            key: fk.clone(),
                            id,
                            part: p.with_extension("part"),
                        };
                        this.download(&provider_id, &url, kind, &fk, &p).await
                    });
                    let shared = fut.shared();
                    flights.insert(
                        flight_key.clone(),
                        FlightEntry {
                            flight: shared.clone(),
                            id,
                            waiters: 1,
                        },
                    );
                    (shared, id)
                }
            }
        };
        // When the last waiter gives up (future dropped), the transfer is dropped with it.
        let _waiter = Waiter {
            inner: inner.clone(),
            key: flight_key,
            id,
        };
        flight.await
    }

    pub async fn stats(&self) -> CoreResult<CacheStats> {
        let inner = &self.inner;
        inner.ensure_scanned().await?;
        let (mut bytes, mut files, mut limit) = (0u64, 0u64, 0u64);
        for b in 0..BUCKETS {
            let index = inner.indexes[b].lock().unwrap_or_else(|p| p.into_inner());
            bytes += index.total;
            files += index.entries.len() as u64;
            limit += inner.limits[b].load(Ordering::Relaxed);
        }
        Ok(CacheStats {
            image_bytes: bytes,
            image_files: files,
            limit_bytes: limit,
        })
    }

    /// Deletes cached images only (never library data, downloads, credentials or preferences).
    pub async fn clear(&self) -> CoreResult<()> {
        let inner = &self.inner;
        inner.ensure_scanned().await?;
        let dir = inner.dir.clone();
        tokio::task::spawn_blocking(move || -> CoreResult<()> {
            for (sub, _) in SUBDIRS {
                let Ok(entries) = std::fs::read_dir(dir.join(sub)) else {
                    continue;
                };
                for entry in entries.flatten() {
                    let path = entry.path();
                    if path.is_file() {
                        match std::fs::remove_file(&path) {
                            Ok(()) => {}
                            Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
                            Err(e) => return Err(e.into()),
                        }
                    }
                }
            }
            Ok(())
        })
        .await
        .map_err(|e| CoreError::unexpected(format!("clear task: {e}")))??;
        for index in &inner.indexes {
            *index.lock().unwrap_or_else(|p| p.into_inner()) = Index::default();
        }
        inner
            .negative
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .clear();
        Ok(())
    }
}

/// Removes the partial file and the in-flight entry when the transfer ends or is cancelled.
struct FlightGuard {
    inner: Arc<Inner>,
    key: String,
    id: u64,
    part: PathBuf,
}

impl Drop for FlightGuard {
    fn drop(&mut self) {
        let _ = std::fs::remove_file(&self.part);
        self.inner.unregister(&self.key, self.id);
    }
}

/// One caller waiting for a transfer. The last one to leave unregisters it, which drops the
/// shared future (and so its `FlightGuard`) when the caller's own clone goes away.
struct Waiter {
    inner: Arc<Inner>,
    key: String,
    id: u64,
}

impl Drop for Waiter {
    fn drop(&mut self) {
        // The entry is dropped after unlocking: dropping the shared future runs `FlightGuard`,
        // which locks the map again.
        let abandoned = {
            let mut flights = self.inner.flights.lock().unwrap_or_else(|p| p.into_inner());
            match flights.get_mut(&self.key) {
                Some(entry) if entry.id == self.id => {
                    entry.waiters -= 1;
                    if entry.waiters == 0 {
                        flights.remove(&self.key)
                    } else {
                        None
                    }
                }
                _ => None,
            }
        };
        drop(abandoned);
    }
}

fn bucket(kind: ImageKind) -> usize {
    match kind {
        ImageKind::Thumbnail | ImageKind::Preview => 0,
        ImageKind::Original => 1,
    }
}

fn subdir(kind: ImageKind) -> &'static str {
    match kind {
        ImageKind::Thumbnail => "thumbs",
        ImageKind::Preview => "previews",
        ImageKind::Original => "originals",
    }
}

impl Inner {
    fn unregister(&self, key: &str, id: u64) {
        let removed = {
            let mut flights = self.flights.lock().unwrap_or_else(|p| p.into_inner());
            if flights.get(key).is_some_and(|e| e.id == id) {
                flights.remove(key)
            } else {
                None
            }
        };
        drop(removed);
    }

    /// Scans the cache directories once; removes leftovers of interrupted writes and the copies
    /// of the former short-lived caching.
    async fn ensure_scanned(&self) -> CoreResult<()> {
        self.scanned
            .get_or_try_init(|| async {
                let dir = self.dir.clone();
                let found = tokio::task::spawn_blocking(move || {
                    let mut files: Vec<(std::time::SystemTime, PathBuf, u64, usize)> = Vec::new();
                    for (sub, bucket) in SUBDIRS {
                        let sub_dir = dir.join(sub);
                        std::fs::create_dir_all(&sub_dir)?;
                        for entry in std::fs::read_dir(&sub_dir)?.flatten() {
                            let path = entry.path();
                            let Ok(meta) = entry.metadata() else { continue };
                            if !meta.is_file() {
                                continue;
                            }
                            let legacy = path
                                .file_name()
                                .and_then(|n| n.to_str())
                                .is_some_and(is_legacy_short_lived);
                            if legacy || path.extension().is_some_and(|e| e == "part") {
                                // Not indexed either way; a failed removal is retried next start.
                                let _ = std::fs::remove_file(&path);
                                continue;
                            }
                            let modified = meta.modified().unwrap_or(std::time::UNIX_EPOCH);
                            files.push((modified, path, meta.len(), bucket));
                        }
                    }
                    Ok::<_, CoreError>(files)
                })
                .await
                .map_err(|e| CoreError::unexpected(format!("scan task: {e}")))??;
                let mut found = found;
                found.sort();
                for (_, path, size, bucket) in found {
                    self.indexes[bucket]
                        .lock()
                        .unwrap_or_else(|p| p.into_inner())
                        .insert(path, size);
                }
                Ok::<(), CoreError>(())
            })
            .await?;
        Ok(())
    }

    /// True when the file is cached; refreshes its recency (memory and mtime).
    async fn hit(&self, path: &Path, bucket: usize) -> bool {
        let known = {
            let mut index = self.indexes[bucket]
                .lock()
                .unwrap_or_else(|p| p.into_inner());
            if index.entries.contains_key(path) {
                index.touch(path);
                true
            } else {
                false
            }
        };
        if !known {
            return false;
        }
        let p = path.to_path_buf();
        let alive = tokio::task::spawn_blocking(move || {
            match std::fs::OpenOptions::new().write(true).open(&p) {
                Ok(f) => {
                    let _ = f.set_modified(std::time::SystemTime::now());
                    true
                }
                Err(_) => p.exists(),
            }
        })
        .await
        .unwrap_or(false);
        if !alive {
            // File vanished behind our back: forget it and fetch again.
            let mut index = self.indexes[bucket]
                .lock()
                .unwrap_or_else(|p| p.into_inner());
            if let Some(e) = index.entries.remove(path) {
                index.total -= e.size;
            }
        }
        alive
    }

    fn is_negative(&self, key: &str) -> bool {
        let mut negative = self.negative.lock().unwrap_or_else(|p| p.into_inner());
        match negative.get(key) {
            Some(at) if at.elapsed() < NEGATIVE_TTL => true,
            Some(_) => {
                negative.remove(key);
                false
            }
            None => false,
        }
    }

    async fn download(
        &self,
        provider_id: &str,
        url: &str,
        kind: ImageKind,
        flight_key: &str,
        path: &Path,
    ) -> CoreResult<String> {
        let (semaphore, max) = match kind {
            ImageKind::Thumbnail => (&self.thumbs, MAX_THUMB_BYTES),
            ImageKind::Preview => (&self.previews, MAX_PREVIEW_BYTES),
            ImageKind::Original => (&self.originals, self.max_original.load(Ordering::Relaxed)),
        };
        let _permit = semaphore
            .acquire()
            .await
            .map_err(|_| CoreError::unexpected("cache permits closed"))?;
        let part = path.with_extension("part");
        let result = self.transfer(provider_id, url, max, &part, path).await;
        if let Err(e) = &result {
            let _ = tokio::fs::remove_file(&part).await;
            if e.kind == ErrorKind::NotFound {
                self.negative
                    .lock()
                    .unwrap_or_else(|p| p.into_inner())
                    .insert(flight_key.to_string(), Instant::now());
            }
        }
        let size = result?;

        let victims = {
            let b = bucket(kind);
            let mut index = self.indexes[b].lock().unwrap_or_else(|p| p.into_inner());
            index.insert(path.to_path_buf(), size);
            index.evict(self.limits[b].load(Ordering::Relaxed), path)
        };
        for victim in victims {
            if let Err(e) = tokio::fs::remove_file(&victim).await
                && e.kind() != std::io::ErrorKind::NotFound
            {
                tracing::warn!(error = ?e.kind(), "cache eviction failed");
            }
        }
        Ok(path.to_string_lossy().into_owned())
    }

    /// Streams the image into `part`, validates it and renames it to `path`. Returns its size.
    async fn transfer(
        &self,
        provider_id: &str,
        url: &str,
        max: u64,
        part: &Path,
        path: &Path,
    ) -> CoreResult<u64> {
        // Validate the provider (active or retired) before any request.
        self.registry.is_image_url(provider_id, url)?;
        let mut response = self
            .http
            .inner()
            .get(url)
            .send()
            .await
            .map_err(map_reqwest_error)?;
        if !self
            .registry
            .is_image_url(provider_id, response.url().as_str())?
        {
            return Err(CoreError::new(
                ErrorKind::ContentRestricted,
                "redirected away from image hosts",
            ));
        }
        let status = response.status();
        if !status.is_success() {
            return Err(status_error(status, retry_after_ms(response.headers())));
        }
        if response.content_length().is_some_and(|l| l > max) {
            return Err(CoreError::new(
                ErrorKind::IntegrityFailure,
                "image too large",
            ));
        }
        let mut file = tokio::fs::File::create(part).await?;
        let mut head: Vec<u8> = Vec::with_capacity(16);
        let mut size = 0u64;
        while let Some(chunk) = response.chunk().await.map_err(map_reqwest_error)? {
            if head.len() < 12 {
                let take = (12 - head.len()).min(chunk.len());
                head.extend_from_slice(&chunk[..take]);
                if head.len() >= 12 && sniff_image(&head).is_none() {
                    return Err(CoreError::new(ErrorKind::IntegrityFailure, "not an image"));
                }
            }
            size += chunk.len() as u64;
            if size > max {
                return Err(CoreError::new(
                    ErrorKind::IntegrityFailure,
                    "image too large",
                ));
            }
            file.write_all(&chunk).await?;
        }
        file.flush().await?;
        drop(file);
        if size == 0 || sniff_image(&head).is_none() {
            return Err(CoreError::new(ErrorKind::IntegrityFailure, "not an image"));
        }
        tokio::fs::rename(part, path).await?;
        Ok(size)
    }
}

#[cfg(test)]
mod legacy_tests {
    use super::*;

    #[test]
    fn only_stamped_short_lived_names_are_legacy() {
        assert!(is_legacy_short_lived("r7-abc"));
        assert!(is_legacy_short_lived("r7-abc.part"));
        assert!(!is_legacy_short_lived("r7-"));
        assert!(!is_legacy_short_lived("r-abc"));
        assert!(!is_legacy_short_lived("rx-abc"));
        let digest = hex(&Sha256::digest(b"https://example.com/a.jpg"));
        assert!(!is_legacy_short_lived(&digest));
    }
}
