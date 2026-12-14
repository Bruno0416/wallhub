use std::time::Instant;

use engine::application::library::LibraryService;
use engine::data::storage::{Storage, downloads, favorites, wallpapers};
use engine::domain::model::*;

fn summary(id: &str) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: id.into(),
        },
        width: 1000,
        height: 1000,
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
        md5: None,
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

async fn pause() {
    tokio::time::sleep(std::time::Duration::from_millis(3)).await;
}

#[tokio::test]
async fn preferences_defaults_and_round_trip() {
    let (_, l) = svc();
    assert_eq!(l.preferences().await.unwrap(), Preferences::default());
    let p = Preferences {
        theme: ThemePreference::Dark,
        locale: Some("es-AR".into()),
        density: GridDensity::Large,
        search_history_enabled: false,
        duplicate_policy: DuplicatePolicy::KeepBoth,
        dynamic_color: true,
        amoled: true,
        default_orientation: DefaultOrientation::Portrait,
        download_explained: false,
        active_provider: Some("alpha-coders".into()),
        hidden_tags_enabled: true,
    };
    l.set_preferences(p.clone()).await.unwrap();
    assert_eq!(l.preferences().await.unwrap(), p);
    let q = Preferences { locale: None, ..p };
    l.set_preferences(q.clone()).await.unwrap();
    assert_eq!(l.preferences().await.unwrap(), q);
}

#[tokio::test]
async fn dynamic_color_defaults_off_when_the_key_is_absent() {
    // Databases created before the key existed have no row: the default applies.
    let (st, l) = svc();
    let p = l.preferences().await.unwrap();
    assert!(!p.dynamic_color);
    l.set_preferences(Preferences {
        dynamic_color: true,
        ..p.clone()
    })
    .await
    .unwrap();
    assert!(l.preferences().await.unwrap().dynamic_color);
    st.call(|c| {
        c.execute(
            "DELETE FROM app_preferences WHERE key = 'dynamic_color'",
            [],
        )?;
        Ok(())
    })
    .await
    .unwrap();
    assert!(!l.preferences().await.unwrap().dynamic_color);
}

#[tokio::test]
async fn amoled_defaults_off_and_is_independent_of_dynamic_color() {
    // Existing databases have no `amoled` row: pure black stays off until the user turns it on.
    let (st, l) = svc();
    let p = l.preferences().await.unwrap();
    assert!(!p.amoled);
    l.set_preferences(Preferences {
        amoled: true,
        dynamic_color: false,
        ..p.clone()
    })
    .await
    .unwrap();
    let saved = l.preferences().await.unwrap();
    assert!(saved.amoled && !saved.dynamic_color);
    st.call(|c| {
        c.execute("DELETE FROM app_preferences WHERE key = 'amoled'", [])?;
        Ok(())
    })
    .await
    .unwrap();
    assert!(!l.preferences().await.unwrap().amoled);
}

#[tokio::test]
async fn provider_settings_default_and_always_safe() {
    let (_, l) = svc();
    let d = l.provider_settings("wallhaven".into()).await.unwrap();
    assert_eq!(d.enabled_ratings, vec![ContentRating::Safe]);
    l.set_provider_settings(ProviderSettings {
        provider_id: "wallhaven".into(),
        enabled_ratings: vec![ContentRating::Restricted],
    })
    .await
    .unwrap();
    let s = l.provider_settings("wallhaven".into()).await.unwrap();
    assert_eq!(
        s.enabled_ratings,
        vec![ContentRating::Safe, ContentRating::Restricted]
    );
    let other = l.provider_settings("other".into()).await.unwrap();
    assert_eq!(other.enabled_ratings, vec![ContentRating::Safe]);
}

#[tokio::test]
async fn favorites_are_idempotent_and_ordered() {
    let (_, l) = svc();
    assert!(l.set_favorite(summary("a"), true).await.unwrap());
    pause().await;
    assert!(l.set_favorite(summary("a"), true).await.unwrap());
    l.set_favorite(summary("b"), true).await.unwrap();
    assert_eq!(l.favorite_keys().await.unwrap().len(), 2);
    let newest = l.favorites(LibrarySort::NewestFirst, 0, 10).await.unwrap();
    assert_eq!(newest.len(), 2);
    assert!(newest.iter().all(|i| i.is_favorite));
    assert_eq!(newest[0].summary.key.external_id, "b");
    let oldest = l.favorites(LibrarySort::OldestFirst, 0, 1).await.unwrap();
    assert_eq!(oldest[0].summary.key.external_id, "a");
    assert!(!l.set_favorite(summary("a"), false).await.unwrap());
    assert!(!l.set_favorite(summary("a"), false).await.unwrap());
    assert!(!l.set_favorite(summary("never"), false).await.unwrap());
    assert_eq!(l.favorite_keys().await.unwrap().len(), 1);
}

