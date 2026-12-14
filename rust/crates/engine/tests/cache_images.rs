//! Image cache against an in-process server (offline, deterministic).

use std::collections::HashMap;
use std::sync::Arc;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::time::Duration;

use axum::Router;
use axum::body::Body;
use axum::extract::{Path, State};
use axum::http::{Response, StatusCode, header};
use axum::routing::get;
use engine::data::providers::ProviderRegistry;
use engine::domain::model::{ErrorKind, ImageKind};
use engine::infrastructure::cache::{DEFAULT_ORIGINAL_LIMIT_BYTES, ImageCache};
use engine::infrastructure::net::HttpClient;
use engine::runtime::CredentialStore;

fn png_bytes(len: usize, seed: u8) -> Vec<u8> {
    let mut v = vec![0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A];
    v.resize(len, seed);
    v
}

#[derive(Default)]
struct Srv {
    hits: AtomicUsize,
    missing_hits: AtomicUsize,
}

async fn img(State(st): State<Arc<Srv>>, Path(name): Path<String>) -> Response<Body> {
    let body = |ct: &str, b: Vec<u8>| {
        Response::builder()
            .header(header::CONTENT_TYPE, ct)
            .body(Body::from(b))
            .unwrap()
    };
    match name.as_str() {
        "same.png" => {
            st.hits.fetch_add(1, Ordering::SeqCst);
            tokio::time::sleep(Duration::from_millis(200)).await;
            body("image/png", png_bytes(10_000, 1))
        }
        "missing.png" => {
            st.missing_hits.fetch_add(1, Ordering::SeqCst);
            Response::builder()
                .status(StatusCode::NOT_FOUND)
                .body(Body::empty())
                .unwrap()
        }
        "html.png" => body(
            "image/png",
            b"<html><body>not an image</body></html>".to_vec(),
        ),
        "slow.png" => {
            st.hits.fetch_add(1, Ordering::SeqCst);
            // Headers arrive at once; the body is never completed in time.
            let stream = futures_util::stream::once(async {
                tokio::time::sleep(Duration::from_secs(30)).await;
                Ok::<_, std::io::Error>(axum::body::Bytes::from(png_bytes(10_000, 3)))
            });
            Response::builder()
                .header(header::CONTENT_TYPE, "image/png")
                .header(header::CONTENT_LENGTH, "10000")
                .body(Body::from_stream(stream))
                .unwrap()
        }
        "huge.png" => body(
            "image/png",
            png_bytes(
                engine::infrastructure::cache::MAX_THUMB_BYTES as usize + 1,
                2,
            ),
        ),
        n => body("image/png", png_bytes(10_000, n.len() as u8)),
    }
}

struct Env {
    cache: ImageCache,
    srv: Arc<Srv>,
    base: String,
    dir: std::path::PathBuf,
    _tmp: tempfile::TempDir,
}

async fn env(limit: Option<u64>) -> Env {
    env_with(limit, |c| c).await
}

async fn env_with(limit: Option<u64>, tweak: impl FnOnce(ImageCache) -> ImageCache) -> Env {
    let srv = Arc::new(Srv::default());
    let app = Router::new()
        .route("/img/{name}", get(img))
        .with_state(srv.clone());
    let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
    let addr = listener.local_addr().unwrap();
    tokio::spawn(async move { axum::serve(listener, app).await.unwrap() });
    let http = HttpClient::new("0.0.0-test").unwrap();
    let overrides = HashMap::from([("wallhaven".to_string(), format!("http://{addr}/api/v1/"))]);
    let registry = Arc::new(ProviderRegistry::new(
        http.clone(),
        CredentialStore::default(),
        &overrides,
    ));
    let tmp = tempfile::tempdir().unwrap();
    let dir = tmp.path().join("images");
    let mut cache = ImageCache::new(dir.clone(), http, registry).unwrap();
    if let Some(l) = limit {
        cache = cache.with_limit_bytes(l);
    }
    Env {
        cache: tweak(cache),
        srv,
        base: format!("http://{addr}/img/"),
        dir,
        _tmp: tmp,
    }
}

