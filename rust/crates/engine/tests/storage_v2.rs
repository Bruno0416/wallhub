//! Schema v2: checksums, saved searches, provider sessions, duplicate hints.

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, migrations, wallpapers};
use engine::domain::model::*;

const MD5_A: &str = "0123456789abcdef0123456789abcdef";
const MD5_B: &str = "ffffffffffffffffffffffffffffffff";

fn summary(provider: &str, id: &str, md5: Option<&str>) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: provider.into(),
            external_id: id.into(),
        },
        width: 1920,
        height: 1080,
        file_size: None,
        mime: None,
        category: None,
        rating: ContentRating::Safe,
        thumb_url: format!("https://t/{id}"),
        preview_url: format!("https://p/{id}"),
        original_url: format!("https://o/{id}"),
        page_url: format!("https://w/{id}"),
        source_url: None,
        colors: vec![],
        favorites: None,
        views: None,
        created_at: None,
        md5: md5.map(str::to_string),
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

fn svc() -> (Storage, LibraryService) {
    let s = Storage::open_in_memory().unwrap();
    (s.clone(), LibraryService::new(s))
}

fn query(text: &str) -> SearchQuery {
    SearchQuery {
        text: text.into(),
        ..SearchQuery::default()
    }
}

/// Records a completed download with a checksum for `s` (inserts the wallpaper too).
async fn completed_download(
    st: &Storage,
    s: &WallpaperSummary,
    md5: &str,
    status: &str,
    missing: i64,
) {
    let s = s.clone();
    let md5 = md5.to_string();
    let status = status.to_string();
    st.call(move |c| {
        let id = wallpapers::upsert(c, &s, 1)?;
        c.execute(
            "INSERT INTO downloads (wallpaper_id, status, display_name, md5, file_missing,
                 created_at, updated_at) VALUES (?1, ?2, 'x.jpg', ?3, ?4, 1, 1)",
            rusqlite::params![id, status, md5, missing],
        )?;
        Ok(())
    })
    .await
    .unwrap();
}

#[tokio::test]
async fn v1_database_with_data_migrates_keeping_rows_with_null_md5() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v1.db");
    {
        let c = rusqlite::Connection::open(&path).unwrap();
        c.pragma_update(None, "foreign_keys", "ON").unwrap();
        c.execute_batch(migrations::MIGRATIONS[0]).unwrap();
        c.pragma_update(None, "user_version", 1).unwrap();
        c.execute(
            "INSERT INTO providers (id, first_used_at, last_used_at) VALUES ('wallhaven', 1, 1)",
            [],
        )
        .unwrap();
        c.execute(
            "INSERT INTO wallpapers (provider_id, external_id, page_url, thumb_url, preview_url,
                 original_url, width, height, first_seen_at, last_seen_at)
             VALUES ('wallhaven', 'old', 'p', 't', 'v', 'o', 10, 20, 5, 5)",
            [],
        )
        .unwrap();
        c.execute(
            "INSERT INTO favorites (wallpaper_id, added_at) VALUES (1, 6)",
            [],
        )
        .unwrap();
    }
    let s = Storage::open(&path).unwrap();
    assert_eq!(s.schema_version().unwrap(), 6);
    let key = WallpaperKey {
        provider_id: "wallhaven".into(),
        external_id: "old".into(),
    };
    let (got, favs, saved) = s
        .call(move |c| {
            let got = wallpapers::get_by_key(c, &key)?.unwrap().1;
            let favs: i64 = c.query_row("SELECT count(*) FROM favorites", [], |r| r.get(0))?;
            let saved: i64 =
                c.query_row("SELECT count(*) FROM saved_searches", [], |r| r.get(0))?;
            Ok((got, favs, saved))
        })
        .await
        .unwrap();
    assert_eq!(got.width, 10);
    assert_eq!(got.md5, None);
    assert_eq!((favs, saved), (1, 0));
}

