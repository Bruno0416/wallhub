//! Key/value preferences: app-wide and per provider. Absent or unparsable values fall back to
//! defaults, so a newer database never breaks an older build.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::wallpapers::{ensure_provider, rating_from_code, rating_to_code};
use crate::domain::error::CoreResult;
use crate::domain::model::{
    ContentRating, DefaultOrientation, DuplicatePolicy, GridDensity, Preferences, ProviderSettings,
    ThemePreference,
};

pub const KEY_THEME: &str = "theme";
pub const KEY_LOCALE: &str = "locale";
pub const KEY_DENSITY: &str = "density";
pub const KEY_HISTORY: &str = "search_history_enabled";
pub const KEY_DUPLICATES: &str = "duplicate_policy";
pub const KEY_DYNAMIC_COLOR: &str = "dynamic_color";
pub const KEY_AMOLED: &str = "amoled";
pub const KEY_ENABLED_RATINGS: &str = "enabled_ratings";
pub const KEY_DEFAULT_ORIENTATION: &str = "default_orientation";
pub const KEY_DOWNLOAD_EXPLAINED: &str = "download_explained";
pub const KEY_ACTIVE_PROVIDER: &str = "active_provider";
pub const KEY_HIDDEN_TAGS_ENABLED: &str = "hidden_tags_enabled";

fn orientation_code(o: DefaultOrientation) -> &'static str {
    match o {
        DefaultOrientation::Portrait => "portrait",
        DefaultOrientation::Landscape => "landscape",
        DefaultOrientation::Square => "square",
        DefaultOrientation::Any => "any",
        DefaultOrientation::FitScreen => "fit_screen",
    }
}

fn orientation_from_code(code: &str) -> Option<DefaultOrientation> {
    Some(match code {
        "portrait" => DefaultOrientation::Portrait,
        "landscape" => DefaultOrientation::Landscape,
        "square" => DefaultOrientation::Square,
        "any" => DefaultOrientation::Any,
        "fit_screen" => DefaultOrientation::FitScreen,
        _ => return None,
    })
}

