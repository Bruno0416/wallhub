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
use engine::infrastructure::cache::ImageCache;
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
        "huge.png" => body("image/png", png_bytes(5 * 1024 * 1024 + 1, 2)),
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
        cache,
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
        (2, 20_000, 25_000)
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
