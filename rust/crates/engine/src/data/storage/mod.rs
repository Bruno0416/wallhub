//! The only module that executes SQL. Owner: storage/library team (B2).
//! Contract: one connection behind a mutex, used from the blocking pool via [`Storage::call`].
//! Repositories are plain functions over `&Connection` (a `&Transaction` derefs to it), so the
//! caller decides the transaction boundary.

pub mod downloads;
pub mod duplicates;
pub mod favorites;
pub mod folders;
pub mod hidden_tags;
pub mod history;
pub mod migrations;
pub mod preferences;
pub mod saved_palettes;
pub mod saved_searches;
pub mod sessions;
pub mod wallpapers;

use std::path::Path;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use rusqlite::{Connection, Transaction, TransactionBehavior};

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::ErrorKind;

#[derive(Clone)]
pub struct Storage {
    conn: Arc<Mutex<Connection>>,
}

impl Storage {
    /// Opens (creating if needed) the database file, sets pragmas and runs migrations.
    pub fn open(path: &Path) -> CoreResult<Self> {
        let conn = Connection::open(path)?;
        Self::from_connection(conn)
    }

    pub fn open_in_memory() -> CoreResult<Self> {
        Self::from_connection(Connection::open_in_memory()?)
    }

    fn from_connection(mut conn: Connection) -> CoreResult<Self> {
        configure(&conn)?;
        migrations::run(&mut conn)?;
        Ok(Self {
            conn: Arc::new(Mutex::new(conn)),
        })
    }

    /// Current `PRAGMA user_version` (the number of applied migrations).
    pub fn schema_version(&self) -> CoreResult<u32> {
        let guard = self.conn.lock().unwrap_or_else(|p| p.into_inner());
        migrations::current_version(&guard)
    }

    /// Runs `f` with exclusive access to the connection on the tokio blocking pool.
    pub async fn call<R, F>(&self, f: F) -> CoreResult<R>
    where
        R: Send + 'static,
        F: FnOnce(&mut Connection) -> CoreResult<R> + Send + 'static,
    {
        let conn = self.conn.clone();
        tokio::task::spawn_blocking(move || {
            let mut guard = conn.lock().unwrap_or_else(|p| p.into_inner());
            f(&mut guard)
        })
        .await
        .map_err(|e| CoreError::unexpected(format!("storage task: {e}")))?
    }
}

/// Per-connection pragmas ([data/integrity](../../../../../docs/data/integrity.md)).
fn configure(conn: &Connection) -> CoreResult<()> {
    conn.busy_timeout(Duration::from_millis(5000))?;
    // Returns the resulting mode ("wal", or "memory" for in-memory databases).
    conn.pragma_update_and_check(None, "journal_mode", "WAL", |r| r.get::<_, String>(0))?;
    conn.pragma_update(None, "synchronous", "NORMAL")?;
    conn.pragma_update(None, "foreign_keys", "ON")?;
    conn.pragma_update(None, "trusted_schema", "OFF")?;
    let fk: i64 = conn.query_row("PRAGMA foreign_keys", [], |r| r.get(0))?;
    if fk != 1 {
        return Err(CoreError::database(
            "foreign_keys pragma could not be enabled",
        ));
    }
    Ok(())
}

/// Starts a write transaction that takes the write lock up front.
pub fn write_tx(conn: &mut Connection) -> CoreResult<Transaction<'_>> {
    Ok(conn.transaction_with_behavior(TransactionBehavior::Immediate)?)
}

/// Current time, epoch milliseconds UTC.
pub fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| i64::try_from(d.as_millis()).unwrap_or(i64::MAX))
        .unwrap_or(0)
}

/// True for a UNIQUE or PRIMARY KEY constraint violation.
pub(crate) fn is_unique_violation(e: &rusqlite::Error) -> bool {
    matches!(
        e,
        rusqlite::Error::SqliteFailure(f, _)
            if f.extended_code.get() == rusqlite::ffi::SQLITE_CONSTRAINT_UNIQUE
                || f.extended_code.get() == rusqlite::ffi::SQLITE_CONSTRAINT_PRIMARYKEY
    )
}

pub(crate) fn to_i64(v: u64) -> i64 {
    i64::try_from(v).unwrap_or(i64::MAX)
}

pub(crate) fn to_u64(v: i64) -> u64 {
    u64::try_from(v).unwrap_or(0)
}

/// Builds a row-conversion error for a stored value that does not parse.
pub(crate) fn conversion_error(idx: usize, msg: impl Into<String>) -> rusqlite::Error {
    rusqlite::Error::FromSqlConversionFailure(
        idx,
        rusqlite::types::Type::Text,
        Box::<dyn std::error::Error + Send + Sync>::from(msg.into()),
    )
}