fn set_app(conn: &Connection, key: &str, value: &str, now_ms: i64) -> CoreResult<()> {
    conn.execute(
        "INSERT INTO app_preferences (key, value, updated_at) VALUES (?1, ?2, ?3)
         ON CONFLICT (key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at",
        params![key, value, now_ms],
    )?;
    Ok(())
}

/// Whether search history recording is enabled (default true).
pub fn history_enabled(conn: &Connection) -> CoreResult<bool> {
    Ok(load(conn)?.search_history_enabled)
}

pub fn load(conn: &Connection) -> CoreResult<Preferences> {
    let mut stmt = conn.prepare_cached("SELECT key, value FROM app_preferences")?;
    let map: HashMap<String, String> = stmt
        .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
        .collect::<Result<_, _>>()?;
    let d = Preferences::default();
    Ok(Preferences {
        theme: match map.get(KEY_THEME).map(String::as_str) {
            Some("light") => ThemePreference::Light,
            Some("dark") => ThemePreference::Dark,
            Some("system") => ThemePreference::System,
            _ => d.theme,
        },
        locale: map.get(KEY_LOCALE).filter(|v| !v.is_empty()).cloned(),
        density: match map.get(KEY_DENSITY).map(String::as_str) {
            Some("compact") => GridDensity::Compact,
            Some("comfortable") => GridDensity::Comfortable,
            Some("large") => GridDensity::Large,
            _ => d.density,
        },
        search_history_enabled: match map.get(KEY_HISTORY).map(String::as_str) {
            Some("1") => true,
            Some("0") => false,
            _ => d.search_history_enabled,
        },
        duplicate_policy: match map.get(KEY_DUPLICATES).map(String::as_str) {
            Some("skip") => DuplicatePolicy::Skip,
            Some("keep_both") => DuplicatePolicy::KeepBoth,
            _ => d.duplicate_policy,
        },
        dynamic_color: match map.get(KEY_DYNAMIC_COLOR).map(String::as_str) {
            Some("1") => true,
            Some("0") => false,
            _ => d.dynamic_color,
        },
        amoled: match map.get(KEY_AMOLED).map(String::as_str) {
            Some("1") => true,
            Some("0") => false,
            _ => d.amoled,
        },
        default_orientation: map
            .get(KEY_DEFAULT_ORIENTATION)
            .and_then(|v| orientation_from_code(v))
            .unwrap_or(d.default_orientation),
        download_explained: match map.get(KEY_DOWNLOAD_EXPLAINED).map(String::as_str) {
            Some("1") => true,
            Some("0") => false,
            _ => d.download_explained,
        },
        active_provider: map
            .get(KEY_ACTIVE_PROVIDER)
            .filter(|v| is_provider_id(v))
            .cloned(),
        hidden_tags_enabled: match map.get(KEY_HIDDEN_TAGS_ENABLED).map(String::as_str) {
            Some("1") => true,
            Some("0") => false,
            _ => d.hidden_tags_enabled,
        },
    })
}

pub fn save(conn: &Connection, p: &Preferences, now_ms: i64) -> CoreResult<()> {
    set_app(
        conn,
        KEY_THEME,
        match p.theme {
            ThemePreference::System => "system",
            ThemePreference::Light => "light",
            ThemePreference::Dark => "dark",
        },
        now_ms,
    )?;
    match p.locale.as_deref().map(str::trim).filter(|l| !l.is_empty()) {
        Some(l) => set_app(conn, KEY_LOCALE, l, now_ms)?,
        None => {
            conn.execute(
                "DELETE FROM app_preferences WHERE key = ?1",
                params![KEY_LOCALE],
            )?;
        }
    }
    set_app(
        conn,
        KEY_DENSITY,
        match p.density {
            GridDensity::Compact => "compact",
            GridDensity::Comfortable => "comfortable",
            GridDensity::Large => "large",
        },
        now_ms,
    )?;
    set_app(
        conn,
        KEY_HISTORY,
        if p.search_history_enabled { "1" } else { "0" },
        now_ms,
    )?;
    set_app(
        conn,
        KEY_DUPLICATES,
        match p.duplicate_policy {
            DuplicatePolicy::Skip => "skip",
            DuplicatePolicy::KeepBoth => "keep_both",
        },
        now_ms,
    )?;
    set_app(
        conn,
        KEY_DYNAMIC_COLOR,
        if p.dynamic_color { "1" } else { "0" },
        now_ms,
    )?;
    set_app(conn, KEY_AMOLED, if p.amoled { "1" } else { "0" }, now_ms)?;
    set_app(
        conn,
        KEY_DEFAULT_ORIENTATION,
        orientation_code(p.default_orientation),
        now_ms,
    )?;
    set_app(
        conn,
        KEY_DOWNLOAD_EXPLAINED,
        if p.download_explained { "1" } else { "0" },
        now_ms,
    )?;
    set_app(
        conn,
        KEY_HIDDEN_TAGS_ENABLED,
        if p.hidden_tags_enabled { "1" } else { "0" },
        now_ms,
    )?;
    match p.active_provider.as_deref().filter(|v| is_provider_id(v)) {
        Some(id) => set_app(conn, KEY_ACTIVE_PROVIDER, id, now_ms),
        None => {
            conn.execute(
                "DELETE FROM app_preferences WHERE key = ?1",
                params![KEY_ACTIVE_PROVIDER],
            )?;
            Ok(())
        }
    }
}

/// Provider ids are lowercase kebab (`wallhaven`, `alpha-coders`), at most 40 characters.
fn is_provider_id(v: &str) -> bool {
    !v.is_empty()
        && v.len() <= 40
        && v.bytes()
            .all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
}

fn normalize_ratings(mut r: Vec<ContentRating>) -> Vec<ContentRating> {
    r.push(ContentRating::Safe);
    r.sort();
    r.dedup();
    r
}

pub fn load_provider(conn: &Connection, provider_id: &str) -> CoreResult<ProviderSettings> {
    let value: Option<String> = conn
        .query_row(
            "SELECT value FROM provider_preferences WHERE provider_id = ?1 AND key = ?2",
            params![provider_id, KEY_ENABLED_RATINGS],
            |r| r.get(0),
        )
        .map(Some)
        .or_else(|e| match e {
            rusqlite::Error::QueryReturnedNoRows => Ok(None),
            other => Err(other),
        })?;
    let ratings = value
        .map(|v| v.split(',').filter_map(rating_from_code).collect())
        .unwrap_or_default();
    Ok(ProviderSettings {
        provider_id: provider_id.to_string(),
        enabled_ratings: normalize_ratings(ratings),
    })
}

pub fn save_provider(conn: &Connection, s: &ProviderSettings, now_ms: i64) -> CoreResult<()> {
    ensure_provider(conn, &s.provider_id, now_ms)?;
    let ratings = normalize_ratings(s.enabled_ratings.clone());
    let value = ratings
        .iter()
        .map(|r| rating_to_code(*r))
        .collect::<Vec<_>>()
        .join(",");
    conn.execute(
        "INSERT INTO provider_preferences (provider_id, key, value, updated_at)
         VALUES (?1, ?2, ?3, ?4)
         ON CONFLICT (provider_id, key) DO UPDATE SET
             value = excluded.value, updated_at = excluded.updated_at",
        params![s.provider_id, KEY_ENABLED_RATINGS, value, now_ms],
    )?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::data::storage::Storage;

    fn conn() -> Storage {
        Storage::open_in_memory().unwrap()
    }

    #[tokio::test]
    async fn default_orientation_round_trips_every_variant() {
        let s = conn();
        for o in [
            DefaultOrientation::Portrait,
            DefaultOrientation::Landscape,
            DefaultOrientation::Square,
            DefaultOrientation::Any,
            DefaultOrientation::FitScreen,
        ] {
            let got = s
                .call(move |c| {
                    let p = Preferences {
                        default_orientation: o,
                        ..Preferences::default()
                    };
                    save(c, &p, 1)?;
                    Ok(load(c)?.default_orientation)
                })
                .await
                .unwrap();
            assert_eq!(got, o);
        }
    }

    #[tokio::test]
    async fn unknown_stored_orientation_falls_back_to_portrait() {
        let s = conn();
        let got = s
            .call(|c| {
                set_app(c, KEY_DEFAULT_ORIENTATION, "diagonal", 1)?;
                Ok(load(c)?.default_orientation)
            })
            .await
            .unwrap();
        assert_eq!(got, DefaultOrientation::Portrait);
    }

    #[tokio::test]
    async fn download_explained_round_trips_and_defaults_false() {
        let s = conn();
        let (default, after, garbage) = s
            .call(|c| {
                let default = load(c)?.download_explained;
                let p = Preferences {
                    download_explained: true,
                    ..Preferences::default()
                };
                save(c, &p, 1)?;
                let after = load(c)?.download_explained;
                set_app(c, KEY_DOWNLOAD_EXPLAINED, "maybe", 2)?;
                Ok((default, after, load(c)?.download_explained))
            })
            .await
            .unwrap();
        assert!(!default);
        assert!(after);
        assert!(!garbage);
    }
}
