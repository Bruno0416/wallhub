//! Schema v3: attribution and tones in wallpaper snapshots, saved palettes, v2 data kept.

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, downloads, migrations, saved_palettes, wallpapers};
use engine::domain::model::*;

fn attribution() -> Attribution {
    Attribution {
        title: Some("Aurora Borealis".into()),
        description: Some("Over the lake".into()),
        author: Some("Joshua Strang".into()),
        credit: Some("US Air Force, Joshua Strang".into()),
        license: LicenseInfo {
            kind: LicenseKind::PublicDomain,
            name: "Public Domain".into(),
            url: None,
        },
        modifications: Some("Resized by CalyxOS for its wallpaper gallery".into()),
        credit_url: None,
    }
}

fn summary(id: &str, with_attribution: bool) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "calyxos".into(),
            external_id: id.into(),
        },
        width: 1152,
        height: 2048,
        file_size: Some(1000),
        mime: Some("image/jpeg".into()),
        category: None,
        rating: ContentRating::Safe,
        thumb_url: format!("https://calyxos.gitlab.io/wallpapers/thumbs/{id}.jpg"),
        preview_url: format!("https://calyxos.gitlab.io/wallpapers/wallpapers/{id}.jpg"),
        original_url: format!("https://calyxos.gitlab.io/wallpapers/wallpapers/{id}.jpg"),
        page_url: "https://calyxos.gitlab.io/wallpapers/".into(),
        source_url: None,
        colors: vec![0x102030],
        favorites: None,
        views: None,
        created_at: None,
        md5: None,
        attribution: with_attribution.then(attribution),
        tones: if with_attribution {
            vec![ToneClass::Dark, ToneClass::Cool]
        } else {
            Vec::new()
        },
        download_availability: None,
        tags: Vec::new(),
    }
}

#[tokio::test]
async fn v2_database_migrates_keeping_favourites_folders_and_downloads() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v2.db");
    {
        let c = rusqlite::Connection::open(&path).unwrap();
        c.pragma_update(None, "foreign_keys", "ON").unwrap();
        c.execute_batch(migrations::MIGRATIONS[0]).unwrap();
        c.execute_batch(migrations::MIGRATIONS[1]).unwrap();
        c.pragma_update(None, "user_version", 2).unwrap();
        c.execute_batch(
            "INSERT INTO providers (id, first_used_at, last_used_at) VALUES ('wallhaven', 1, 1);
             INSERT INTO wallpapers (provider_id, external_id, page_url, thumb_url, preview_url,
                 original_url, width, height, first_seen_at, last_seen_at, md5)
             VALUES ('wallhaven', 'old', 'p', 't', 'v', 'o', 10, 20, 5, 5,
                 '0123456789abcdef0123456789abcdef');
             INSERT INTO favorites (wallpaper_id, added_at) VALUES (1, 6);
             INSERT INTO folders (name, created_at, updated_at) VALUES ('Keep', 7, 7);
             INSERT INTO folder_items (folder_id, wallpaper_id, position, added_at) VALUES (1, 1, 0, 8);
             INSERT INTO downloads (wallpaper_id, status, display_name, created_at, updated_at)
             VALUES (1, 'succeeded', 'wallhaven-old.jpg', 9, 9);",
        )
        .unwrap();
    }
    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    assert_eq!(migrations::latest_version(), 6);
    let lib = LibraryService::new(s.clone());
    let favs = lib
        .favorites(LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(favs.len(), 1);
    let old = &favs[0].summary;
    assert_eq!((old.width, old.height), (10, 20));
    assert_eq!(old.md5.as_deref(), Some("0123456789abcdef0123456789abcdef"));
    assert_eq!(old.attribution, None);
    assert!(old.tones.is_empty());
    let folders = lib.folders().await.unwrap();
    assert_eq!(folders.len(), 1);
    assert_eq!(
        lib.folder_items(folders[0].id, LibrarySort::NewestFirst, 0, 10)
            .await
            .unwrap()
            .len(),
        1
    );
    let dl = s.call(|c| downloads::list(c)).await.unwrap();
    assert_eq!(dl.len(), 1);
    assert_eq!(dl[0].summary.key.external_id, "old");
    assert!(lib.saved_palettes().await.unwrap().is_empty());
}

