//! Favourites repository.

use rusqlite::{Connection, params};

use super::wallpapers::{COLUMNS, summary_from_row};
use crate::domain::error::CoreResult;
use crate::domain::model::{LibraryItem, LibrarySort, WallpaperKey};

/// Hard cap on one page, whatever the caller asks for.
pub const MAX_PAGE: u32 = 200;

/// Marks a wallpaper as favourite. Returns true when newly added.
pub fn add(conn: &Connection, wallpaper_id: i64, now_ms: i64) -> CoreResult<bool> {
    Ok(conn.execute(
        "INSERT OR IGNORE INTO favorites (wallpaper_id, added_at) VALUES (?1, ?2)",
        params![wallpaper_id, now_ms],
    )? > 0)
}

/// Removes a favourite by key. Returns true when something was removed.
pub fn remove(conn: &Connection, key: &WallpaperKey) -> CoreResult<bool> {
    Ok(conn.execute(
        "DELETE FROM favorites WHERE wallpaper_id IN
            (SELECT id FROM wallpapers WHERE provider_id = ?1 AND external_id = ?2)",
        params![key.provider_id, key.external_id],
    )? > 0)
}

pub fn keys(conn: &Connection) -> CoreResult<Vec<WallpaperKey>> {
    let mut stmt = conn.prepare(
        "SELECT w.provider_id, w.external_id FROM favorites f
         JOIN wallpapers w ON w.id = f.wallpaper_id
         ORDER BY f.added_at DESC, f.wallpaper_id DESC",
    )?;
    let rows = stmt.query_map([], |r| {
        Ok(WallpaperKey {
            provider_id: r.get(0)?,
            external_id: r.get(1)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// One page of favourites ordered by `(added_at, wallpaper_id)`; `limit` is capped at [`MAX_PAGE`].
pub fn list(
    conn: &Connection,
    sort: LibrarySort,
    offset: u32,
    limit: u32,
) -> CoreResult<Vec<LibraryItem>> {
    let order = match sort {
        LibrarySort::NewestFirst => "f.added_at DESC, f.wallpaper_id DESC",
        LibrarySort::OldestFirst => "f.added_at ASC, f.wallpaper_id ASC",
    };
    let sql = format!(
        "SELECT {COLUMNS}, f.added_at FROM favorites f
         JOIN wallpapers w ON w.id = f.wallpaper_id
         ORDER BY {order} LIMIT ?1 OFFSET ?2"
    );
    let mut stmt = conn.prepare_cached(&sql)?;
    let rows = stmt.query_map(params![limit.min(MAX_PAGE), offset], |r| {
        Ok(LibraryItem {
            summary: summary_from_row(r, 0)?,
            is_favorite: true,
            added_at: r.get(super::wallpapers::COLUMN_COUNT)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}
