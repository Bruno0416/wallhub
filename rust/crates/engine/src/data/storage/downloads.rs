//! Downloads repository. State mapping (`model::DownloadState` <-> `downloads.status`):
//! Queued=queued, Running=running, AwaitingCommit=committing, Completed=succeeded,
//! Failed=failed, Cancelled=cancelled, Missing=succeeded with `file_missing = 1`.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::wallpapers::{COLUMNS, summary_from_row};
use super::{
    conversion_error, error_kind_code, error_kind_from_code, is_unique_violation, now_ms, to_i64,
    to_u64,
};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{DownloadRecord, DownloadState, ErrorKind, WallpaperKey};

const D_COLUMNS: &str = "d.id, d.status, d.file_missing, d.bytes_done, d.bytes_total, \
     d.display_name, d.mime, d.content_uri, d.sha256, d.error_code, d.created_at, d.updated_at";

fn select(tail: &str) -> String {
    format!(
        "SELECT {D_COLUMNS}, {COLUMNS} FROM downloads d JOIN wallpapers w ON w.id = d.wallpaper_id {tail}"
    )
}

fn record_from_row(r: &Row<'_>) -> rusqlite::Result<DownloadRecord> {
    let status: String = r.get(1)?;
    let missing: bool = r.get(2)?;
    let state = match (status.as_str(), missing) {
        ("queued", _) => DownloadState::Queued,
        ("running", _) => DownloadState::Running,
        ("committing", _) => DownloadState::AwaitingCommit,
        ("succeeded", false) => DownloadState::Completed,
        ("succeeded", true) => DownloadState::Missing,
        ("failed", _) => DownloadState::Failed,
        ("cancelled", _) => DownloadState::Cancelled,
        (other, _) => return Err(conversion_error(1, format!("status {other}"))),
    };
    let error = r
        .get::<_, Option<String>>(9)?
        .map(|c| error_kind_from_code(&c).unwrap_or(ErrorKind::Unexpected));
    Ok(DownloadRecord {
        id: r.get(0)?,
        state,
        bytes_done: to_u64(r.get(3)?),
        bytes_total: r.get::<_, Option<i64>>(4)?.map(to_u64),
        display_name: r.get(5)?,
        mime: r.get(6)?,
        content_uri: r.get(7)?,
        sha256: r.get(8)?,
        error,
        created_at: r.get(10)?,
        updated_at: r.get(11)?,
        summary: summary_from_row(r, 12)?,
        // Filled by the download manager, which knows the providers and the retained files.
        retryable: false,
    })
}

fn query_records(
    conn: &Connection,
    tail: &str,
    p: &[&dyn rusqlite::ToSql],
) -> CoreResult<Vec<DownloadRecord>> {
    let mut stmt = conn.prepare_cached(&select(tail))?;
    let rows = stmt.query_map(p, record_from_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

fn query_one(
    conn: &Connection,
    tail: &str,
    p: &[&dyn rusqlite::ToSql],
) -> CoreResult<Option<DownloadRecord>> {
    let mut stmt = conn.prepare_cached(&select(tail))?;
    Ok(stmt.query_row(p, record_from_row).optional()?)
}

fn expect_changed(n: usize) -> CoreResult<()> {
    if n == 0 {
        Err(CoreError::new(ErrorKind::NotFound, "download not found"))
    } else {
        Ok(())
    }
}

fn active_conflict(e: rusqlite::Error) -> CoreError {
    if is_unique_violation(&e) {
        CoreError::new(
            ErrorKind::AlreadyExists,
            "download already active for wallpaper",
        )
    } else {
        e.into()
    }
}

/// Creates a queued download. A second active download of the same wallpaper is `AlreadyExists`.
pub fn insert(
    conn: &Connection,
    wallpaper_id: i64,
    display_name: &str,
    mime: Option<&str>,
    now_ms: i64,
) -> CoreResult<i64> {
    conn.execute(
        "INSERT INTO downloads (wallpaper_id, status, display_name, mime, created_at, updated_at)
         VALUES (?1, 'queued', ?2, ?3, ?4, ?4)",
        params![wallpaper_id, display_name, mime, now_ms],
    )
    .map_err(active_conflict)?;
    Ok(conn.last_insert_rowid())
}

pub fn get(conn: &Connection, id: i64) -> CoreResult<Option<DownloadRecord>> {
    query_one(conn, "WHERE d.id = ?1", &[&id])
}

/// All downloads, newest first.
pub fn list(conn: &Connection) -> CoreResult<Vec<DownloadRecord>> {
    query_records(conn, "ORDER BY d.created_at DESC, d.id DESC", &[])
}

pub fn find_latest_by_key(
    conn: &Connection,
    key: &WallpaperKey,
) -> CoreResult<Option<DownloadRecord>> {
    query_one(
        conn,
        "WHERE w.provider_id = ?1 AND w.external_id = ?2 ORDER BY d.id DESC LIMIT 1",
        &[&key.provider_id, &key.external_id],
    )
}

/// Sets the state. `error` is stored for any state (cleared when `None`). `Running` stamps
/// `started_at` once; `Failed`/`Cancelled`/`Completed` stamp `finished_at`.
pub fn set_state(
    conn: &Connection,
    id: i64,
    state: DownloadState,
    error: Option<ErrorKind>,
    now_ms: i64,
) -> CoreResult<()> {
    let (status, missing) = match state {
        DownloadState::Queued => ("queued", 0),
        DownloadState::Running => ("running", 0),
        DownloadState::AwaitingCommit => ("committing", 0),
        DownloadState::Completed => ("succeeded", 0),
        DownloadState::Failed => ("failed", 0),
        DownloadState::Cancelled => ("cancelled", 0),
        DownloadState::Missing => ("succeeded", 1),
    };
    let terminal = matches!(
        state,
        DownloadState::Completed
            | DownloadState::Failed
            | DownloadState::Cancelled
            | DownloadState::Missing
    );
    let n = conn
        .execute(
            "UPDATE downloads SET status = ?2, file_missing = ?3, error_code = ?4, updated_at = ?5,
                 started_at = CASE WHEN ?2 = 'running' THEN COALESCE(started_at, ?5) ELSE started_at END,
                 finished_at = CASE WHEN ?6 THEN ?5 ELSE NULL END
             WHERE id = ?1",
            params![id, status, missing, error.map(error_kind_code), now_ms, terminal],
        )
        .map_err(active_conflict)?;
    expect_changed(n)
}

pub fn set_progress(
    conn: &Connection,
    id: i64,
    bytes_done: u64,
    bytes_total: Option<u64>,
) -> CoreResult<()> {
    let n = conn.execute(
        "UPDATE downloads SET bytes_done = ?2, bytes_total = COALESCE(?3, bytes_total) WHERE id = ?1",
        params![id, to_i64(bytes_done), bytes_total.map(to_i64)],
    )?;
    expect_changed(n)
}

fn is_lower_hex(s: &str, len: usize) -> bool {
    s.len() == len && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
}

/// Records the verified file and moves to `committing`.
pub fn set_verified(
    conn: &Connection,
    id: i64,
    sha256: &str,
    md5: &str,
    bytes: u64,
    mime: &str,
    now_ms: i64,
) -> CoreResult<()> {
    if !is_lower_hex(sha256, 64) {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "sha256 must be 64 lowercase hex chars",
        ));
    }
    if !is_lower_hex(md5, 32) {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "md5 must be 32 lowercase hex chars",
        ));
    }
    let n = conn.execute(
        "UPDATE downloads SET status = 'committing', file_missing = 0, error_code = NULL,
             sha256 = ?2, md5 = ?6, bytes_done = ?3, bytes_total = ?3, mime = ?4, updated_at = ?5
         WHERE id = ?1",
        params![id, sha256, to_i64(bytes), mime, now_ms, md5],
    )?;
    expect_changed(n)
}