#[tokio::test]
async fn attribution_and_tones_round_trip_through_the_library() {
    let s = Storage::open_in_memory().unwrap();
    let lib = LibraryService::new(s.clone());
    let a = summary("aurora", true);
    lib.set_favorite(a.clone(), true).await.unwrap();
    let fav = lib
        .favorites(LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(fav[0].summary, a);

    let folder = lib.create_folder("Night".into()).await.unwrap();
    lib.add_to_folder(folder.id, a.clone()).await.unwrap();
    let items = lib
        .folder_items(folder.id, LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(items[0].summary, a);

    let a2 = a.clone();
    s.call(move |c| {
        let id = wallpapers::upsert(c, &a2, 10)?;
        c.execute(
            "INSERT INTO downloads (wallpaper_id, status, display_name, created_at, updated_at)
             VALUES (?1, 'succeeded', 'calyxos-aurora.jpg', 10, 10)",
            [id],
        )?;
        Ok(())
    })
    .await
    .unwrap();
    let dl = s.call(|c| downloads::list(c)).await.unwrap();
    assert_eq!(dl[0].summary, a);

    // A later snapshot without attribution (e.g. a lighter listing) never erases it.
    let bare = summary("aurora", false);
    lib.set_favorite(bare, true).await.unwrap();
    let fav = lib
        .favorites(LibrarySort::NewestFirst, 0, 10)
        .await
        .unwrap();
    assert_eq!(fav[0].summary.attribution, Some(attribution()));
    assert_eq!(fav[0].summary.tones, vec![ToneClass::Dark, ToneClass::Cool]);
}

#[tokio::test]
async fn saved_palettes_rules() {
    let s = Storage::open_in_memory().unwrap();
    let lib = LibraryService::new(s.clone());
    let a = lib
        .save_palette(None, "  Forest ".into(), vec![0x0B3D0B, 0x6B8E23])
        .await
        .unwrap();
    assert_eq!(a.name, "Forest");
    assert_eq!(a.colors, vec![0x0B3D0B, 0x6B8E23]);
    let one = lib.save_palette(None, "One".into(), vec![0xFFFFFF]).await;
    assert!(one.is_ok(), "a single colour is allowed");
    let max = lib
        .save_palette(None, "x".repeat(80), vec![1, 2, 3, 4, 5])
        .await;
    assert!(max.is_ok(), "80 characters and five colours are allowed");
    // 80 characters, not bytes.
    assert!(
        lib.save_palette(None, "é".repeat(80), vec![1])
            .await
            .is_ok()
    );

    let kind = |r: engine::CoreResult<SavedPalette>| r.unwrap_err().kind;
    assert_eq!(
        kind(lib.save_palette(None, "   ".into(), vec![1]).await),
        ErrorKind::InvalidInput
    );
    assert_eq!(
        kind(lib.save_palette(None, "y".repeat(81), vec![1]).await),
        ErrorKind::InvalidInput
    );
    assert_eq!(
        kind(lib.save_palette(None, "Empty".into(), vec![]).await),
        ErrorKind::InvalidInput
    );
    assert_eq!(
        kind(
            lib.save_palette(None, "Six".into(), vec![1, 2, 3, 4, 5, 6])
                .await
        ),
        ErrorKind::InvalidInput
    );
    assert_eq!(
        kind(
            lib.save_palette(None, "Range".into(), vec![0x0100_0000])
                .await
        ),
        ErrorKind::InvalidInput
    );
    assert_eq!(
        kind(lib.save_palette(None, "FOREST".into(), vec![1]).await),
        ErrorKind::AlreadyExists
    );
    // Renaming onto another palette's name (any case) is refused too; keeping its own is fine.
    assert_eq!(
        kind(lib.save_palette(Some(a.id), "one".into(), vec![1]).await),
        ErrorKind::AlreadyExists
    );
    let kept = lib
        .save_palette(Some(a.id), "forest".into(), vec![0x223344])
        .await
        .unwrap();
    assert_eq!((kept.id, kept.name.as_str()), (a.id, "forest"));
    assert_eq!(kept.created_at, a.created_at);
    assert_eq!(
        kind(lib.save_palette(Some(9999), "Ghost".into(), vec![1]).await),
        ErrorKind::NotFound
    );

    let list = lib.saved_palettes().await.unwrap();
    assert_eq!(list.len(), 4);
    assert!(
        list.windows(2)
            .all(|w| (w[0].created_at, w[0].id) > (w[1].created_at, w[1].id))
    );
    lib.delete_palette(a.id).await.unwrap();
    assert_eq!(
        lib.delete_palette(a.id).await.unwrap_err().kind,
        ErrorKind::NotFound
    );

    // The schema enforces the same bounds when the repository is bypassed.
    let raw = s
        .call(|c| {
            Ok(c.execute(
                "INSERT INTO saved_palettes (name, colors_json, created_at, updated_at)
                 VALUES ('Raw', '[1,2,3,4,5,6]', 1, 1)",
                [],
            )
            .is_err())
        })
        .await
        .unwrap();
    assert!(raw);
    assert!(saved_palettes::validate_name(&"z".repeat(80)).is_ok());
}
