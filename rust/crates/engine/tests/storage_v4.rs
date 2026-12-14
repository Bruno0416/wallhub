//! Schema v4 (v0.4.0): CalyxOS Wallpapers retired without touching personal data. A v3 library
//! holding CalyxOS favourites, a mixed folder, a download record and history upgrades with every
//! row intact, no orphan, and the provider row flagged `retired`.

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, downloads, migrations};
use engine::domain::model::*;

/// A v3 database written with the v0.3.0 schema only (migrations 1..=3).
fn v3_database(path: &std::path::Path) {
    let c = rusqlite::Connection::open(path).unwrap();
    c.pragma_update(None, "foreign_keys", "ON").unwrap();
    for m in &migrations::MIGRATIONS[..3] {
        c.execute_batch(m).unwrap();
    }
    c.pragma_update(None, "user_version", 3).unwrap();
    c.execute_batch(
        r#"INSERT INTO providers (id, first_used_at, last_used_at) VALUES
               ('calyxos', 1, 1), ('wallhaven', 1, 1);
           INSERT INTO wallpapers (provider_id, external_id, page_url, thumb_url, preview_url,
               original_url, width, height, first_seen_at, last_seen_at, attribution_json,
               tones_json)
           VALUES
             ('calyxos', 'aurora', 'https://calyxos.gitlab.io/wallpapers/',
              'https://calyxos.gitlab.io/wallpapers/thumbs/aurora.jpg',
              'https://calyxos.gitlab.io/wallpapers/full/aurora.jpg',
              'https://calyxos.gitlab.io/wallpapers/full/aurora.jpg', 3060, 2048, 2, 2,
              '{"title":"Aurora","description":null,"author":"Jane","credit":null,
                "license":{"kind":"CcBySa","name":"CC BY-SA 3.0",
                "url":"https://creativecommons.org/licenses/by-sa/3.0/"},
                "modifications":"Resized"}',
              '["Dark"]'),
             ('wallhaven', 'w1', 'p', 't', 'v', 'o', 1920, 1080, 3, 3, NULL, NULL);
           INSERT INTO favorites (wallpaper_id, added_at) VALUES (1, 4), (2, 5);
           INSERT INTO folders (name, created_at, updated_at) VALUES ('Mixed', 6, 6);
           INSERT INTO folder_items (folder_id, wallpaper_id, position, added_at)
               VALUES (1, 1, 0, 7), (1, 2, 1, 8);
           INSERT INTO downloads (wallpaper_id, status, display_name, created_at, updated_at)
               VALUES (1, 'succeeded', 'calyxos-aurora.jpg', 9, 9);
           INSERT INTO search_history (provider_id, query_key, label, first_used_at,
               last_used_at) VALUES ('calyxos', 'q:aurora', 'aurora', 10, 10);"#,
    )
    .unwrap();
}

#[tokio::test]
async fn calyxos_library_survives_the_v4_upgrade() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v3.db");
    v3_database(&path);

    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let lib = LibraryService::new(s.clone());

    // Favourites: both, CalyxOS keeps its snapshot, attribution and tones.
    let favs = lib
        .favorites(LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(favs.len(), 2);
    let aurora = favs
        .iter()
        .find(|f| f.summary.key.provider_id == "calyxos")
        .expect("calyxos favourite kept");
    assert_eq!(aurora.summary.key.external_id, "aurora");
    assert_eq!((aurora.summary.width, aurora.summary.height), (3060, 2048));
    let attribution = aurora
        .summary
        .attribution
        .as_ref()
        .expect("attribution kept");
    assert_eq!(attribution.author.as_deref(), Some("Jane"));
    assert_eq!(attribution.license.kind, LicenseKind::CcBySa);
    assert_eq!(
        attribution.credit_url, None,
        "new field defaults on old rows"
    );
    assert_eq!(aurora.summary.tones, vec![ToneClass::Dark]);

    // Mixed folder: both providers.
    let folders = lib.folders().await.unwrap();
    assert_eq!(folders.len(), 1);
    let items = lib
        .folder_items(folders[0].id, LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    let mut providers: Vec<_> = items
        .iter()
        .map(|i| i.summary.key.provider_id.clone())
        .collect();
    providers.sort();
    assert_eq!(providers, ["calyxos", "wallhaven"]);

    // Download history and search history kept.
    let dl = s.call(|c| downloads::list(c)).await.unwrap();
    assert_eq!(dl.len(), 1);
    assert_eq!(dl[0].summary.key.provider_id, "calyxos");
    assert_eq!(dl[0].display_name, "calyxos-aurora.jpg");
    let history = lib.history("calyxos".into(), 10).await.unwrap();
    assert_eq!(history.len(), 1);

    // Provider flagged retired, Wallhaven untouched; no orphans, database intact.
    let (status, enabled, wallhaven): (String, i64, String) = s
        .call(|c| {
            let calyx = c.query_row(
                "SELECT status, enabled FROM providers WHERE id = 'calyxos'",
                [],
                |r| Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?)),
            )?;
            let wh: String = c.query_row(
                "SELECT status FROM providers WHERE id = 'wallhaven'",
                [],
                |r| r.get(0),
            )?;
            Ok((calyx.0, calyx.1, wh))
        })
        .await
        .unwrap();
    assert_eq!((status.as_str(), enabled), ("retired", 0));
    assert_eq!(wallhaven, "active");
    let (orphans, integrity): (i64, String) = s
        .call(|c| {
            let orphans: i64 =
                c.query_row("SELECT count(*) FROM pragma_foreign_key_check", [], |r| {
                    r.get(0)
                })?;
            let integrity: String = c.query_row("PRAGMA integrity_check", [], |r| r.get(0))?;
            Ok((orphans, integrity))
        })
        .await
        .unwrap();
    assert_eq!(orphans, 0);
    assert_eq!(integrity, "ok");
}

#[tokio::test]
async fn upgrade_without_calyxos_rows_is_a_no_op() {
    let s = Storage::open_in_memory().unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let n: i64 = s
        .call(|c| Ok(c.query_row("SELECT count(*) FROM providers", [], |r| r.get(0))?))
        .await
        .unwrap();
    assert_eq!(n, 0);
}
