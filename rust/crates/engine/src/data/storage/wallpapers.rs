//! Wallpaper metadata snapshots and provider rows.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{conversion_error, to_i64, to_u64};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ContentRating, WallpaperCategory, WallpaperKey, WallpaperSummary};

/// Column list (table alias `w`) read by [`summary_from_row`], 20 columns.
pub(crate) const COLUMNS: &str = "w.provider_id, w.external_id, w.width, w.height, w.file_size, \
     w.mime, w.category, w.purity, w.thumb_url, w.preview_url, w.original_url, w.page_url, \
     w.source_url, w.colors_json, w.remote_favorites, w.remote_views, w.remote_created_at, \
     w.md5, w.attribution_json, w.tones_json";

/// Number of columns in [`COLUMNS`].
pub(crate) const COLUMN_COUNT: usize = 20;

fn category_code(c: WallpaperCategory) -> &'static str {
    match c {
        WallpaperCategory::General => "general",
        WallpaperCategory::Anime => "anime",
        WallpaperCategory::People => "people",
    }
}

fn rating_code(r: ContentRating) -> &'static str {
    match r {
        ContentRating::Safe => "safe",
        ContentRating::Sketchy => "sketchy",
        ContentRating::Restricted => "nsfw",
    }
}

/// Maps a stored rating code (`safe`, `sketchy`, `nsfw`) back to the model.
pub(crate) fn rating_from_code(code: &str) -> Option<ContentRating> {
    match code {
        "safe" => Some(ContentRating::Safe),
        "sketchy" => Some(ContentRating::Sketchy),
        "nsfw" => Some(ContentRating::Restricted),
        _ => None,
    }
}

pub(crate) fn rating_to_code(r: ContentRating) -> &'static str {
    rating_code(r)
}

/// Makes sure the provider row exists (provider rows are never deleted).
pub fn ensure_provider(conn: &Connection, provider_id: &str, now_ms: i64) -> CoreResult<()> {
    if provider_id.is_empty() {
        return Err(CoreError::new(
            crate::domain::model::ErrorKind::InvalidInput,
            "empty provider id",
        ));
    }
    conn.execute(
        "INSERT INTO providers (id, first_used_at, last_used_at) VALUES (?1, ?2, ?2)
         ON CONFLICT (id) DO UPDATE SET last_used_at = excluded.last_used_at",
        params![provider_id, now_ms],
    )?;
    Ok(())
}

/// Lowercase 32-hex MD5, or `None` for an absent or malformed value (never stored as a guess).
pub(crate) fn normalize_md5(md5: Option<&str>) -> Option<String> {
    let m = md5?.trim().to_ascii_lowercase();
    (m.len() == 32 && m.bytes().all(|b| b.is_ascii_hexdigit())).then_some(m)
}

/// Inserts or updates the snapshot of `summary`; keeps `first_seen_at`. Returns `wallpapers.id`.
pub fn upsert(conn: &Connection, summary: &WallpaperSummary, now_ms: i64) -> CoreResult<i64> {
    ensure_provider(conn, &summary.key.provider_id, now_ms)?;
    let colors = serde_json::to_string(&summary.colors)
        .map_err(|e| CoreError::database(format!("colors: {e}")))?;
    let attribution = summary
        .attribution
        .as_ref()
        .map(serde_json::to_string)
        .transpose()
        .map_err(|e| CoreError::database(format!("attribution: {e}")))?;
    let tones = (!summary.tones.is_empty())
        .then(|| serde_json::to_string(&summary.tones))
        .transpose()
        .map_err(|e| CoreError::database(format!("tones: {e}")))?;
    let id = conn.query_row(
        "INSERT INTO wallpapers (provider_id, external_id, page_url, source_url, thumb_url,
             preview_url, original_url, width, height, file_size, mime, purity, category,
             colors_json, remote_favorites, remote_views, remote_created_at,
             first_seen_at, last_seen_at, md5, attribution_json, tones_json)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17,
             ?18, ?18, ?19, ?20, ?21)
         ON CONFLICT (provider_id, external_id) DO UPDATE SET
             page_url = excluded.page_url, source_url = excluded.source_url,
             thumb_url = excluded.thumb_url, preview_url = excluded.preview_url,
             original_url = excluded.original_url, width = excluded.width,
             height = excluded.height, file_size = excluded.file_size, mime = excluded.mime,
             purity = excluded.purity, category = excluded.category,
             colors_json = excluded.colors_json,
             remote_favorites = excluded.remote_favorites,
             remote_views = excluded.remote_views,
             remote_created_at = excluded.remote_created_at,
             last_seen_at = excluded.last_seen_at,
             md5 = COALESCE(excluded.md5, wallpapers.md5),
             attribution_json = COALESCE(excluded.attribution_json, wallpapers.attribution_json),
             tones_json = COALESCE(excluded.tones_json, wallpapers.tones_json)
         RETURNING id",
        params![
            summary.key.provider_id,
            summary.key.external_id,
            summary.page_url,
            summary.source_url,
            summary.thumb_url,
            summary.preview_url,
            summary.original_url,
            summary.width,
            summary.height,
            summary.file_size.map(to_i64),
            summary.mime,
            rating_code(summary.rating),
            summary.category.map(category_code),
            colors,
            summary.favorites.map(to_i64),
            summary.views.map(to_i64),
            summary.created_at,
            now_ms,
            normalize_md5(summary.md5.as_deref()),
            attribution,
            tones,
        ],
        |r| r.get::<_, i64>(0),
    )?;
    Ok(id)
}