#[tokio::test]
async fn folder_name_validation_and_duplicates() {
    let (_, l) = svc();
    let f = l.create_folder("  Nature  ".into()).await.unwrap();
    assert_eq!(f.name, "Nature");
    assert_eq!(f.item_count, 0);
    assert!(f.cover_thumbs.is_empty());
    for bad in ["", "   ", &"x".repeat(81)] {
        let e = l.create_folder(bad.into()).await.unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidInput);
    }
    assert!(l.create_folder("x".repeat(80)).await.is_ok());
    let e = l.create_folder("nATURE".into()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::AlreadyExists);
    let g = l.create_folder("Cars".into()).await.unwrap();
    let e = l.rename_folder(g.id, "NATURE".into()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::AlreadyExists);
    let r = l.rename_folder(g.id, "CARS".into()).await.unwrap();
    assert_eq!(r.name, "CARS");
    let e = l.rename_folder(9999, "z".into()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::NotFound);
    assert_eq!(
        l.add_to_folder(9999, summary("a")).await.unwrap_err().kind,
        ErrorKind::NotFound
    );
}

#[tokio::test]
async fn many_to_many_covers_and_delete_keeps_everything_else() {
    let (st, l) = svc();
    let f1 = l.create_folder("One".into()).await.unwrap();
    let f2 = l.create_folder("Two".into()).await.unwrap();
    for id in ["a", "b", "c", "d", "e"] {
        l.add_to_folder(f1.id, summary(id)).await.unwrap();
        pause().await;
    }
    l.add_to_folder(f1.id, summary("a")).await.unwrap(); // idempotent
    l.add_to_folder(f2.id, summary("a")).await.unwrap();
    l.set_favorite(summary("a"), true).await.unwrap();

    let key_a = summary("a").key;
    assert_eq!(
        l.folders_containing(key_a.clone()).await.unwrap(),
        vec![f1.id, f2.id]
    );

    let folders = l.folders().await.unwrap();
    let one = folders.iter().find(|f| f.id == f1.id).unwrap();
    assert_eq!(one.item_count, 5);
    let covers: Vec<_> = one.cover_thumbs.iter().map(|c| c.url.as_str()).collect();
    assert_eq!(
        covers,
        ["https://t/e", "https://t/d", "https://t/c", "https://t/b"]
    );
    assert!(
        one.cover_thumbs
            .iter()
            .all(|c| c.provider_id == "wallhaven")
    );

    let items = l
        .folder_items(f1.id, LibrarySort::NewestFirst, 0, 50)
        .await
        .unwrap();
    assert_eq!(items.len(), 5);
    assert_eq!(items[0].summary.key.external_id, "e");
    let a = items
        .iter()
        .find(|i| i.summary.key.external_id == "a")
        .unwrap();
    assert!(a.is_favorite);
    assert!(!items[0].is_favorite);
    let oldest = l
        .folder_items(f1.id, LibrarySort::OldestFirst, 0, 1)
        .await
        .unwrap();
    assert_eq!(oldest[0].summary.key.external_id, "a");

    // A download row for "a" must survive folder deletion.
    let dl = st
        .call(|c| {
            let wid = wallpapers::find_id(c, &summary("a").key)?.unwrap();
            downloads::insert(c, wid, "a.jpg", None, 1)
        })
        .await
        .unwrap();

    l.delete_folder(f1.id).await.unwrap();
    assert_eq!(
        l.folders_containing(key_a.clone()).await.unwrap(),
        vec![f2.id]
    );
    assert_eq!(l.favorite_keys().await.unwrap(), vec![key_a.clone()]);
    assert!(
        st.call(move |c| downloads::get(c, dl))
            .await
            .unwrap()
            .is_some()
    );
    assert_eq!(l.folders().await.unwrap().len(), 1);

    l.remove_from_folder(f2.id, key_a.clone()).await.unwrap();
    assert!(l.folders_containing(key_a).await.unwrap().is_empty());
    assert_eq!(l.folders().await.unwrap()[0].item_count, 0);
}