#[tokio::test(flavor = "multi_thread")]
async fn concurrent_fetches_share_one_request() {
    let e = Arc::new(env(None).await);
    let url = format!("{}same.png", e.base);
    let mut tasks = Vec::new();
    for _ in 0..12 {
        let (e, url) = (e.clone(), url.clone());
        tasks.push(tokio::spawn(async move {
            e.cache
                .fetch("wallhaven", &url, ImageKind::Thumbnail)
                .await
                .unwrap()
        }));
    }
    let mut paths = Vec::new();
    for t in tasks {
        paths.push(t.await.unwrap());
    }
    assert!(paths.windows(2).all(|w| w[0] == w[1]));
    assert_eq!(e.srv.hits.load(Ordering::SeqCst), 1);
    assert_eq!(std::fs::read(&paths[0]).unwrap(), png_bytes(10_000, 1));
    // A later call is a pure disk hit.
    e.cache
        .fetch("wallhaven", &url, ImageKind::Thumbnail)
        .await
        .unwrap();
    assert_eq!(e.srv.hits.load(Ordering::SeqCst), 1);
    assert!(std::path::Path::new(&paths[0]).starts_with(e.dir.join("thumbs")));
}

#[tokio::test(flavor = "multi_thread")]
async fn not_found_is_cached_negatively() {
    let e = env(None).await;
    let url = format!("{}missing.png", e.base);
    for _ in 0..3 {
        let err = e
            .cache
            .fetch("wallhaven", &url, ImageKind::Preview)
            .await
            .unwrap_err();
        assert_eq!(err.kind, ErrorKind::NotFound);
    }
    assert_eq!(e.srv.missing_hits.load(Ordering::SeqCst), 1);
}

#[tokio::test(flavor = "multi_thread")]
async fn rejects_foreign_hosts_non_images_and_oversize() {
    let e = env(None).await;
    let err = e
        .cache
        .fetch(
            "wallhaven",
            "https://evil.example.com/a.png",
            ImageKind::Thumbnail,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::ContentRestricted);
    let err = e
        .cache
        .fetch("nope", "https://w.wallhaven.cc/a.png", ImageKind::Thumbnail)
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::NotFound);
    let err = e
        .cache
        .fetch(
            "wallhaven",
            &format!("{}html.png", e.base),
            ImageKind::Thumbnail,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::IntegrityFailure);
    let err = e
        .cache
        .fetch(
            "wallhaven",
            &format!("{}huge.png", e.base),
            ImageKind::Thumbnail,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::IntegrityFailure);
    assert_eq!(e.cache.stats().await.unwrap().image_files, 0);
    let leftovers = std::fs::read_dir(e.dir.join("thumbs")).unwrap().count();
    assert_eq!(leftovers, 0, "no partial files");
}