/// Returns `wallpapers.id` for a key, if known.
pub fn find_id(conn: &Connection, key: &WallpaperKey) -> CoreResult<Option<i64>> {
    Ok(conn
        .query_row(
            "SELECT id FROM wallpapers WHERE provider_id = ?1 AND external_id = ?2",
            params![key.provider_id, key.external_id],
            |r| r.get(0),
        )
        .optional()?)
}

pub fn get_by_key(
    conn: &Connection,
    key: &WallpaperKey,
) -> CoreResult<Option<(i64, WallpaperSummary)>> {
    let sql = format!(
        "SELECT w.id, {COLUMNS} FROM wallpapers w WHERE w.provider_id = ?1 AND w.external_id = ?2"
    );
    Ok(conn
        .query_row(&sql, params![key.provider_id, key.external_id], |r| {
            Ok((r.get::<_, i64>(0)?, summary_from_row(r, 1)?))
        })
        .optional()?)
}

/// Rebuilds a summary from the columns of [`COLUMNS`] starting at index `base`.
pub(crate) fn summary_from_row(row: &Row<'_>, base: usize) -> rusqlite::Result<WallpaperSummary> {
    let category = match row.get::<_, Option<String>>(base + 6)? {
        None => None,
        Some(c) => Some(match c.as_str() {
            "general" => WallpaperCategory::General,
            "anime" => WallpaperCategory::Anime,
            "people" => WallpaperCategory::People,
            other => return Err(conversion_error(base + 6, format!("category {other}"))),
        }),
    };
    let purity: String = row.get(base + 7)?;
    let rating = rating_from_code(&purity)
        .ok_or_else(|| conversion_error(base + 7, format!("purity {purity}")))?;
    let colors_json: String = row.get(base + 13)?;
    let colors: Vec<u32> = serde_json::from_str(&colors_json)
        .map_err(|e| conversion_error(base + 13, format!("colors_json: {e}")))?;
    let attribution = match row.get::<_, Option<String>>(base + 18)? {
        None => None,
        Some(j) => Some(
            serde_json::from_str(&j)
                .map_err(|e| conversion_error(base + 18, format!("attribution_json: {e}")))?,
        ),
    };
    let tones = match row.get::<_, Option<String>>(base + 19)? {
        None => Vec::new(),
        Some(j) => serde_json::from_str(&j)
            .map_err(|e| conversion_error(base + 19, format!("tones_json: {e}")))?,
    };
    Ok(WallpaperSummary {
        key: WallpaperKey {
            provider_id: row.get(base)?,
            external_id: row.get(base + 1)?,
        },
        width: row.get(base + 2)?,
        height: row.get(base + 3)?,
        file_size: row.get::<_, Option<i64>>(base + 4)?.map(to_u64),
        mime: row.get(base + 5)?,
        category,
        rating,
        thumb_url: row.get(base + 8)?,
        preview_url: row.get(base + 9)?,
        original_url: row.get(base + 10)?,
        page_url: row.get(base + 11)?,
        source_url: row.get(base + 12)?,
        colors,
        favorites: row.get::<_, Option<i64>>(base + 14)?.map(to_u64),
        views: row.get::<_, Option<i64>>(base + 15)?.map(to_u64),
        created_at: row.get(base + 16)?,
        md5: row.get(base + 17)?,
        attribution,
        tones,
        download_availability: None,
        tags: Vec::new(),
    })
}
