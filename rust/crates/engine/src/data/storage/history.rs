//! Search history (text queries only).

use rusqlite::{Connection, params};

use super::wallpapers::ensure_provider;
use crate::domain::error::CoreResult;
use crate::domain::model::SearchHistoryEntry;

/// Entries kept per provider.
pub const CAP_PER_PROVIDER: i64 = 50;
const MAX_LABEL_CHARS: usize = 200;

/// Normalised identity of a query: trimmed, whitespace collapsed, lower-cased.
pub fn query_key(text: &str) -> String {
    text.split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .to_lowercase()
}

/// Records (or bumps) a search. Empty text is ignored. Trims to the cap in the same call.
pub fn add(conn: &Connection, provider_id: &str, text: &str, now_ms: i64) -> CoreResult<()> {
    let label: String = text
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .chars()
        .take(MAX_LABEL_CHARS)
        .collect();
    if label.is_empty() {
        return Ok(());
    }
    let key = query_key(&label);
    ensure_provider(conn, provider_id, now_ms)?;
    conn.execute(
        "INSERT INTO search_history
             (provider_id, query_key, label, use_count, first_used_at, last_used_at)
         VALUES (?1, ?2, ?3, 1, ?4, ?4)
         ON CONFLICT (provider_id, query_key) DO UPDATE SET
             label = excluded.label, use_count = use_count + 1,
             last_used_at = excluded.last_used_at",
        params![provider_id, key, label, now_ms],
    )?;
    conn.execute(
        "DELETE FROM search_history WHERE provider_id = ?1 AND id NOT IN
            (SELECT id FROM search_history WHERE provider_id = ?1
             ORDER BY last_used_at DESC, id DESC LIMIT ?2)",
        params![provider_id, CAP_PER_PROVIDER],
    )?;
    Ok(())
}

pub fn list(
    conn: &Connection,
    provider_id: &str,
    limit: u32,
) -> CoreResult<Vec<SearchHistoryEntry>> {
    let mut stmt = conn.prepare_cached(
        "SELECT id, provider_id, label, last_used_at FROM search_history
         WHERE provider_id = ?1 ORDER BY last_used_at DESC, id DESC LIMIT ?2",
    )?;
    let rows = stmt.query_map(
        params![provider_id, limit.min(CAP_PER_PROVIDER as u32)],
        |r| {
            Ok(SearchHistoryEntry {
                id: r.get(0)?,
                provider_id: r.get(1)?,
                text: r.get(2)?,
                used_at: r.get(3)?,
            })
        },
    )?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

pub fn delete(conn: &Connection, id: i64) -> CoreResult<()> {
    conn.execute("DELETE FROM search_history WHERE id = ?1", params![id])?;
    Ok(())
}

pub fn clear(conn: &Connection) -> CoreResult<()> {
    conn.execute("DELETE FROM search_history", [])?;
    Ok(())
}