#[tokio::test]
async fn md5_round_trips_and_unknown_never_erases_known() {
    let s = Storage::open_in_memory().unwrap();
    let with = summary("alpha-coders", "1", Some(MD5_A));
    let without = summary("alpha-coders", "1", None);
    let upper = summary("alpha-coders", "2", Some(&MD5_A.to_uppercase()));
    let bad = summary("alpha-coders", "3", Some("not-a-checksum"));
    let (a, b, c2, d) = s
        .call(move |c| {
            wallpapers::upsert(c, &with, 1)?;
            let a = wallpapers::get_by_key(c, &with.key)?.unwrap().1.md5;
            wallpapers::upsert(c, &without, 2)?;
            let b = wallpapers::get_by_key(c, &with.key)?.unwrap().1.md5;
            wallpapers::upsert(c, &upper, 3)?;
            let c2 = wallpapers::get_by_key(c, &upper.key)?.unwrap().1.md5;
            wallpapers::upsert(c, &bad, 4)?;
            let d = wallpapers::get_by_key(c, &bad.key)?.unwrap().1.md5;
            Ok((a, b, c2, d))
        })
        .await
        .unwrap();
    assert_eq!(a.as_deref(), Some(MD5_A));
    assert_eq!(b.as_deref(), Some(MD5_A));
    assert_eq!(c2.as_deref(), Some(MD5_A));
    assert_eq!(d, None);
}

#[tokio::test]
async fn saved_search_crud_validation_and_provider_isolation() {
    let (_, l) = svc();
    let mut q = query("ocean");
    q.seed = Some("abc".into());
    let a = l
        .save_search("alpha-coders".into(), "  Ocean  ".into(), q.clone())
        .await
        .unwrap();
    assert_eq!(a.name, "Ocean");
    assert_eq!(a.provider_id, "alpha-coders");
    assert_eq!(a.query.seed, None);
    assert_eq!(a.query.text, "ocean");

    // Same name in another provider is fine; same provider+name is a conflict.
    let w = l
        .save_search("wallhaven".into(), "Ocean".into(), query("sea"))
        .await
        .unwrap();
    let dup = l
        .save_search("alpha-coders".into(), "Ocean".into(), query("x"))
        .await
        .unwrap_err();
    assert_eq!(dup.kind, ErrorKind::AlreadyExists);

    for bad in ["", "   ", &"x".repeat(81)] {
        let e = l
            .save_search("alpha-coders".into(), bad.to_string(), query("x"))
            .await
            .unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidInput);
    }
    l.save_search("alpha-coders".into(), "x".repeat(80), query("y"))
        .await
        .unwrap();

    let alpha = l.saved_searches("alpha-coders".into()).await.unwrap();
    assert_eq!(alpha.len(), 2);
    assert!(alpha.iter().all(|s| s.provider_id == "alpha-coders"));
    assert!(alpha[0].created_at >= alpha[1].created_at);
    let wh = l.saved_searches("wallhaven".into()).await.unwrap();
    assert_eq!(wh, vec![w.clone()]);
    assert!(l.saved_searches("nobody".into()).await.unwrap().is_empty());

    l.delete_saved_search(w.id).await.unwrap();
    assert!(
        l.saved_searches("wallhaven".into())
            .await
            .unwrap()
            .is_empty()
    );
    let nf = l.delete_saved_search(w.id).await.unwrap_err();
    assert_eq!(nf.kind, ErrorKind::NotFound);
    assert_eq!(
        l.saved_searches("alpha-coders".into()).await.unwrap().len(),
        2
    );
}

#[tokio::test]
async fn saved_searches_are_newest_first() {
    let (_, l) = svc();
    l.save_search("p".into(), "one".into(), query("1"))
        .await
        .unwrap();
    tokio::time::sleep(std::time::Duration::from_millis(3)).await;
    l.save_search("p".into(), "two".into(), query("2"))
        .await
        .unwrap();
    let names: Vec<_> = l
        .saved_searches("p".into())
        .await
        .unwrap()
        .into_iter()
        .map(|s| s.name)
        .collect();
    assert_eq!(names, ["two", "one"]);
}

