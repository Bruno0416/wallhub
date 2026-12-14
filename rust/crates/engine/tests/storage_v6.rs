//! Schema v6 (v0.7.0): hidden tags. A v5 library upgrades with every personal row intact and an
//! empty hidden-tag list; preferences written before v0.7.0 read the master switch as on.

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, migrations};
use engine::domain::model::*;

/// A v5 database written with the v0.5.0/v0.6.0 schema only (migrations 1..=5).
fn v5_database(path: &std::path::Path) {
    let c = rusqlite::Connection::open(path).unwrap();
    c.pragma_update(None, "foreign_keys", "ON").unwrap();
    for m in &migrations::MIGRATIONS[..5] {
        c.execute_batch(m).unwrap();
    }
    c.pragma_update(None, "user_version", 5).unwrap();
    c.execute_batch(
        r#"INSERT INTO providers (id, first_used_at, last_used_at) VALUES ('wallhaven', 1, 1);
           INSERT INTO wallpapers (id, provider_id, external_id, page_url, thumb_url,
               preview_url, original_url, width, height, first_seen_at, last_seen_at)
           VALUES (1, 'wallhaven', 'w1', 'p', 't', 'v', 'o', 1080, 1920, 1, 1);
           INSERT INTO favorites (wallpaper_id, added_at) VALUES (1, 10);
           INSERT INTO folders (id, name, created_at, updated_at) VALUES (1, 'Mine', 1, 1);
           INSERT INTO folder_items (folder_id, wallpaper_id, position, added_at) VALUES (1, 1, 0, 2);
           INSERT INTO app_preferences (key, value, updated_at) VALUES ('theme', 'dark', 1);
           INSERT INTO saved_searches (provider_id, name, query_json, created_at) VALUES
             ('wallhaven', 'Old', '{"text":"sea","required_tags":[],"excluded_tags":["people"],"uploader":null,"tag_id":null,"similar_to":null,"file_type":null,"categories":[],"ratings":[],"sort":"DateAdded","order":"Descending","time_range":null,"seed":null,"min_resolution":null,"exact_resolutions":[],"ratios":[],"orientation":"Any","color":null,"fit":null}', 3);"#,
    )
    .unwrap();
}

#[tokio::test]
async fn v5_library_upgrades_with_data_intact_and_no_hidden_tags() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("db.sqlite");
    v5_database(&path);
    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let lib = LibraryService::new(s);
    assert_eq!(lib.favorite_keys().await.unwrap().len(), 1);
    let folders = lib.folders().await.unwrap();
    assert_eq!((folders.len(), folders[0].item_count), (1, 1));
    let searches = lib.saved_searches("wallhaven".into()).await.unwrap();
    assert_eq!(searches[0].query.excluded_tags, ["people"]);
    assert!(lib.hidden_tags().await.unwrap().is_empty());
    let prefs = lib.preferences().await.unwrap();
    assert_eq!(prefs.theme, ThemePreference::Dark);
    assert!(prefs.hidden_tags_enabled, "absent key reads as on");
}

#[tokio::test]
async fn hidden_tags_and_switch_persist_across_reopen() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("db.sqlite");
    {
        let lib = LibraryService::new(Storage::open(&path).unwrap());
        lib.add_hidden_tag(HiddenTagDraft {
            name: "Photo Shoot".into(),
            provider_id: None,
            tag_id: None,
            enabled: true,
        })
        .await
        .unwrap();
        lib.add_hidden_tag(HiddenTagDraft {
            name: "model".into(),
            provider_id: Some("alpha-coders".into()),
            tag_id: Some("123".into()),
            enabled: true,
        })
        .await
        .unwrap();
        let mut p = lib.preferences().await.unwrap();
        p.hidden_tags_enabled = false;
        lib.set_preferences(p).await.unwrap();
    }
    let lib = LibraryService::new(Storage::open(&path).unwrap());
    let tags = lib.hidden_tags().await.unwrap();
    assert_eq!(
        tags.iter()
            .map(|t| t.normalized.as_str())
            .collect::<Vec<_>>(),
        ["photo shoot", "model"]
    );
    assert!(!lib.preferences().await.unwrap().hidden_tags_enabled);
    // Switched off: no feed receives exclusions.
    assert!(
        lib.exclusions_for("alpha-coders".into())
            .await
            .unwrap()
            .is_empty()
    );
    let mut p = lib.preferences().await.unwrap();
    p.hidden_tags_enabled = true;
    lib.set_preferences(p).await.unwrap();
    assert_eq!(
        lib.exclusions_for("alpha-coders".into())
            .await
            .unwrap()
            .len(),
        2
    );
    assert_eq!(
        lib.exclusions_for("wallhaven".into()).await.unwrap().len(),
        1
    );
}
