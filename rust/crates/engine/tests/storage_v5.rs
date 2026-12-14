//! Schema v5 (v0.5.0): NASA SVS, Wallpapers.com, ArtPexels and NexWall retired without touching
//! personal data. A v4 library holding favourites, a mixed folder, download records, search history,
//! a saved search and an Explore session of every retired provider upgrades with every row intact,
//! no orphan, and the four provider rows flagged `retired`.

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, downloads, migrations};
use engine::domain::model::*;

const RETIRED: [&str; 4] = ["nasa-svs", "wallpapers-com", "artpexels", "nexwall"];

/// A v4 database written with the v0.4.0 schema only (migrations 1..=4).
fn v4_database(path: &std::path::Path) {
    let c = rusqlite::Connection::open(path).unwrap();
    c.pragma_update(None, "foreign_keys", "ON").unwrap();
    for m in &migrations::MIGRATIONS[..4] {
        c.execute_batch(m).unwrap();
    }
    c.pragma_update(None, "user_version", 4).unwrap();
    c.execute_batch(
        r#"INSERT INTO providers (id, first_used_at, last_used_at) VALUES
               ('nasa-svs', 1, 1), ('wallpapers-com', 1, 1), ('artpexels', 1, 1),
               ('nexwall', 1, 1), ('wallhaven', 1, 1);
           INSERT INTO wallpapers (id, provider_id, external_id, page_url, thumb_url,
               preview_url, original_url, width, height, first_seen_at, last_seen_at,
               attribution_json, tones_json)
           VALUES
             (1, 'nasa-svs', '14146', 'https://svs.gsfc.nasa.gov/14146',
              'https://svs.gsfc.nasa.gov/vis/a010000/a014100/a014146/thumb.jpg',
              'https://svs.gsfc.nasa.gov/vis/a010000/a014100/a014146/preview.jpg',
              'https://svs.gsfc.nasa.gov/vis/a010000/a014100/a014146/full.jpg', 1080, 2340, 2, 2,
              '{"title":"Black hole","description":null,"author":null,
                "credit":"NASA Goddard","license":{"kind":"PublicDomain","name":"",
                "url":null},"modifications":"Resized to 2048 px high by NASA SVS"}',
              '["Dark","Amoled"]'),
             (2, 'wallpapers-com', 'sunset-hd', 'https://wallpapers.com/wallpapers/sunset-hd',
              'https://wallpapers.com/images/thumbnail/sunset-hd.jpg',
              'https://wallpapers.com/images/high/sunset-hd.jpg',
              'https://wallpapers.com/images/high/sunset-hd.jpg', 0, 0, 3, 3,
              '{"title":"Sunset","description":null,"author":null,"credit":"Wallpapers.com",
                "license":{"kind":"Unknown","name":"","url":null},"modifications":null,
                "credit_url":"https://wallpapers.com"}',
              NULL),
             (3, 'artpexels', '77', 'https://artpexels.com/wallpaper/77',
              'https://artpexels.com/thumbnails/77.webp', 'https://artpexels.com/uploads/77.webp',
              'https://artpexels.com/uploads/77.webp', 1440, 3200, 4, 4, NULL, NULL),
             (4, 'nexwall', 'nx-9', 'https://nexwall.kodnextech.com/wallpaper/nx-9',
              'https://img.kodnextech.com/thumbnails/nx-9.jpg',
              'https://img.kodnextech.com/wallpapers/nx-9.jpg',
              'https://img.kodnextech.com/wallpapers/nx-9.jpg', 1080, 1920, 5, 5,
              '{"title":"Neon","description":null,"author":"Kai","credit":null,
                "license":{"kind":"ProviderTerms","name":"NexWall Commercial Developer License",
                "url":null},"modifications":null}',
              NULL),
             (5, 'wallhaven', 'w1', 'p', 't', 'v', 'o', 1920, 1080, 6, 6, NULL, NULL);
           INSERT INTO favorites (wallpaper_id, added_at) VALUES
               (1, 10), (2, 11), (3, 12), (4, 13), (5, 14);
           INSERT INTO folders (id, name, created_at, updated_at) VALUES (1, 'Mixed', 20, 20);
           INSERT INTO folder_items (folder_id, wallpaper_id, position, added_at) VALUES
               (1, 1, 0, 21), (1, 2, 1, 22), (1, 3, 2, 23), (1, 4, 3, 24), (1, 5, 4, 25);
           INSERT INTO downloads (wallpaper_id, status, display_name, created_at, updated_at)
               VALUES (1, 'succeeded', 'nasa-14146.jpg', 30, 30),
                      (2, 'failed', 'wallpapers-com-sunset.jpg', 31, 31),
                      (3, 'succeeded', 'artpexels-77.webp', 32, 32),
                      (4, 'cancelled', 'nexwall-nx-9.jpg', 33, 33);
           INSERT INTO search_history (provider_id, query_key, label, first_used_at,
               last_used_at) VALUES
               ('nasa-svs', 'q:black hole', 'black hole', 40, 40),
               ('wallpapers-com', 'q:sunset', 'sunset', 41, 41),
               ('artpexels', 'q:anime', 'anime', 42, 42),
               ('nexwall', 'q:neon', 'neon', 43, 43);
           INSERT INTO saved_searches (provider_id, name, query_json, created_at) VALUES
               ('nexwall', 'Oldest neon', '{"text":"neon","sort":"Oldest","tones":["Dark"],
                 "collection":"cyberpunk","required_tags":[],"excluded_tags":[],"uploader":null,"tag_id":null,"similar_to":null,"file_type":null,"categories":[],"ratings":[],"order":"Descending","time_range":null,"seed":null,"min_resolution":null,"exact_resolutions":[],"ratios":[],"orientation":"Any","color":null,"fit":null}', 50);
           INSERT INTO provider_sessions (provider_id, query_json, anchor_external_id,
               updated_at) VALUES
               ('nasa-svs', '{"text":"","sort":"DateAdded","collection":"black-holes",
                 "tones":["Amoled"],"required_tags":[],"excluded_tags":[],"uploader":null,"tag_id":null,"similar_to":null,"file_type":null,"categories":[],"ratings":[],"order":"Descending","time_range":null,"seed":null,"min_resolution":null,"exact_resolutions":[],"ratios":[],"orientation":"Any","color":null,"fit":null}',
                '14146', 51);"#,
    )
    .unwrap();
}

