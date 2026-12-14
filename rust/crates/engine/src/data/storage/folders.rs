//! Folders and folder memberships.

use rusqlite::{Connection, OptionalExtension, params};

use super::favorites::MAX_PAGE;
use super::wallpapers::{COLUMN_COUNT, COLUMNS, summary_from_row};
use super::{is_unique_violation, to_u64};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{CoverThumb, ErrorKind, Folder, LibraryItem, LibrarySort, WallpaperKey};

pub const MAX_NAME_CHARS: usize = 80;

/// Trims and validates a folder name.
pub fn validate_name(name: &str) -> CoreResult<String> {
    let n = name.trim();
    if n.is_empty() || n.chars().count() > MAX_NAME_CHARS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "folder name must be 1-80 characters",
        ));
    }
    Ok(n.to_string())
}

fn name_conflict(e: rusqlite::Error) -> CoreError {
    if is_unique_violation(&e) {
        CoreError::new(ErrorKind::AlreadyExists, "folder name already exists")
    } else {
        e.into()
    }
}

fn not_found() -> CoreError {
    CoreError::new(ErrorKind::NotFound, "folder not found")
}

pub fn create(conn: &Connection, name: &str, now_ms: i64) -> CoreResult<i64> {
    let name = validate_name(name)?;
    conn.execute(
        "INSERT INTO folders (name, created_at, updated_at) VALUES (?1, ?2, ?2)",
        params![name, now_ms],
    )
    .map_err(name_conflict)?;
    Ok(conn.last_insert_rowid())
}

pub fn rename(conn: &Connection, id: i64, name: &str, now_ms: i64) -> CoreResult<()> {
    let name = validate_name(name)?;
    let n = conn
        .execute(
            "UPDATE folders SET name = ?2, updated_at = ?3 WHERE id = ?1",
            params![id, name, now_ms],
        )
        .map_err(name_conflict)?;
    if n == 0 {
        return Err(not_found());
    }
    Ok(())
}

/// Deletes the folder; memberships cascade, wallpapers/favourites/downloads are untouched.
pub fn delete(conn: &Connection, id: i64) -> CoreResult<()> {
    conn.execute("DELETE FROM folders WHERE id = ?1", params![id])?;
    Ok(())
}

pub fn get(conn: &Connection, id: i64) -> CoreResult<Option<Folder>> {
    let mut all = query_folders(conn, Some(id))?;
    Ok(all.pop())
}

pub fn list(conn: &Connection) -> CoreResult<Vec<Folder>> {
    query_folders(conn, None)
}

fn query_folders(conn: &Connection, only: Option<i64>) -> CoreResult<Vec<Folder>> {
    let mut stmt = conn.prepare_cached(
        "SELECT f.id, f.name, f.created_at, f.updated_at,
                (SELECT count(*) FROM folder_items i WHERE i.folder_id = f.id)
         FROM folders f
         WHERE (?1 IS NULL OR f.id = ?1)
         ORDER BY f.name COLLATE NOCASE, f.id",
    )?;
    let rows = stmt
        .query_map(params![only], |r| {
            Ok(Folder {
                id: r.get(0)?,
                name: r.get(1)?,
                created_at: r.get(2)?,
                updated_at: r.get(3)?,
                item_count: u32::try_from(to_u64(r.get(4)?)).unwrap_or(u32::MAX),
                cover_thumbs: Vec::new(),
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    let mut cover = conn.prepare_cached(
        "SELECT w.provider_id, w.thumb_url FROM folder_items i
         JOIN wallpapers w ON w.id = i.wallpaper_id
         WHERE i.folder_id = ?1 AND w.thumb_url <> ''
         ORDER BY i.position DESC LIMIT 4",
    )?;
    let mut out = Vec::with_capacity(rows.len());
    for mut f in rows {
        f.cover_thumbs = cover
            .query_map(params![f.id], |r| {
                Ok(CoverThumb {
                    provider_id: r.get(0)?,
                    url: r.get(1)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        out.push(f);
    }
    Ok(out)
}

/// Adds a wallpaper to a folder (idempotent). Returns true when newly added.
pub fn add_item(
    conn: &Connection,
    folder_id: i64,
    wallpaper_id: i64,
    now_ms: i64,
) -> CoreResult<bool> {
    let exists: bool = conn
        .query_row(
            "SELECT 1 FROM folders WHERE id = ?1",
            params![folder_id],
            |_| Ok(true),
        )
        .optional()?
        .unwrap_or(false);
    if !exists {
        return Err(not_found());
    }
    let n = conn.execute(
        "INSERT OR IGNORE INTO folder_items (folder_id, wallpaper_id, position, added_at)
         VALUES (?1, ?2, (SELECT COALESCE(MAX(position), 0) + 1 FROM folder_items WHERE folder_id = ?1), ?3)",
        params![folder_id, wallpaper_id, now_ms],
    )?;
    if n > 0 {
        touch(conn, folder_id, now_ms)?;
    }
    Ok(n > 0)
}

pub fn remove_item(
    conn: &Connection,
    folder_id: i64,
    key: &WallpaperKey,
    now_ms: i64,
) -> CoreResult<bool> {
    let n = conn.execute(
        "DELETE FROM folder_items WHERE folder_id = ?1 AND wallpaper_id IN
            (SELECT id FROM wallpapers WHERE provider_id = ?2 AND external_id = ?3)",
        params![folder_id, key.provider_id, key.external_id],
    )?;
    if n > 0 {
        touch(conn, folder_id, now_ms)?;
    }
    Ok(n > 0)
}

fn touch(conn: &Connection, folder_id: i64, now_ms: i64) -> CoreResult<()> {
    conn.execute(
        "UPDATE folders SET updated_at = ?2 WHERE id = ?1",
        params![folder_id, now_ms],
    )?;
    Ok(())
}

pub fn items(
    conn: &Connection,
    folder_id: i64,
    sort: LibrarySort,
    offset: u32,
    limit: u32,
) -> CoreResult<Vec<LibraryItem>> {
    let order = match sort {
        LibrarySort::NewestFirst => "i.position DESC",
        LibrarySort::OldestFirst => "i.position ASC",
    };
    let sql = format!(
        "SELECT {COLUMNS}, i.added_at,
                EXISTS (SELECT 1 FROM favorites f WHERE f.wallpaper_id = w.id)
         FROM folder_items i JOIN wallpapers w ON w.id = i.wallpaper_id
         WHERE i.folder_id = ?1
         ORDER BY {order} LIMIT ?2 OFFSET ?3"
    );
    let mut stmt = conn.prepare_cached(&sql)?;
    let rows = stmt.query_map(params![folder_id, limit.min(MAX_PAGE), offset], |r| {
        Ok(LibraryItem {
            summary: summary_from_row(r, 0)?,
            added_at: r.get(COLUMN_COUNT)?,
            is_favorite: r.get(COLUMN_COUNT + 1)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

pub fn containing(conn: &Connection, key: &WallpaperKey) -> CoreResult<Vec<i64>> {
    let mut stmt = conn.prepare_cached(
        "SELECT i.folder_id FROM folder_items i JOIN wallpapers w ON w.id = i.wallpaper_id
         WHERE w.provider_id = ?1 AND w.external_id = ?2 ORDER BY i.folder_id",
    )?;
    let rows = stmt.query_map(params![key.provider_id, key.external_id], |r| r.get(0))?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}
