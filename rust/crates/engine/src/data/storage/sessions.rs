//! Per-provider explore session (query and scroll anchor), restored after a switch or restart.

use rusqlite::{Connection, OptionalExtension, params};

use super::wallpapers::ensure_provider;
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ErrorKind, ProviderSession, SearchQuery, SortKey};

pub const MAX_ANCHOR_CHARS: usize = 64;

/// Returns the stored session. A stored query that no longer parses yields `None` (logged), so
/// an unreadable row never blocks the app start.
pub fn get(conn: &Connection, provider_id: &str) -> CoreResult<Option<ProviderSession>> {
    let row: Option<(String, Option<String>, i64)> = conn
        .query_row(
            "SELECT query_json, anchor_external_id, updated_at
             FROM provider_sessions WHERE provider_id = ?1",
            params![provider_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )
        .optional()?;
    let Some((json, anchor, updated_at)) = row else {
        return Ok(None);
    };
    match serde_json::from_str::<SearchQuery>(&json) {
        Ok(query) => Ok(Some(ProviderSession {
            provider_id: provider_id.to_string(),
            query,
            anchor_external_id: anchor,
            updated_at,
        })),
        Err(e) => {
            tracing::warn!(
                provider = provider_id,
                error = %e,
                "stored provider session query is unreadable; ignoring it"
            );
            Ok(None)
        }
    }
}

/// Inserts or replaces the session of `session.provider_id`; `updated_at` is `now_ms`.
/// The seed is kept only for the random sort (a random feed restores its seed).
pub fn put(conn: &Connection, session: &ProviderSession, now_ms: i64) -> CoreResult<()> {
    let mut query = session.query.clone();
    if query.sort != SortKey::Random {
        query.seed = None;
    }
    if session
        .anchor_external_id
        .as_ref()
        .is_some_and(|a| a.chars().count() > MAX_ANCHOR_CHARS)
    {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "anchor id must be at most 64 characters",
        ));
    }
    let json = super::saved_searches::bounded_query_json(&query)?;
    ensure_provider(conn, &session.provider_id, now_ms)?;
    conn.execute(
        "INSERT INTO provider_sessions (provider_id, query_json, anchor_external_id, updated_at)
         VALUES (?1, ?2, ?3, ?4)
         ON CONFLICT (provider_id) DO UPDATE SET
             query_json = excluded.query_json,
             anchor_external_id = excluded.anchor_external_id,
             updated_at = excluded.updated_at",
        params![
            session.provider_id,
            json,
            session.anchor_external_id,
            now_ms
        ],
    )?;
    Ok(())
}
