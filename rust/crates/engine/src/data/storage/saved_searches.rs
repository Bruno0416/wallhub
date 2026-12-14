//! Saved searches: named queries, always bound to one provider.

use rusqlite::{Connection, Row, params};

use super::wallpapers::ensure_provider;
use super::{conversion_error, is_unique_violation};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ErrorKind, SavedSearch, SearchQuery};

pub const MAX_NAME_CHARS: usize = 80;

/// Trims and validates a saved-search name (1..=80 characters).
pub fn validate_name(name: &str) -> CoreResult<String> {
    let n = name.trim();
    if n.is_empty() || n.chars().count() > MAX_NAME_CHARS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "saved search name must be 1-80 characters",
        ));
    }
    Ok(n.to_string())
}

pub const MAX_QUERY_TEXT_CHARS: usize = 128;
pub const MAX_QUERY_JSON_BYTES: usize = 8 * 1024;

/// Serializes a query for storage after bounding its free text and its serialized size.
/// Errors: `InvalidInput` (text over 128 characters, JSON over 8 KiB).
pub fn bounded_query_json(query: &SearchQuery) -> CoreResult<String> {
    if query.text.chars().count() > MAX_QUERY_TEXT_CHARS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "query text must be at most 128 characters",
        ));
    }
    let json = serde_json::to_string(query)
        .map_err(|e| CoreError::database(format!("query json: {e}")))?;
    if json.len() > MAX_QUERY_JSON_BYTES {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "query is too large to store",
        ));
    }
    Ok(json)
}

const COLUMNS: &str = "id, provider_id, name, query_json, created_at";

fn from_row(r: &Row<'_>) -> rusqlite::Result<SavedSearch> {
    let json: String = r.get(3)?;
    let query: SearchQuery = serde_json::from_str(&json)
        .map_err(|e| conversion_error(3, format!("saved search query_json: {e}")))?;
    Ok(SavedSearch {
        id: r.get(0)?,
        provider_id: r.get(1)?,
        name: r.get(2)?,
        query,
        created_at: r.get(4)?,
    })
}

/// Stores a named query for `provider_id`. The random seed is never persisted.
/// Errors: `InvalidInput` (name), `AlreadyExists` (same provider and name).
pub fn create(
    conn: &Connection,
    provider_id: &str,
    name: &str,
    query: &SearchQuery,
    now_ms: i64,
) -> CoreResult<i64> {
    let name = validate_name(name)?;
    let mut query = query.clone();
    query.seed = None;
    let json = bounded_query_json(&query)?;
    ensure_provider(conn, provider_id, now_ms)?;
    conn.execute(
        "INSERT INTO saved_searches (provider_id, name, query_json, created_at)
         VALUES (?1, ?2, ?3, ?4)",
        params![provider_id, name, json, now_ms],
    )
    .map_err(|e| {
        if is_unique_violation(&e) {
            CoreError::new(ErrorKind::AlreadyExists, "saved search name already exists")
        } else {
            e.into()
        }
    })?;
    Ok(conn.last_insert_rowid())
}

pub fn get(conn: &Connection, id: i64) -> CoreResult<Option<SavedSearch>> {
    use rusqlite::OptionalExtension;
    Ok(conn
        .query_row(
            &format!("SELECT {COLUMNS} FROM saved_searches WHERE id = ?1"),
            params![id],
            from_row,
        )
        .optional()?)
}

/// Saved searches of one provider, newest first.
pub fn list(conn: &Connection, provider_id: &str) -> CoreResult<Vec<SavedSearch>> {
    let mut stmt = conn.prepare_cached(&format!(
        "SELECT {COLUMNS} FROM saved_searches WHERE provider_id = ?1
         ORDER BY created_at DESC, id DESC"
    ))?;
    let rows = stmt.query_map(params![provider_id], from_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Errors: `NotFound` when the id does not exist.
pub fn delete(conn: &Connection, id: i64) -> CoreResult<()> {
    let n = conn.execute("DELETE FROM saved_searches WHERE id = ?1", params![id])?;
    if n == 0 {
        return Err(CoreError::new(
            ErrorKind::NotFound,
            "saved search not found",
        ));
    }
    Ok(())
}