#[tokio::test(flavor = "multi_thread")]
async fn lru_evicts_least_recently_used_under_limit() {
    // Three 10_000-byte files, room for two.
    let e = env(Some(25_000)).await;
    let url = |n: &str| format!("{}{n}", e.base);
    let a = e
        .cache
        .fetch("wallhaven", &url("a.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    let b = e
        .cache
        .fetch("wallhaven", &url("bb.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    // Touch `a` so `b` becomes the least recently used.
    e.cache
        .fetch("wallhaven", &url("a.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    let c = e
        .cache
        .fetch("wallhaven", &url("ccc.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    assert!(std::path::Path::new(&a).exists());
    assert!(!std::path::Path::new(&b).exists(), "LRU entry evicted");
    assert!(std::path::Path::new(&c).exists());
    let stats = e.cache.stats().await.unwrap();
    assert_eq!(
        (stats.image_files, stats.image_bytes, stats.limit_bytes),
        (2, 20_000, 25_000 + DEFAULT_ORIGINAL_LIMIT_BYTES)
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn clear_removes_only_images() {
    let e = env(None).await;
    let thumb = e
        .cache
        .fetch(
            "wallhaven",
            &format!("{}a.png", e.base),
            ImageKind::Thumbnail,
        )
        .await
        .unwrap();
    let preview = e
        .cache
        .fetch("wallhaven", &format!("{}b.png", e.base), ImageKind::Preview)
        .await
        .unwrap();
    let sibling = e.dir.parent().unwrap().join("keep.db");
    std::fs::write(&sibling, b"library").unwrap();
    e.cache.clear().await.unwrap();
    assert!(!std::path::Path::new(&thumb).exists());
    assert!(!std::path::Path::new(&preview).exists());
    assert!(sibling.exists());
    let stats = e.cache.stats().await.unwrap();
    assert_eq!((stats.image_files, stats.image_bytes), (0, 0));
    // The cache keeps working after clearing.
    e.cache
        .fetch(
            "wallhaven",
            &format!("{}a.png", e.base),
            ImageKind::Thumbnail,
        )
        .await
        .unwrap();
}

#[tokio::test(flavor = "multi_thread")]
async fn original_is_cached_in_its_own_directory_and_reused() {
    let e = env(None).await;
    let url = format!("{}same.png", e.base);
    let first = e
        .cache
        .fetch("wallhaven", &url, ImageKind::Original)
        .await
        .unwrap();
    assert!(std::path::Path::new(&first).starts_with(e.dir.join("originals")));
    let second = e
        .cache
        .fetch("wallhaven", &url, ImageKind::Original)
        .await
        .unwrap();
    assert_eq!(first, second);
    assert_eq!(
        e.srv.hits.load(Ordering::SeqCst),
        1,
        "second fetch hits the disk"
    );
    let stats = e.cache.stats().await.unwrap();
    assert_eq!((stats.image_files, stats.image_bytes), (1, 10_000));
    // Same URL as a preview is a separate cache entry.
    let preview = e
        .cache
        .fetch("wallhaven", &url, ImageKind::Preview)
        .await
        .unwrap();
    assert_ne!(first, preview);
    // Clearing removes originals too.
    e.cache.clear().await.unwrap();
    assert!(!std::path::Path::new(&first).exists());
    assert_eq!(e.cache.stats().await.unwrap().image_files, 0);
}

#[tokio::test(flavor = "multi_thread")]
async fn original_size_cap_and_content_are_enforced() {
    let e = env_with(None, |c| c.with_max_original_bytes(5_000)).await;
    // A 10_000-byte image exceeds the cap: refused, nothing is left behind.
    let err = e
        .cache
        .fetch(
            "wallhaven",
            &format!("{}a.png", e.base),
            ImageKind::Original,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::IntegrityFailure);
    assert_eq!(
        std::fs::read_dir(e.dir.join("originals")).unwrap().count(),
        0
    );

    let err = e
        .cache
        .fetch(
            "wallhaven",
            &format!("{}html.png", e.base),
            ImageKind::Original,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::IntegrityFailure);
    let err = e
        .cache
        .fetch(
            "wallhaven",
            "https://evil.example.com/a.png",
            ImageKind::Original,
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::ContentRestricted);
    assert_eq!(
        std::fs::read_dir(e.dir.join("originals")).unwrap().count(),
        0
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn originals_and_thumbnails_never_evict_each_other() {
    // Thumb budget fits one 10_000-byte file; originals budget fits one too.
    let e = env_with(Some(15_000), |c| c.with_original_limit_bytes(15_000)).await;
    let url = |n: &str| format!("{}{n}", e.base);
    let t1 = e
        .cache
        .fetch("wallhaven", &url("a.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    let o1 = e
        .cache
        .fetch("wallhaven", &url("bb.png"), ImageKind::Original)
        .await
        .unwrap();
    // A second original evicts the first original only.
    let o2 = e
        .cache
        .fetch("wallhaven", &url("ccc.png"), ImageKind::Original)
        .await
        .unwrap();
    assert!(!std::path::Path::new(&o1).exists(), "old original evicted");
    assert!(std::path::Path::new(&o2).exists());
    assert!(
        std::path::Path::new(&t1).exists(),
        "thumbnail untouched by originals"
    );
    // A second thumbnail evicts the first thumbnail only.
    let t2 = e
        .cache
        .fetch("wallhaven", &url("dddd.png"), ImageKind::Thumbnail)
        .await
        .unwrap();
    assert!(!std::path::Path::new(&t1).exists());
    assert!(std::path::Path::new(&t2).exists());
    assert!(
        std::path::Path::new(&o2).exists(),
        "original untouched by thumbnails"
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn cancelling_an_original_removes_the_partial_file() {
    let e = env(None).await;
    let url = format!("{}slow.png", e.base);
    let originals = e.dir.join("originals");
    let fut = e.cache.fetch("wallhaven", &url, ImageKind::Original);
    let outcome = tokio::time::timeout(Duration::from_millis(500), fut).await;
    assert!(outcome.is_err(), "the transfer was still running");
    // The future was dropped: no .part file and no stale in-flight entry remain.
    assert_eq!(std::fs::read_dir(&originals).unwrap().count(), 0);
    assert_eq!(e.cache.stats().await.unwrap().image_files, 0);
    // A new request for another URL still works.
    e.cache
        .fetch(
            "wallhaven",
            &format!("{}a.png", e.base),
            ImageKind::Original,
        )
        .await
        .unwrap();
}

#[tokio::test(flavor = "multi_thread")]
async fn interrupted_part_files_are_removed_on_first_use() {
    let e = env(None).await;
    let leftover = e.dir.join("originals").join("deadbeef.part");
    std::fs::write(&leftover, b"half").unwrap();
    e.cache.stats().await.unwrap();
    assert!(!leftover.exists());
}
