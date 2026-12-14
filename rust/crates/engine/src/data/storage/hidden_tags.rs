//! Hidden tags (schema v6): tags the user does not want in remote results. Names are validated
//! and normalised by `domain::tags`; uniqueness is per scope (global or one provider).

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::is_unique_violation;
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ErrorKind, HiddenTag, HiddenTagDraft};
use crate::domain::tags::{self, MAX_HIDDEN_TAGS};

const COLUMNS: &str = "id, name, normalized, provider_id, tag_id, enabled, created_at";

fn from_row(r: &Row<'_>) -> rusqlite::Result<HiddenTag> {
    Ok(HiddenTag {
        id: r.get(0)?,
        name: r.get(1)?,
        normalized: r.get(2)?,
        provider_id: r.get(3)?,
        tag_id: r.get(4)?,
        enabled: r.get::<_, i64>(5)? != 0,
        created_at: r.get(6)?,
    })
}

fn conflict(e: rusqlite::Error) -> CoreError {
    if is_unique_violation(&e) {
        CoreError::new(ErrorKind::AlreadyExists, "tag already hidden")
    } else {
        e.into()
    }
}

/// Validates the optional scope and tag id of a draft (ids are short, printable, no spaces).
fn clean_optional(v: Option<&str>, what: &str) -> CoreResult<Option<String>> {
    let Some(v) = v.map(str::trim).filter(|v| !v.is_empty()) else {
        return Ok(None);
    };
    if v.len() > 64 || v.chars().any(|c| c.is_control() || c.is_whitespace()) {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            format!("invalid {what}"),
        ));
    }
    Ok(Some(v.to_string()))
}

struct Clean {
    name: String,
    normalized: String,
    provider_id: Option<String>,
    tag_id: Option<String>,
}

fn clean(draft: &HiddenTagDraft) -> CoreResult<Clean> {
    let (name, normalized) = tags::validate(&draft.name)?;
    let provider_id = clean_optional(draft.provider_id.as_deref(), "provider")?;
    // A tag id only means something within its provider.
    let tag_id = match provider_id {
        Some(_) => clean_optional(draft.tag_id.as_deref(), "tag id")?,
        None => None,
    };
    Ok(Clean {
        name,
        normalized,
        provider_id,
        tag_id,
    })
}

/// Errors: `InvalidInput` (name, scope, id, or the list is full), `AlreadyExists` (same tag in the
/// same scope).
pub fn create(conn: &Connection, draft: &HiddenTagDraft, now_ms: i64) -> CoreResult<HiddenTag> {
    let c = clean(draft)?;
    let count: i64 = conn.query_row("SELECT count(*) FROM hidden_tags", [], |r| r.get(0))?;
    if count as usize >= MAX_HIDDEN_TAGS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "too many hidden tags",
        ));
    }
    conn.execute(
        "INSERT INTO hidden_tags (name, normalized, provider_id, tag_id, enabled, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)",
        params![
            c.name,
            c.normalized,
            c.provider_id,
            c.tag_id,
            i64::from(draft.enabled),
            now_ms
        ],
    )
    .map_err(conflict)?;
    get(conn, conn.last_insert_rowid())?.ok_or_else(|| CoreError::database("hidden tag vanished"))
}

/// Replaces name, scope, tag id and enabled flag. Errors: as [`create`], plus `NotFound`.
pub fn update(
    conn: &Connection,
    id: i64,
    draft: &HiddenTagDraft,
    now_ms: i64,
) -> CoreResult<HiddenTag> {
    let c = clean(draft)?;
    let n = conn
        .execute(
            "UPDATE hidden_tags SET name = ?2, normalized = ?3, provider_id = ?4, tag_id = ?5,
                 enabled = ?6, updated_at = ?7
             WHERE id = ?1",
            params![
                id,
                c.name,
                c.normalized,
                c.provider_id,
                c.tag_id,
                i64::from(draft.enabled),
                now_ms
            ],
        )
        .map_err(conflict)?;
    if n == 0 {
        return Err(CoreError::new(ErrorKind::NotFound, "hidden tag not found"));
    }
    get(conn, id)?.ok_or_else(|| CoreError::database("hidden tag vanished"))
}

pub fn get(conn: &Connection, id: i64) -> CoreResult<Option<HiddenTag>> {
    Ok(conn
        .query_row(
            &format!("SELECT {COLUMNS} FROM hidden_tags WHERE id = ?1"),
            params![id],
            from_row,
        )
        .optional()?)
}

