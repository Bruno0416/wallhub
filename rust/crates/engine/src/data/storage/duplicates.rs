//! Checksum-based duplicate hints across the local library. Hints only; records are never merged.

use std::collections::HashSet;

use rusqlite::{Connection, params};

use super::wallpapers::{COLUMNS, summary_from_row};
use crate::domain::error::CoreResult;
use crate::domain::model::{DuplicateHint, DuplicateSource, WallpaperSummary};

/// Maximum hints returned for one wallpaper.
pub const MAX_HINTS: usize = 10;

/// MD5 of the wallpaper itself: the provider-declared one, else the checksum of one of its own
/// completed downloads.
fn own_md5(conn: &Connection, summary: &WallpaperSummary) -> CoreResult<Option<String>> {
    if let Some(m) = super::wallpapers::normalize_md5(summary.md5.as_deref()) {
        return Ok(Some(m));
    }
    let mut stmt = conn.prepare_cached(
        "SELECT d.md5 FROM downloads d JOIN wallpapers w ON w.id = d.wallpaper_id
         WHERE w.provider_id = ?1 AND w.external_id = ?2 AND d.status = 'succeeded'
           AND d.file_missing = 0 AND d.md5 IS NOT NULL
         ORDER BY d.id DESC LIMIT 1",
    )?;
    let mut rows = stmt.query(params![summary.key.provider_id, summary.key.external_id])?;
    Ok(match rows.next()? {
        Some(r) => Some(r.get::<_, String>(0)?),
        None => None,
    })
}

/// Other library entries (different key) whose file has the same MD5 as `summary`.
pub fn find(conn: &Connection, summary: &WallpaperSummary) -> CoreResult<Vec<DuplicateHint>> {
    let Some(md5) = own_md5(conn, summary)? else {
        return Ok(Vec::new());
    };
    let (pid, eid) = (&summary.key.provider_id, &summary.key.external_id);
    let mut out: Vec<DuplicateHint> = Vec::new();
    let mut seen: HashSet<(String, String, u8)> = HashSet::new();
    let mut push = |hint: DuplicateHint| {
        let tag = match hint.source {
            DuplicateSource::Favorite => 0,
            DuplicateSource::Folder => 1,
            DuplicateSource::Download => 2,
        };
        let k = (
            hint.summary.key.provider_id.clone(),
            hint.summary.key.external_id.clone(),
            tag,
        );
        if seen.insert(k) {
            out.push(hint);
        }
    };

    let queries: [(&str, DuplicateSource); 3] = [
        (
            "SELECT {C} FROM wallpapers w JOIN favorites f ON f.wallpaper_id = w.id
             WHERE w.md5 = ?1 AND NOT (w.provider_id = ?2 AND w.external_id = ?3)
             ORDER BY f.added_at DESC, w.id DESC",
            DuplicateSource::Favorite,
        ),
        (
            "SELECT {C} FROM wallpapers w
             WHERE w.md5 = ?1 AND NOT (w.provider_id = ?2 AND w.external_id = ?3)
               AND EXISTS (SELECT 1 FROM folder_items i WHERE i.wallpaper_id = w.id)
             ORDER BY w.id DESC",
            DuplicateSource::Folder,
        ),
        (
            "SELECT {C} FROM wallpapers w
             WHERE NOT (w.provider_id = ?2 AND w.external_id = ?3)
               AND EXISTS (SELECT 1 FROM downloads d WHERE d.wallpaper_id = w.id
                   AND d.md5 = ?1 AND d.status = 'succeeded' AND d.file_missing = 0)
             ORDER BY w.id DESC",
            DuplicateSource::Download,
        ),
    ];
    for (sql, source) in queries {
        let sql = sql.replace("{C}", COLUMNS);
        let mut stmt = conn.prepare_cached(&sql)?;
        let rows = stmt.query_map(params![md5, pid, eid], |r| summary_from_row(r, 0))?;
        for row in rows {
            push(DuplicateHint {
                summary: row?,
                source,
            });
        }
    }
    out.truncate(MAX_HINTS);
    Ok(out)
}
