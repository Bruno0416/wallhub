use engine::data::storage::{Storage, downloads, wallpapers};
use engine::domain::model::{
    ContentRating, DownloadState, ErrorKind, WallpaperCategory, WallpaperKey, WallpaperSummary,
};

fn summary(id: &str) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: id.into(),
        },
        width: 100,
        height: 200,
        file_size: None,
        mime: Some("image/png".into()),
        category: Some(WallpaperCategory::General),
        rating: ContentRating::Safe,
        thumb_url: "https://t/x".into(),
        preview_url: "https://p/x".into(),
        original_url: "https://o/x".into(),
        page_url: "https://w/x".into(),
        source_url: None,
        colors: vec![],
        favorites: None,
        views: None,
        created_at: None,
    }
}

const SHA: &str = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

#[tokio::test]
async fn download_lifecycle() {
    let s = Storage::open_in_memory().unwrap();
    s.call(|c| {
        let w = summary("a");
        let wid = wallpapers::upsert(c, &w, 1)?;
        let id = downloads::insert(c, wid, "a.png", Some("image/png"), 10)?;
        let r = downloads::get(c, id)?.unwrap();
        assert_eq!(r.state, DownloadState::Queued);
        assert_eq!(r.summary, w);
        assert_eq!(r.display_name, "a.png");

        // One active download per wallpaper.
        let dup = downloads::insert(c, wid, "a2.png", None, 11).unwrap_err();
        assert_eq!(dup.kind, ErrorKind::AlreadyExists);

        downloads::set_state(c, id, DownloadState::Running, None, 12)?;
        downloads::set_progress(c, id, 50, Some(100))?;
        let r = downloads::get(c, id)?.unwrap();
        assert_eq!(
            (r.state, r.bytes_done, r.bytes_total),
            (DownloadState::Running, 50, Some(100))
        );

        downloads::set_verified(c, id, SHA, 100, "image/png", 13)?;
        let r = downloads::get(c, id)?.unwrap();
        assert_eq!(r.state, DownloadState::AwaitingCommit);
        assert_eq!(r.sha256.as_deref(), Some(SHA));
        assert_eq!(downloads::awaiting_commit(c)?.len(), 1);
        assert!(downloads::find_completed_by_sha256(c, SHA)?.is_none());

        downloads::set_completed(c, id, "content://x/1", 14)?;
        let r = downloads::get(c, id)?.unwrap();
        assert_eq!(r.state, DownloadState::Completed);
        assert_eq!(r.content_uri.as_deref(), Some("content://x/1"));
        assert!(downloads::awaiting_commit(c)?.is_empty());
        assert_eq!(downloads::find_completed_by_sha256(c, SHA)?.unwrap().id, id);

        // A new download is allowed once the previous is no longer active.
        let id2 = downloads::insert(c, wid, "a.png", None, 20)?;
        assert_eq!(downloads::find_latest_by_key(c, &w.key)?.unwrap().id, id2);
        let list = downloads::list(c)?;
        assert_eq!(list.iter().map(|d| d.id).collect::<Vec<_>>(), vec![id2, id]);

        downloads::set_missing(c, id)?;
        assert_eq!(
            downloads::get(c, id)?.unwrap().state,
            DownloadState::Missing
        );
        assert!(downloads::find_completed_by_sha256(c, SHA)?.is_none());

        downloads::delete(c, id2)?;
        downloads::delete(c, id2)?;
        assert!(downloads::get(c, id2)?.is_none());
        // The wallpaper snapshot stays.
        assert!(wallpapers::get_by_key(c, &w.key)?.is_some());
        Ok(())
    })
    .await
    .unwrap();
}

#[tokio::test]
async fn failure_cancel_and_errors_round_trip() {
    let s = Storage::open_in_memory().unwrap();
    s.call(|c| {
        let wid = wallpapers::upsert(c, &summary("b"), 1)?;
        let id = downloads::insert(c, wid, "b.png", None, 1)?;
        downloads::set_state(c, id, DownloadState::Failed, Some(ErrorKind::Offline), 2)?;
        let r = downloads::get(c, id)?.unwrap();
        assert_eq!(
            (r.state, r.error),
            (DownloadState::Failed, Some(ErrorKind::Offline))
        );
        // Retry clears the error.
        downloads::set_state(c, id, DownloadState::Queued, None, 3)?;
        assert_eq!(downloads::get(c, id)?.unwrap().error, None);
        downloads::set_state(c, id, DownloadState::Cancelled, None, 4)?;
        assert_eq!(
            downloads::get(c, id)?.unwrap().state,
            DownloadState::Cancelled
        );
        // Unknown id and bad hash are typed errors.
        assert_eq!(
            downloads::set_progress(c, 9999, 1, None).unwrap_err().kind,
            ErrorKind::NotFound
        );
        assert_eq!(
            downloads::set_verified(c, id, "short", 1, "image/png", 5)
                .unwrap_err()
                .kind,
            ErrorKind::InvalidInput
        );
        Ok(())
    })
    .await
    .unwrap();
}

#[tokio::test]
async fn mark_interrupted_only_touches_queued_and_running() {
    let s = Storage::open_in_memory().unwrap();
    s.call(|c| {
        let q = downloads::insert(c, wallpapers::upsert(c, &summary("q"), 1)?, "q", None, 1)?;
        let r = downloads::insert(c, wallpapers::upsert(c, &summary("r"), 1)?, "r", None, 1)?;
        let m = downloads::insert(c, wallpapers::upsert(c, &summary("m"), 1)?, "m", None, 1)?;
        let d = downloads::insert(c, wallpapers::upsert(c, &summary("d"), 1)?, "d", None, 1)?;
        downloads::set_state(c, r, DownloadState::Running, None, 2)?;
        downloads::set_state(c, m, DownloadState::AwaitingCommit, None, 2)?;
        downloads::set_state(c, d, DownloadState::Completed, None, 2)?;
        assert_eq!(downloads::mark_interrupted(c, 50)?, 2);
        for id in [q, r] {
            let rec = downloads::get(c, id)?.unwrap();
            assert_eq!(rec.state, DownloadState::Failed);
            assert_eq!(rec.error, Some(ErrorKind::DownloadInterrupted));
        }
        assert_eq!(
            downloads::get(c, m)?.unwrap().state,
            DownloadState::AwaitingCommit
        );
        assert_eq!(
            downloads::get(c, d)?.unwrap().state,
            DownloadState::Completed
        );
        assert_eq!(downloads::mark_interrupted(c, 60)?, 0);
        Ok(())
    })
    .await
    .unwrap();
}