/// Every hidden tag, oldest first (the order the user added them).
pub fn list(conn: &Connection) -> CoreResult<Vec<HiddenTag>> {
    let mut stmt = conn.prepare_cached(&format!(
        "SELECT {COLUMNS} FROM hidden_tags ORDER BY created_at, id"
    ))?;
    let rows = stmt.query_map([], from_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Removes one entry and returns it (so the app can offer undo). Errors: `NotFound`.
pub fn delete(conn: &Connection, id: i64) -> CoreResult<HiddenTag> {
    let removed = get(conn, id)?
        .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "hidden tag not found"))?;
    conn.execute("DELETE FROM hidden_tags WHERE id = ?1", params![id])?;
    Ok(removed)
}

/// Removes every entry; returns how many there were.
pub fn clear(conn: &Connection) -> CoreResult<u32> {
    Ok(conn.execute("DELETE FROM hidden_tags", [])? as u32)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::data::storage::migrations;

    fn db() -> Connection {
        let mut c = Connection::open_in_memory().unwrap();
        migrations::run(&mut c).unwrap();
        c
    }

    fn draft(name: &str, provider: Option<&str>, id: Option<&str>) -> HiddenTagDraft {
        HiddenTagDraft {
            name: name.into(),
            provider_id: provider.map(str::to_string),
            tag_id: id.map(str::to_string),
            enabled: true,
        }
    }

    #[test]
    fn create_normalises_and_rejects_duplicates_per_scope() {
        let c = db();
        let t = create(&c, &draft("  Street   Photo ", None, Some("9")), 1).unwrap();
        assert_eq!(t.name, "Street Photo");
        assert_eq!(t.normalized, "street photo");
        assert_eq!(t.tag_id, None, "a global tag keeps no provider id");
        let e = create(&c, &draft("STREET photo", None, None), 2).unwrap_err();
        assert_eq!(e.kind, ErrorKind::AlreadyExists);
        // The same name scoped to one provider is a different entry.
        let s = create(&c, &draft("street photo", Some("wallhaven"), Some("12")), 3).unwrap();
        assert_eq!(s.tag_id.as_deref(), Some("12"));
        let e = create(&c, &draft("Street Photo", Some("wallhaven"), None), 4).unwrap_err();
        assert_eq!(e.kind, ErrorKind::AlreadyExists);
        assert_eq!(list(&c).unwrap().len(), 2);
    }

    #[test]
    fn update_delete_clear() {
        let c = db();
        let t = create(&c, &draft("model", None, None), 1).unwrap();
        let mut d = draft("Models", Some("alpha-coders"), Some("77"));
        d.enabled = false;
        let u = update(&c, t.id, &d, 2).unwrap();
        assert_eq!(
            (
                u.name.as_str(),
                u.provider_id.as_deref(),
                u.tag_id.as_deref(),
                u.enabled
            ),
            ("Models", Some("alpha-coders"), Some("77"), false)
        );
        assert_eq!(
            update(&c, 999, &d, 3).unwrap_err().kind,
            ErrorKind::NotFound
        );
        let removed = delete(&c, t.id).unwrap();
        assert_eq!(removed.normalized, "models");
        assert_eq!(delete(&c, t.id).unwrap_err().kind, ErrorKind::NotFound);
        create(&c, &draft("a", None, None), 4).unwrap();
        create(&c, &draft("b", None, None), 5).unwrap();
        assert_eq!(clear(&c).unwrap(), 2);
        assert!(list(&c).unwrap().is_empty());
    }

    #[test]
    fn invalid_input_is_refused() {
        let c = db();
        for bad in [
            draft("", None, None),
            draft("a\"b", None, None),
            draft("x", Some("has space"), None),
            draft("x", Some("wallhaven"), Some("1 2")),
        ] {
            assert_eq!(
                create(&c, &bad, 1).unwrap_err().kind,
                ErrorKind::InvalidInput
            );
        }
    }

    #[test]
    fn list_is_bounded() {
        let c = db();
        for i in 0..MAX_HIDDEN_TAGS {
            create(&c, &draft(&format!("t{i}"), None, None), i as i64).unwrap();
        }
        assert_eq!(
            create(&c, &draft("one more", None, None), 0)
                .unwrap_err()
                .kind,
            ErrorKind::InvalidInput
        );
    }
}
