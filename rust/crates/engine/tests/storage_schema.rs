use engine::data::storage::{Storage, migrations, wallpapers};
use engine::domain::error::CoreResult;
use engine::domain::model::{
    ContentRating, ErrorKind, WallpaperCategory, WallpaperKey, WallpaperSummary,
};

pub fn summary(id: &str) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: id.into(),
        },
        width: 1920,
        height: 1080,
        file_size: Some(12345),
        mime: Some("image/jpeg".into()),
        category: Some(WallpaperCategory::Anime),
        rating: ContentRating::Sketchy,
        thumb_url: format!("https://t.example/{id}.jpg"),
        preview_url: format!("https://p.example/{id}.jpg"),
        original_url: format!("https://o.example/{id}.jpg"),
        page_url: format!("https://w.example/{id}"),
        source_url: Some("https://src.example/x".into()),
        colors: vec![0x112233, 0xaabbcc],
        favorites: Some(7),
        views: Some(99),
        created_at: Some(1_700_000_000_000),
        md5: None,
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

#[test]
fn migrates_empty_database_to_latest() {
    let s = Storage::open_in_memory().unwrap();
    assert_eq!(s.schema_version().unwrap(), migrations::latest_version());
    assert_eq!(s.schema_version().unwrap(), 6);
}

#[tokio::test]
async fn reopen_is_idempotent_and_keeps_data() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("w.db");
    {
        let s = Storage::open(&path).unwrap();
        s.call(|c| wallpapers::upsert(c, &summary("a"), 10))
            .await
            .unwrap();
        let mode: String = s
            .call(|c| Ok(c.query_row("PRAGMA journal_mode", [], |r| r.get(0))?))
            .await
            .unwrap();
        assert_eq!(mode, "wal");
    }
    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let got = s
        .call(|c| wallpapers::get_by_key(c, &summary("a").key))
        .await
        .unwrap();
    assert!(got.is_some());
}

#[test]
fn newer_database_is_refused_untouched() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("w.db");
    {
        let c = rusqlite::Connection::open(&path).unwrap();
        c.pragma_update(None, "user_version", 99).unwrap();
    }
    let err = Storage::open(&path).err().expect("must refuse");
    assert_eq!(err.kind, ErrorKind::DatabaseFailure);
    let c = rusqlite::Connection::open(&path).unwrap();
    let v: i64 = c
        .query_row("PRAGMA user_version", [], |r| r.get(0))
        .unwrap();
    assert_eq!(v, 99);
}

#[tokio::test]
async fn integrity_and_foreign_keys_hold() {
    let s = Storage::open_in_memory().unwrap();
    s.call(|c| {
        let ic: String = c.query_row("PRAGMA integrity_check", [], |r| r.get(0))?;
        assert_eq!(ic, "ok");
        let fk: i64 = c.query_row("PRAGMA foreign_keys", [], |r| r.get(0))?;
        assert_eq!(fk, 1);
        // FK enforcement: a favourite for a missing wallpaper is rejected.
        let r = c.execute(
            "INSERT INTO favorites (wallpaper_id, added_at) VALUES (999, 1)",
            [],
        );
        assert!(r.is_err());
        // RESTRICT: a referenced wallpaper cannot be deleted.
        let id = wallpapers::upsert(c, &summary("r"), 1)?;
        c.execute(
            "INSERT INTO favorites (wallpaper_id, added_at) VALUES (?1, 1)",
            [id],
        )?;
        assert!(
            c.execute("DELETE FROM wallpapers WHERE id = ?1", [id])
                .is_err()
        );
        Ok(())
    })
    .await
    .unwrap();
}

#[tokio::test]
async fn wallpaper_upsert_round_trips_and_keeps_first_seen() -> CoreResult<()> {
    let s = Storage::open_in_memory()?;
    let mut w = summary("x");
    let (id1, id2, first_seen, last_seen, back) = s
        .call(move |c| {
            let id1 = wallpapers::upsert(c, &w, 100)?;
            w.views = Some(1000);
            w.colors = vec![1, 2, 3];
            let id2 = wallpapers::upsert(c, &w, 200)?;
            let (fs, ls): (i64, i64) = c.query_row(
                "SELECT first_seen_at, last_seen_at FROM wallpapers WHERE id = ?1",
                [id1],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )?;
            let back = wallpapers::get_by_key(c, &w.key)?.unwrap();
            Ok((id1, id2, fs, ls, (back, w)))
        })
        .await?;
    assert_eq!(id1, id2);
    assert_eq!((first_seen, last_seen), (100, 200));
    assert_eq!(back.0.0, id1);
    assert_eq!(back.0.1, back.1);
    Ok(())
}

#[tokio::test]
async fn full_summary_with_optionals_none_round_trips() -> CoreResult<()> {
    let s = Storage::open_in_memory()?;
    let mut w = summary("n");
    w.file_size = None;
    w.mime = None;
    w.category = None;
    w.source_url = None;
    w.colors = vec![];
    w.favorites = None;
    w.views = None;
    w.created_at = None;
    w.rating = ContentRating::Restricted;
    let back = s
        .call(move |c| {
            wallpapers::upsert(c, &w, 1)?;
            Ok((wallpapers::get_by_key(c, &w.key)?.unwrap().1, w))
        })
        .await?;
    assert_eq!(back.0, back.1);
    Ok(())
}
