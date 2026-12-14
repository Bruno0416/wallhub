//! Saved palettes (schema v3): named lists of 1 to 5 colours, names unique case-insensitively.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{conversion_error, is_unique_violation};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ErrorKind, MAX_PALETTE_COLORS, SavedPalette};

pub const MAX_NAME_CHARS: usize = 80;

/// Trims and validates a palette name (1..=80 characters).
pub fn validate_name(name: &str) -> CoreResult<String> {
    let n = name.trim();
    if n.is_empty() || n.chars().count() > MAX_NAME_CHARS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "palette name must be 1-80 characters",
        ));
    }
    Ok(n.to_string())
}

/// Validates 1..=5 colours in `0x000000..=0xFFFFFF`.
pub fn validate_colors(colors: &[u32]) -> CoreResult<()> {
    if colors.is_empty() || colors.len() > MAX_PALETTE_COLORS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "a palette has 1 to 5 colours",
        ));
    }
    if colors.iter().any(|&c| c > 0xFF_FFFF) {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "colour out of range",
        ));
    }
    Ok(())
}

const COLUMNS: &str = "id, name, colors_json, created_at, updated_at";

fn from_row(r: &Row<'_>) -> rusqlite::Result<SavedPalette> {
    let json: String = r.get(2)?;
    let colors: Vec<u32> = serde_json::from_str(&json)
        .map_err(|e| conversion_error(2, format!("saved palette colors_json: {e}")))?;
    Ok(SavedPalette {
        id: r.get(0)?,
        name: r.get(1)?,
        colors,
        created_at: r.get(3)?,
        updated_at: r.get(4)?,
    })
}

fn name_conflict(e: rusqlite::Error) -> CoreError {
    if is_unique_violation(&e) {
        CoreError::new(ErrorKind::AlreadyExists, "palette name already exists")
    } else {
        e.into()
    }
}

fn colors_json(colors: &[u32]) -> CoreResult<String> {
    serde_json::to_string(colors).map_err(|e| CoreError::database(format!("colors: {e}")))
}

/// Errors: `InvalidInput` (name or colours), `AlreadyExists` (same name, any case).
pub fn create(conn: &Connection, name: &str, colors: &[u32], now_ms: i64) -> CoreResult<i64> {
    let name = validate_name(name)?;
    validate_colors(colors)?;
    conn.execute(
        "INSERT INTO saved_palettes (name, colors_json, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?3)",
        params![name, colors_json(colors)?, now_ms],
    )
    .map_err(name_conflict)?;
    Ok(conn.last_insert_rowid())
}

/// Replaces name and colours of an existing palette.
/// Errors: `InvalidInput`, `AlreadyExists`, `NotFound`.
pub fn update(
    conn: &Connection,
    id: i64,
    name: &str,
    colors: &[u32],
    now_ms: i64,
) -> CoreResult<()> {
    let name = validate_name(name)?;
    validate_colors(colors)?;
    let n = conn
        .execute(
            "UPDATE saved_palettes SET name = ?2, colors_json = ?3, updated_at = ?4
             WHERE id = ?1",
            params![id, name, colors_json(colors)?, now_ms],
        )
        .map_err(name_conflict)?;
    if n == 0 {
        return Err(CoreError::new(ErrorKind::NotFound, "palette not found"));
    }
    Ok(())
}

pub fn get(conn: &Connection, id: i64) -> CoreResult<Option<SavedPalette>> {
    Ok(conn
        .query_row(
            &format!("SELECT {COLUMNS} FROM saved_palettes WHERE id = ?1"),
            params![id],
            from_row,
        )
        .optional()?)
}

/// Every palette, newest first.
pub fn list(conn: &Connection) -> CoreResult<Vec<SavedPalette>> {
    let mut stmt = conn.prepare_cached(&format!(
        "SELECT {COLUMNS} FROM saved_palettes ORDER BY created_at DESC, id DESC"
    ))?;
    let rows = stmt.query_map([], from_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Errors: `NotFound` when the id does not exist.
pub fn delete(conn: &Connection, id: i64) -> CoreResult<()> {
    let n = conn.execute("DELETE FROM saved_palettes WHERE id = ?1", params![id])?;
    if n == 0 {
        return Err(CoreError::new(ErrorKind::NotFound, "palette not found"));
    }
    Ok(())
}