fn count(s: &rusqlite::Connection, sql: &str) -> i64 {
    s.query_row(sql, [], |r| r.get(0)).unwrap()
}

#[tokio::test]
async fn retired_providers_library_survives_the_v5_upgrade() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v4.db");
    v4_database(&path);

    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let lib = LibraryService::new(s.clone());

    // Favourites: every one, with its snapshot.
    let favs = lib
        .favorites(LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    let mut fav_providers: Vec<_> = favs
        .iter()
        .map(|f| f.summary.key.provider_id.clone())
        .collect();
    fav_providers.sort();
    assert_eq!(
        fav_providers,
        [
            "artpexels",
            "nasa-svs",
            "nexwall",
            "wallhaven",
            "wallpapers-com"
        ]
    );
    let nasa = favs
        .iter()
        .find(|f| f.summary.key.provider_id == "nasa-svs")
        .unwrap();
    assert_eq!(nasa.summary.tones, vec![ToneClass::Dark, ToneClass::Amoled]);
    assert_eq!(
        nasa.summary
            .attribution
            .as_ref()
            .and_then(|a| a.modifications.as_deref()),
        Some("Resized to 2048 px high by NASA SVS")
    );
    let wc = favs
        .iter()
        .find(|f| f.summary.key.provider_id == "wallpapers-com")
        .unwrap();
    assert_eq!((wc.summary.width, wc.summary.height), (0, 0));
    assert_eq!(
        wc.summary
            .attribution
            .as_ref()
            .and_then(|a| a.credit_url.as_deref()),
        Some("https://wallpapers.com")
    );
    let nx = favs
        .iter()
        .find(|f| f.summary.key.provider_id == "nexwall")
        .unwrap();
    assert_eq!(
        nx.summary.attribution.as_ref().map(|a| a.license.kind),
        Some(LicenseKind::ProviderTerms)
    );

    // A saved item of a retired provider still opens from its snapshot.
    let detail = lib
        .saved_detail(WallpaperKey {
            provider_id: "artpexels".into(),
            external_id: "77".into(),
        })
        .await
        .unwrap();
    assert_eq!(
        detail.summary.original_url,
        "https://artpexels.com/uploads/77.webp"
    );

    // Mixed folder: all five items.
    let folders = lib.folders().await.unwrap();
    assert_eq!(folders.len(), 1);
    assert_eq!(folders[0].item_count, 5);
    let items = lib
        .folder_items(folders[0].id, LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(items.len(), 5);

    // Download records and search history of every retired provider.
    let dl = s.call(|c| downloads::list(c)).await.unwrap();
    assert_eq!(dl.len(), 4);
    let mut dl_providers: Vec<_> = dl
        .iter()
        .map(|d| d.summary.key.provider_id.clone())
        .collect();
    dl_providers.sort();
    assert_eq!(
        dl_providers,
        ["artpexels", "nasa-svs", "nexwall", "wallpapers-com"]
    );
    for id in RETIRED {
        assert_eq!(lib.history(id.into(), 10).await.unwrap().len(), 1, "{id}");
    }

    // Saved search and session written with retired fields still read back.
    let saved = lib.saved_searches("nexwall".into()).await.unwrap();
    assert_eq!(saved.len(), 1);
    assert_eq!(saved[0].query.text, "neon");
    assert_eq!(saved[0].query.sort, SortKey::Oldest);
    let session = lib.provider_session("nasa-svs".into()).await.unwrap();
    assert_eq!(
        session.and_then(|s| s.anchor_external_id).as_deref(),
        Some("14146")
    );

    // Rows, flags, orphans and integrity.
    let (counts, flags, wallhaven, orphans, integrity) = s
        .call(|c| {
            let counts = [
                count(c, "SELECT count(*) FROM wallpapers"),
                count(c, "SELECT count(*) FROM favorites"),
                count(c, "SELECT count(*) FROM folder_items"),
                count(c, "SELECT count(*) FROM downloads"),
                count(c, "SELECT count(*) FROM search_history"),
                count(c, "SELECT count(*) FROM saved_searches"),
                count(c, "SELECT count(*) FROM provider_sessions"),
            ];
            let mut stmt = c.prepare(
                "SELECT id, status, enabled FROM providers
                 WHERE id IN ('nasa-svs', 'wallpapers-com', 'artpexels', 'nexwall') ORDER BY id",
            )?;
            let flags: Vec<(String, String, i64)> = stmt
                .query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?
                .collect::<Result<_, _>>()?;
            let wh: (String, i64) = c.query_row(
                "SELECT status, enabled FROM providers WHERE id = 'wallhaven'",
                [],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )?;
            let orphans = count(c, "SELECT count(*) FROM pragma_foreign_key_check");
            let integrity: String = c.query_row("PRAGMA integrity_check", [], |r| r.get(0))?;
            Ok((counts, flags, wh, orphans, integrity))
        })
        .await
        .unwrap();
    assert_eq!(counts, [5, 5, 5, 4, 4, 1, 1], "no personal row removed");
    assert_eq!(flags.len(), 4);
    for (id, status, enabled) in &flags {
        assert!(RETIRED.contains(&id.as_str()));
        assert_eq!((status.as_str(), *enabled), ("retired", 0), "{id}");
    }
    assert_eq!(wallhaven, ("active".to_string(), 1));
    assert_eq!(orphans, 0);
    assert_eq!(integrity, "ok");
}

#[tokio::test]
async fn upgrade_without_retired_provider_rows_is_a_no_op() {
    let s = Storage::open_in_memory().unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let n: i64 = s
        .call(|c| Ok(c.query_row("SELECT count(*) FROM providers", [], |r| r.get(0))?))
        .await
        .unwrap();
    assert_eq!(n, 0);
}