pub fn set_completed(conn: &Connection, id: i64, content_uri: &str, now_ms: i64) -> CoreResult<()> {
    let n = conn.execute(
        "UPDATE downloads SET status = 'succeeded', file_missing = 0, error_code = NULL,
             content_uri = ?2, finished_at = ?3, updated_at = ?3
         WHERE id = ?1",
        params![id, content_uri, now_ms],
    )?;
    expect_changed(n)
}

/// Marks a completed download whose published file no longer exists.
pub fn set_missing(conn: &Connection, id: i64) -> CoreResult<()> {
    let n = conn.execute(
        "UPDATE downloads SET file_missing = 1, updated_at = ?2
         WHERE id = ?1 AND status = 'succeeded'",
        params![id, now_ms()],
    )?;
    expect_changed(n)
}

/// Removes the download row (idempotent). The wallpaper snapshot stays.
pub fn delete(conn: &Connection, id: i64) -> CoreResult<()> {
    conn.execute("DELETE FROM downloads WHERE id = ?1", params![id])?;
    Ok(())
}

/// Queued/running downloads left by a previous process become failed (`DownloadInterrupted`).
pub fn mark_interrupted(conn: &Connection, now_ms: i64) -> CoreResult<u32> {
    let n = conn.execute(
        "UPDATE downloads SET status = 'failed', error_code = ?1, finished_at = ?2, updated_at = ?2
         WHERE status IN ('queued', 'running')",
        params![error_kind_code(ErrorKind::DownloadInterrupted), now_ms],
    )?;
    Ok(u32::try_from(n).unwrap_or(u32::MAX))
}

/// Downloads whose verified file still waits for the platform adapter to publish it.
pub fn awaiting_commit(conn: &Connection) -> CoreResult<Vec<DownloadRecord>> {
    query_records(conn, "WHERE d.status = 'committing' ORDER BY d.id", &[])
}

/// Latest completed, still present download with this content hash.
pub fn find_completed_by_sha256(
    conn: &Connection,
    sha256: &str,
) -> CoreResult<Option<DownloadRecord>> {
    query_one(
        conn,
        "WHERE d.sha256 = ?1 AND d.status = 'succeeded' AND d.file_missing = 0
         ORDER BY d.id DESC LIMIT 1",
        &[&sha256],
    )
}

/// Completed, still present downloads whose file has this MD5, newest first, with the wallpaper
/// they belong to (duplicate hint against a provider-declared checksum).
pub fn find_completed_by_md5(conn: &Connection, md5: &str) -> CoreResult<Vec<(i64, WallpaperKey)>> {
    let mut stmt = conn.prepare_cached(
        "SELECT d.id, w.provider_id, w.external_id FROM downloads d
         JOIN wallpapers w ON w.id = d.wallpaper_id
         WHERE d.md5 = ?1 AND d.status = 'succeeded' AND d.file_missing = 0
         ORDER BY d.id DESC",
    )?;
    let rows = stmt.query_map(params![md5], |r| {
        Ok((
            r.get::<_, i64>(0)?,
            WallpaperKey {
                provider_id: r.get(1)?,
                external_id: r.get(2)?,
            },
        ))
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}