#[tokio::test]
async fn session_upsert_restore_and_seed_rules() {
    let (_, l) = svc();
    assert_eq!(
        l.provider_session("alpha-coders".into()).await.unwrap(),
        None
    );

    let mut q = query("cars");
    q.seed = Some("s1".into());
    q.sort = SortKey::DateAdded;
    l.set_provider_session(ProviderSession {
        provider_id: "alpha-coders".into(),
        query: q,
        anchor_external_id: Some("42".into()),
        updated_at: 0,
    })
    .await
    .unwrap();
    let got = l
        .provider_session("alpha-coders".into())
        .await
        .unwrap()
        .unwrap();
    assert_eq!(
        got.query.seed, None,
        "seed is stripped unless sort is Random"
    );
    assert_eq!(got.anchor_external_id.as_deref(), Some("42"));
    assert!(got.updated_at > 0, "engine clock sets updated_at");

    let mut r = query("cars");
    r.sort = SortKey::Random;
    r.seed = Some("s2".into());
    l.set_provider_session(ProviderSession {
        provider_id: "alpha-coders".into(),
        query: r,
        anchor_external_id: None,
        updated_at: 0,
    })
    .await
    .unwrap();
    let got = l
        .provider_session("alpha-coders".into())
        .await
        .unwrap()
        .unwrap();
    assert_eq!(got.query.seed.as_deref(), Some("s2"));
    assert_eq!(got.anchor_external_id, None);
    assert_eq!(l.provider_session("wallhaven".into()).await.unwrap(), None);
}

#[tokio::test]
async fn corrupt_session_json_reads_as_none() {
    let (st, l) = svc();
    l.set_provider_session(ProviderSession {
        provider_id: "alpha-coders".into(),
        query: query("x"),
        anchor_external_id: None,
        updated_at: 0,
    })
    .await
    .unwrap();
    st.call(|c| {
        c.execute(
            "UPDATE provider_sessions SET query_json = '{\"sort\":\"NoSuchSort\"}'",
            [],
        )?;
        Ok(())
    })
    .await
    .unwrap();
    assert_eq!(
        l.provider_session("alpha-coders".into()).await.unwrap(),
        None
    );
    // The next write repairs it.
    l.set_provider_session(ProviderSession {
        provider_id: "alpha-coders".into(),
        query: query("y"),
        anchor_external_id: None,
        updated_at: 0,
    })
    .await
    .unwrap();
    assert!(
        l.provider_session("alpha-coders".into())
            .await
            .unwrap()
            .is_some()
    );
}

#[tokio::test]
async fn duplicates_across_providers_by_source() {
    let (st, l) = svc();
    let me = summary("alpha-coders", "me", Some(MD5_A));
    assert!(l.duplicates(me.clone()).await.unwrap().is_empty());

    let fav = summary("wallhaven", "fav", Some(MD5_A));
    let fol = summary("wallhaven", "fol", Some(MD5_A));
    let other = summary("wallhaven", "other", Some(MD5_B));
    let dl = summary("wallhaven", "dl", None);
    let loose = summary("wallhaven", "loose", Some(MD5_A)); // seen only, not in library
    l.set_favorite(fav.clone(), true).await.unwrap();
    l.set_favorite(me.clone(), true).await.unwrap();
    l.set_favorite(other.clone(), true).await.unwrap();
    let f = l.create_folder("F".into()).await.unwrap();
    l.add_to_folder(f.id, fol.clone()).await.unwrap();
    l.add_to_folder(f.id, fav.clone()).await.unwrap();
    st.call({
        let loose = loose.clone();
        move |c| wallpapers::upsert(c, &loose, 1).map(|_| ())
    })
    .await
    .unwrap();
    completed_download(&st, &dl, MD5_A, "succeeded", 0).await;
    // Not eligible: failed, or file gone.
    completed_download(
        &st,
        &summary("wallhaven", "failed", None),
        MD5_A,
        "failed",
        0,
    )
    .await;
    completed_download(
        &st,
        &summary("wallhaven", "gone", None),
        MD5_A,
        "succeeded",
        1,
    )
    .await;

    let hints = l.duplicates(me.clone()).await.unwrap();
    let mut got: Vec<(String, DuplicateSource)> = hints
        .iter()
        .map(|h| (h.summary.key.external_id.clone(), h.source))
        .collect();
    got.sort_by_key(|(id, s)| (id.clone(), *s as u8));
    // `fav` is both a favourite and in a folder: two sources, never merged into one record.
    assert_eq!(
        got,
        vec![
            ("dl".to_string(), DuplicateSource::Download),
            ("fav".to_string(), DuplicateSource::Favorite),
            ("fav".to_string(), DuplicateSource::Folder),
            ("fol".to_string(), DuplicateSource::Folder),
        ]
    );
    assert!(
        hints.iter().all(|h| h.summary.key != me.key),
        "self excluded"
    );
}