/// Stable storage code of an [`ErrorKind`] (snake_case). Stored in `downloads.error_code`.
pub fn error_kind_code(kind: ErrorKind) -> &'static str {
    match kind {
        ErrorKind::Offline => "offline",
        ErrorKind::Timeout => "timeout",
        ErrorKind::ConnectionFailure => "connection_failure",
        ErrorKind::RateLimited => "rate_limited",
        ErrorKind::InvalidApiKey => "invalid_api_key",
        ErrorKind::AuthenticationRequired => "authentication_required",
        ErrorKind::ContentRestricted => "content_restricted",
        ErrorKind::NotFound => "not_found",
        ErrorKind::UnsupportedCapability => "unsupported_capability",
        ErrorKind::InvalidResponse => "invalid_response",
        ErrorKind::InvalidQuery => "invalid_query",
        ErrorKind::InvalidInput => "invalid_input",
        ErrorKind::QuotaExhausted => "quota_exhausted",
        ErrorKind::DownloadNotAuthorized => "download_not_authorized",
        ErrorKind::AlreadyExists => "already_exists",
        ErrorKind::DatabaseFailure => "database_failure",
        ErrorKind::StorageFailure => "storage_failure",
        ErrorKind::InsufficientSpace => "insufficient_space",
        ErrorKind::DownloadInterrupted => "download_interrupted",
        ErrorKind::IntegrityFailure => "integrity_failure",
        ErrorKind::Cancelled => "cancelled",
        ErrorKind::Unexpected => "unexpected",
    }
}

/// Inverse of [`error_kind_code`]; unknown codes (written by a newer app) map to `None`.
pub fn error_kind_from_code(code: &str) -> Option<ErrorKind> {
    Some(match code {
        "offline" => ErrorKind::Offline,
        "timeout" => ErrorKind::Timeout,
        "connection_failure" => ErrorKind::ConnectionFailure,
        "rate_limited" => ErrorKind::RateLimited,
        "invalid_api_key" => ErrorKind::InvalidApiKey,
        "authentication_required" => ErrorKind::AuthenticationRequired,
        "content_restricted" => ErrorKind::ContentRestricted,
        "not_found" => ErrorKind::NotFound,
        "unsupported_capability" => ErrorKind::UnsupportedCapability,
        "invalid_response" => ErrorKind::InvalidResponse,
        "invalid_query" => ErrorKind::InvalidQuery,
        "invalid_input" => ErrorKind::InvalidInput,
        "already_exists" => ErrorKind::AlreadyExists,
        "database_failure" => ErrorKind::DatabaseFailure,
        "storage_failure" => ErrorKind::StorageFailure,
        "insufficient_space" => ErrorKind::InsufficientSpace,
        "download_interrupted" => ErrorKind::DownloadInterrupted,
        "integrity_failure" => ErrorKind::IntegrityFailure,
        "cancelled" => ErrorKind::Cancelled,
        "unexpected" => ErrorKind::Unexpected,
        "quota_exhausted" => ErrorKind::QuotaExhausted,
        "download_not_authorized" => ErrorKind::DownloadNotAuthorized,
        _ => return None,
    })
}

/// SQLite failures surface as `ErrorKind::DatabaseFailure`; the detail stays in redacted logs.
impl From<rusqlite::Error> for crate::domain::error::CoreError {
    fn from(e: rusqlite::Error) -> Self {
        crate::domain::error::CoreError::database(e)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn error_codes_round_trip() {
        let all = [
            ErrorKind::Offline,
            ErrorKind::Timeout,
            ErrorKind::ConnectionFailure,
            ErrorKind::RateLimited,
            ErrorKind::InvalidApiKey,
            ErrorKind::AuthenticationRequired,
            ErrorKind::ContentRestricted,
            ErrorKind::NotFound,
            ErrorKind::UnsupportedCapability,
            ErrorKind::InvalidResponse,
            ErrorKind::InvalidQuery,
            ErrorKind::InvalidInput,
            ErrorKind::AlreadyExists,
            ErrorKind::DatabaseFailure,
            ErrorKind::StorageFailure,
            ErrorKind::InsufficientSpace,
            ErrorKind::DownloadInterrupted,
            ErrorKind::IntegrityFailure,
            ErrorKind::Cancelled,
            ErrorKind::Unexpected,
        ];
        for k in all {
            assert_eq!(error_kind_from_code(error_kind_code(k)), Some(k));
        }
        assert_eq!(error_kind_from_code("bogus"), None);
    }
}
