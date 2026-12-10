//! Downloads: event stream, start/cancel/retry, platform commit handshake.

use std::sync::Arc;

use engine::domain::model::{
    CommitRequest, DownloadEvent, DownloadRecord, ErrorKind, WallpaperKey, WallpaperSummary,
};

use super::core::{core, with_core};
use super::error::BridgeResult;
use crate::frb_generated::StreamSink;

/// Subscribes to download events for the app session (replaces any previous subscriber).
/// The stream ends when the core shuts down or Dart cancels the subscription.
pub fn download_events(sink: StreamSink<DownloadEvent>) -> BridgeResult<()> {
    core()?.downloads.set_event_sink(Arc::new(move |event| {
        if sink.add(event).is_err() {
            tracing::debug!("download event subscriber gone");
        }
    }));
    Ok(())
}

pub async fn download_start(summary: WallpaperSummary) -> BridgeResult<DownloadRecord> {
    with_core(|c| async move { c.downloads.start(summary).await }).await
}

pub async fn download_cancel(download_id: i64) -> BridgeResult<()> {
    with_core(|c| async move { c.downloads.cancel(download_id).await }).await
}

pub async fn download_retry(download_id: i64) -> BridgeResult<DownloadRecord> {
    with_core(|c| async move { c.downloads.retry(download_id).await }).await
}

pub async fn downloads_list() -> BridgeResult<Vec<DownloadRecord>> {
    with_core(|c| async move { c.downloads.list().await }).await
}

pub async fn download_find(key: WallpaperKey) -> BridgeResult<Option<DownloadRecord>> {
    with_core(|c| async move { c.downloads.find(key).await }).await
}

pub async fn downloads_pending_commits() -> BridgeResult<Vec<CommitRequest>> {
    with_core(|c| async move { c.downloads.pending_commits().await }).await
}

pub async fn download_commit_done(
    download_id: i64,
    content_uri: String,
) -> BridgeResult<DownloadRecord> {
    with_core(|c| async move { c.downloads.commit_done(download_id, content_uri).await }).await
}

pub async fn download_commit_failed(
    download_id: i64,
    kind: ErrorKind,
) -> BridgeResult<DownloadRecord> {
    with_core(|c| async move { c.downloads.commit_failed(download_id, kind).await }).await
}

pub async fn download_mark_missing(download_id: i64) -> BridgeResult<DownloadRecord> {
    with_core(|c| async move { c.downloads.mark_missing(download_id).await }).await
}

/// Removes the history row only; never deletes the published file.
pub async fn download_remove_record(download_id: i64) -> BridgeResult<()> {
    with_core(|c| async move { c.downloads.remove_record(download_id).await }).await
}