#[tokio::test]
async fn history_normalises_caps_and_respects_preference() {
    let (_, l) = svc();
    l.add_history("wallhaven".into(), "   ".into())
        .await
        .unwrap();
    assert!(l.history("wallhaven".into(), 10).await.unwrap().is_empty());

    l.add_history("wallhaven".into(), "  Blue  Sky ".into())
        .await
        .unwrap();
    pause().await;
    l.add_history("wallhaven".into(), "blue sky".into())
        .await
        .unwrap();
    let h = l.history("wallhaven".into(), 10).await.unwrap();
    assert_eq!(h.len(), 1);
    assert_eq!(h[0].text, "blue sky");

    for i in 0..60 {
        l.add_history("wallhaven".into(), format!("q{i}"))
            .await
            .unwrap();
    }
    l.add_history("other".into(), "kept".into()).await.unwrap();
    let h = l.history("wallhaven".into(), 200).await.unwrap();
    assert_eq!(h.len(), 50);
    assert_eq!(h[0].text, "q59");
    assert!(h.iter().all(|e| e.text != "blue sky"));
    assert_eq!(l.history("other".into(), 10).await.unwrap().len(), 1);

    l.delete_history(h[0].id).await.unwrap();
    assert_eq!(l.history("wallhaven".into(), 200).await.unwrap().len(), 49);

    l.set_preferences(Preferences {
        search_history_enabled: false,
        ..Preferences::default()
    })
    .await
    .unwrap();
    l.add_history("wallhaven".into(), "hidden".into())
        .await
        .unwrap();
    assert!(
        l.history("wallhaven".into(), 200)
            .await
            .unwrap()
            .iter()
            .all(|e| e.text != "hidden")
    );

    l.clear_history().await.unwrap();
    assert!(l.history("wallhaven".into(), 200).await.unwrap().is_empty());
    assert!(l.history("other".into(), 200).await.unwrap().is_empty());
}

#[tokio::test]
async fn ten_thousand_favorites_first_page_is_fast() {
    let (st, l) = svc();
    st.call(|c| {
        let tx = c.transaction()?;
        for i in 0..10_000 {
            let id = wallpapers::upsert(&tx, &summary(&format!("w{i}")), i)?;
            favorites::add(&tx, id, i)?;
        }
        Ok(tx.commit()?)
    })
    .await
    .unwrap();
    let t = Instant::now();
    let page = l.favorites(LibrarySort::NewestFirst, 0, 60).await.unwrap();
    let elapsed = t.elapsed();
    eprintln!("first page of 10k favourites: {elapsed:?}");
    assert_eq!(page.len(), 60);
    assert_eq!(page[0].summary.key.external_id, "w9999");
    assert!(elapsed.as_millis() < 100, "first page took {elapsed:?}");
    // The cap holds regardless of the requested limit.
    let big = l
        .favorites(LibrarySort::NewestFirst, 0, 100_000)
        .await
        .unwrap();
    assert_eq!(big.len(), 200);
}

#[tokio::test]
async fn favourite_keeps_provider_checksum_and_later_unknown_does_not_erase_it() {
    let (_, l) = svc();
    let mut s = summary("m");
    s.md5 = Some("0123456789abcdef0123456789abcdef".into());
    l.set_favorite(s.clone(), true).await.unwrap();
    // The same item seen again without a checksum (e.g. from a feed that omits it).
    l.set_favorite(summary("m"), true).await.unwrap();
    let items = l.favorites(LibrarySort::NewestFirst, 0, 10).await.unwrap();
    assert_eq!(items[0].summary.md5, s.md5);
}

#[tokio::test]
async fn default_orientation_and_download_explained_persist_through_the_service() {
    let (_, l) = svc();
    let p = Preferences {
        default_orientation: DefaultOrientation::FitScreen,
        download_explained: true,
        ..Preferences::default()
    };
    l.set_preferences(p.clone()).await.unwrap();
    assert_eq!(l.preferences().await.unwrap(), p);
}