#[tokio::test]
async fn duplicates_use_own_download_md5_when_summary_has_none() {
    let (st, l) = svc();
    let wh = summary("wallhaven", "w1", None);
    completed_download(&st, &wh, MD5_A, "succeeded", 0).await;
    let ac = summary("alpha-coders", "a1", Some(MD5_A));
    l.set_favorite(ac.clone(), true).await.unwrap();

    let hints = l.duplicates(wh.clone()).await.unwrap();
    assert_eq!(hints.len(), 1);
    assert_eq!(hints[0].summary.key, ac.key);
    assert_eq!(hints[0].source, DuplicateSource::Favorite);

    // And the reverse: the Alpha Coders item is hinted at the Wallhaven download.
    let back = l.duplicates(ac.clone()).await.unwrap();
    assert_eq!(back.len(), 1);
    assert_eq!(back[0].summary.key, wh.key);
    assert_eq!(back[0].source, DuplicateSource::Download);

    // Unknown everywhere: empty.
    assert!(
        l.duplicates(summary("wallhaven", "zz", None))
            .await
            .unwrap()
            .is_empty()
    );
}

#[tokio::test]
async fn duplicates_are_capped_at_ten() {
    let (_, l) = svc();
    for i in 0..15 {
        l.set_favorite(summary("wallhaven", &format!("f{i}"), Some(MD5_A)), true)
            .await
            .unwrap();
    }
    let hints = l
        .duplicates(summary("alpha-coders", "me", Some(MD5_A)))
        .await
        .unwrap();
    assert_eq!(hints.len(), 10);
}

#[tokio::test]
async fn history_is_per_provider_and_plain_text_only() {
    let (st, l) = svc();
    l.add_history("wallhaven".into(), "cats auth=abc123".into())
        .await
        .unwrap();
    l.add_history("alpha-coders".into(), "dogs".into())
        .await
        .unwrap();
    let wh = l.history("wallhaven".into(), 10).await.unwrap();
    assert_eq!(wh.len(), 1);
    assert_eq!(wh[0].text, "cats auth=abc123");
    let ac = l.history("alpha-coders".into(), 10).await.unwrap();
    assert_eq!(ac.len(), 1);
    assert_eq!(ac[0].text, "dogs");
    // The history table has no column that could hold a query object or credential.
    let cols: Vec<String> = st
        .call(|c| {
            let mut stmt = c.prepare("SELECT name FROM pragma_table_info('search_history')")?;
            let rows = stmt.query_map([], |r| r.get::<_, String>(0))?;
            Ok(rows.collect::<Result<Vec<_>, _>>()?)
        })
        .await
        .unwrap();
    assert!(
        cols.iter()
            .all(|c| !c.contains("json") && !c.contains("key_") && !c.contains("auth")),
        "{cols:?}"
    );
}

#[tokio::test]
async fn oversized_query_text_anchor_and_json_are_invalid_input() {
    let (_, l) = svc();
    let e = l
        .save_search("alpha-coders".into(), "n".into(), query(&"x".repeat(129)))
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidInput);
    l.save_search("alpha-coders".into(), "ok".into(), query(&"x".repeat(128)))
        .await
        .unwrap();
    // Serialized size cap: many colours blow past 8 KiB without a long text.
    let mut big = query("x");
    big.required_tags = (0..3000).map(|i| format!("t{i}")).collect();
    let e = l
        .save_search("alpha-coders".into(), "big".into(), big.clone())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidInput);

    let session = |q: SearchQuery, anchor: String| ProviderSession {
        provider_id: "alpha-coders".into(),
        query: q,
        anchor_external_id: Some(anchor),
        updated_at: 0,
    };
    let e = l
        .set_provider_session(session(query("a"), "9".repeat(65)))
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidInput);
    let e = l
        .set_provider_session(session(query(&"y".repeat(129)), "1".into()))
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidInput);
    let e = l
        .set_provider_session(session(big, "1".into()))
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidInput);
    l.set_provider_session(session(query("a"), "9".repeat(64)))
        .await
        .unwrap();
}
