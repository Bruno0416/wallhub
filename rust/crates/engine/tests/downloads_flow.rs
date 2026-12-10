//! Download manager against an in-process image server (offline, deterministic).

use std::collections::HashMap;
use std::net::SocketAddr;
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use axum::Router;
use axum::body::Body;
use axum::extract::{Path, Request, State};
use axum::http::{Response, StatusCode, header};
use axum::routing::get;
use engine::application::downloads::DownloadManager;
use engine::application::library::LibraryService;
use engine::data::providers::ProviderRegistry;
use engine::data::storage::{self, Storage, downloads as db, wallpapers};
use engine::domain::model::{
    ContentRating, DownloadEvent, DownloadEventKind, DownloadRecord, DownloadState,
    DuplicatePolicy, ErrorKind, WallpaperKey, WallpaperSummary,
};
use engine::infrastructure::net::HttpClient;
use engine::runtime::CredentialStore;
use sha2::{Digest, Sha256};

fn jpeg_bytes(len: usize) -> Vec<u8> {
    let mut v = vec![0xFF, 0xD8, 0xFF, 0xE0];
    let mut x: u32 = 12345;
    while v.len() < len {
        x = x.wrapping_mul(1664525).wrapping_add(1013904223);
        v.push((x >> 24) as u8);
    }
    v
}

#[derive(Default)]
struct Srv {
    hits: Mutex<HashMap<String, usize>>,
    leaked_credentials: AtomicBool,
    flaky_calls: AtomicUsize,
}

async fn img(State(st): State<Arc<Srv>>, Path(name): Path<String>, req: Request) -> Response<Body> {
    *st.hits.lock().unwrap().entry(name.clone()).or_default() += 1;
    let q = req.uri().query().unwrap_or("").to_ascii_lowercase();
    if req.headers().contains_key("x-api-key")
        || req.headers().contains_key(header::AUTHORIZATION)
        || q.contains("apikey")
    {
        st.leaked_credentials.store(true, Ordering::SeqCst);
    }
    let ok = |ct: &str, body: Vec<u8>| {
        Response::builder()
            .header(header::CONTENT_TYPE, ct)
            .body(Body::from(body))
            .unwrap()
    };
    match name.as_str() {
        "ok.jpg" => ok("image/jpeg", jpeg_bytes(300_000)),
        "html" => ok(
            "text/html",
            b"<html><body>hello world</body></html>".to_vec(),
        ),
        "fake.jpg" => ok(
            "image/jpeg",
            b"<html><body>hello world</body></html>".to_vec(),
        ),
        "flaky.jpg" => {
            if st.flaky_calls.fetch_add(1, Ordering::SeqCst) == 0 {
                Response::builder().status(500).body(Body::empty()).unwrap()
            } else {
                ok("image/jpeg", jpeg_bytes(50_000))
            }
        }
        "slow.jpg" => {
            let data = jpeg_bytes(8 * 65_536);
            let stream = futures_util::stream::unfold(0usize, move |i| {
                let data = data.clone();
                async move {
                    if i >= 8 {
                        return None;
                    }
                    tokio::time::sleep(Duration::from_millis(80)).await;
                    let chunk = data[i * 65_536..(i + 1) * 65_536].to_vec();
                    Some((Ok::<_, std::convert::Infallible>(chunk), i + 1))
                }
            });
            Response::builder()
                .header(header::CONTENT_TYPE, "image/jpeg")
                .header(header::CONTENT_LENGTH, 8 * 65_536)
                .body(Body::from_stream(stream))
                .unwrap()
        }
        "trunc.jpg" => {
            let data = jpeg_bytes(10_000);
            let stream = futures_util::stream::iter(vec![
                Ok::<_, std::io::Error>(data),
                Err(std::io::Error::other("cut")),
            ]);
            Response::builder()
                .header(header::CONTENT_TYPE, "image/jpeg")
                .header(header::CONTENT_LENGTH, 20_000)
                .body(Body::from_stream(stream))
                .unwrap()
        }
        _ => Response::builder()
            .status(StatusCode::NOT_FOUND)
            .body(Body::empty())
            .unwrap(),
    }
}

struct Env {
    mgr: DownloadManager,
    events: Arc<Mutex<Vec<DownloadEvent>>>,
    storage: Storage,
    srv: Arc<Srv>,
    addr: SocketAddr,
    temp: std::path::PathBuf,
    _tmp: tempfile::TempDir,
}

async fn env() -> Env {
    let srv = Arc::new(Srv::default());
    let app = Router::new()
        .route("/img/{name}", get(img))
        .with_state(srv.clone());
    let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
    let addr = listener.local_addr().unwrap();
    tokio::spawn(async move { axum::serve(listener, app).await.unwrap() });

    let http = HttpClient::new("0.0.0-test").unwrap();
    let credentials = CredentialStore::default();
    credentials.set("wallhaven", Some("SECRET-KEY".into()));
    let overrides = HashMap::from([("wallhaven".to_string(), format!("http://{addr}/api/v1/"))]);
    let registry = Arc::new(ProviderRegistry::new(http.clone(), credentials, &overrides));
    let storage = Storage::open_in_memory().unwrap();
    let tmp = tempfile::tempdir().unwrap();
    let temp = tmp.path().join("downloads");
    let mgr = DownloadManager::new(storage.clone(), http, registry, temp.clone()).unwrap();
    let events = Arc::new(Mutex::new(Vec::new()));
    let sink = events.clone();
    mgr.set_event_sink(Arc::new(move |e| sink.lock().unwrap().push(e)));
    Env {
        mgr,
        events,
        storage,
        srv,
        addr,
        temp,
        _tmp: tmp,
    }
}

fn summary(e: &Env, external_id: &str, path: &str, size: Option<u64>) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: external_id.into(),
        },
        width: 100,
        height: 100,
        file_size: size,
        mime: Some("image/jpeg".into()),
        category: None,
        rating: ContentRating::Safe,
        thumb_url: String::new(),
        preview_url: String::new(),
        original_url: format!("http://{}/img/{path}", e.addr),
        page_url: String::new(),
        source_url: None,
        colors: vec![],
        favorites: None,
        views: None,
        created_at: None,
    }
}

async fn wait_state(e: &Env, id: i64, states: &[DownloadState]) -> DownloadRecord {
    for _ in 0..200 {
        let rec = e
            .mgr
            .list()
            .await
            .unwrap()
            .into_iter()
            .find(|r| r.id == id)
            .unwrap();
        if states.contains(&rec.state) {
            return rec;
        }
        tokio::time::sleep(Duration::from_millis(25)).await;
    }
    panic!("timeout waiting for {states:?}");
}

fn final_files(e: &Env) -> Vec<String> {
    let mut v: Vec<String> = std::fs::read_dir(&e.temp)
        .unwrap()
        .flatten()
        .map(|f| f.file_name().to_string_lossy().into_owned())
        .collect();
    v.sort();
    v
}

fn commit_of(e: &Env) -> Option<engine::domain::model::CommitRequest> {
    e.events
        .lock()
        .unwrap()
        .iter()
        .rev()
        .find_map(|ev| ev.commit.clone())
}

#[tokio::test(flavor = "multi_thread")]
async fn streams_verifies_and_commits_byte_for_byte() {
    let e = env().await;
    let bytes = jpeg_bytes(300_000);
    let rec = e
        .mgr
        .start(summary(&e, "abc123", "ok.jpg", Some(300_000)))
        .await
        .unwrap();
    assert_eq!(rec.display_name, "wallhaven-abc123.jpg");
    let rec = wait_state(
        &e,
        rec.id,
        &[DownloadState::AwaitingCommit, DownloadState::Failed],
    )
    .await;
    assert_eq!(rec.state, DownloadState::AwaitingCommit, "{:?}", rec.error);
    assert_eq!(
        rec.sha256.as_deref(),
        Some(
            Sha256::digest(&bytes)
                .iter()
                .map(|b| format!("{b:02x}"))
                .collect::<String>()
                .as_str()
        )
    );

    let commit = commit_of(&e).expect("ReadyToCommit emitted");
    assert_eq!(commit.mime, "image/jpeg");
    assert_eq!(commit.display_name, "wallhaven-abc123.jpg");
    assert_eq!(std::fs::read(&commit.temp_path).unwrap(), bytes);
    assert_eq!(e.mgr.pending_commits().await.unwrap(), vec![commit.clone()]);

    // Progress is monotonic and ends at the full size.
    let progress: Vec<u64> = e
        .events
        .lock()
        .unwrap()
        .iter()
        .filter(|ev| ev.kind == DownloadEventKind::Progress)
        .map(|ev| ev.bytes_done)
        .collect();
    assert!(!progress.is_empty());
    assert!(progress.windows(2).all(|w| w[0] <= w[1]));
    assert_eq!(*progress.last().unwrap(), 300_000);

    let done = e
        .mgr
        .commit_done(rec.id, "content://media/1".into())
        .await
        .unwrap();
    assert_eq!(done.state, DownloadState::Completed);
    assert_eq!(done.content_uri.as_deref(), Some("content://media/1"));
    assert!(final_files(&e).is_empty(), "temp file deleted after commit");
    assert!(!e.srv.leaked_credentials.load(Ordering::SeqCst));
}

#[tokio::test(flavor = "multi_thread")]
async fn cancellation_deletes_partial_and_has_no_late_success() {
    let e = env().await;
    let rec = e
        .mgr
        .start(summary(&e, "slow", "slow.jpg", Some(8 * 65_536)))
        .await
        .unwrap();
    for _ in 0..200 {
        if e.events
            .lock()
            .unwrap()
            .iter()
            .any(|ev| ev.kind == DownloadEventKind::Progress)
        {
            break;
        }
        tokio::time::sleep(Duration::from_millis(20)).await;
    }
    e.mgr.cancel(rec.id).await.unwrap();
    let after = e.mgr.list().await.unwrap().remove(0);
    assert_eq!(after.state, DownloadState::Cancelled);
    tokio::time::sleep(Duration::from_millis(600)).await;
    assert_eq!(
        e.mgr.list().await.unwrap()[0].state,
        DownloadState::Cancelled
    );
    assert!(final_files(&e).is_empty());
    assert!(commit_of(&e).is_none());
}

#[tokio::test(flavor = "multi_thread")]
async fn retry_after_failure_completes_with_one_file() {
    let e = env().await;
    let rec = e
        .mgr
        .start(summary(&e, "fl", "flaky.jpg", None))
        .await
        .unwrap();
    let failed = wait_state(&e, rec.id, &[DownloadState::Failed]).await;
    assert_eq!(failed.error, Some(ErrorKind::ConnectionFailure));
    e.mgr.retry(rec.id).await.unwrap();
    wait_state(&e, rec.id, &[DownloadState::AwaitingCommit]).await;
    assert_eq!(final_files(&e), vec![format!("{}.jpg", rec.id)]);
}

#[tokio::test(flavor = "multi_thread")]
async fn failed_commit_keeps_file_and_retry_does_not_redownload() {
    let e = env().await;
    let rec = e.mgr.start(summary(&e, "k", "ok.jpg", None)).await.unwrap();
    wait_state(&e, rec.id, &[DownloadState::AwaitingCommit]).await;
    let r = e
        .mgr
        .commit_failed(rec.id, ErrorKind::StorageFailure)
        .await
        .unwrap();
    assert_eq!(
        (r.state, r.error),
        (DownloadState::Failed, Some(ErrorKind::StorageFailure))
    );
    assert_eq!(final_files(&e).len(), 1);
    let before = e
        .events
        .lock()
        .unwrap()
        .iter()
        .filter(|ev| ev.commit.is_some())
        .count();

    e.mgr.retry(rec.id).await.unwrap();
    wait_state(&e, rec.id, &[DownloadState::AwaitingCommit]).await;
    for _ in 0..100 {
        if e.events
            .lock()
            .unwrap()
            .iter()
            .filter(|ev| ev.commit.is_some())
            .count()
            > before
        {
            break;
        }
        tokio::time::sleep(Duration::from_millis(20)).await;
    }
    assert_eq!(
        e.srv.hits.lock().unwrap()["ok.jpg"],
        1,
        "no second download"
    );
    assert_eq!(
        e.events
            .lock()
            .unwrap()
            .iter()
            .filter(|ev| ev.commit.is_some())
            .count(),
        before + 1
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn integrity_and_http_failures() {
    let e = env().await;
    // Declared size differs from Content-Length.
    let a = e
        .mgr
        .start(summary(&e, "a", "ok.jpg", Some(299_999)))
        .await
        .unwrap();
    // Wrong content type.
    let b = e.mgr.start(summary(&e, "b", "html", None)).await.unwrap();
    // Right content type, non-image bytes.
    let c = e
        .mgr
        .start(summary(&e, "c", "fake.jpg", None))
        .await
        .unwrap();
    // 404.
    let d = e
        .mgr
        .start(summary(&e, "d", "missing.jpg", None))
        .await
        .unwrap();
    // Body cut short.
    let t = e
        .mgr
        .start(summary(&e, "t", "trunc.jpg", None))
        .await
        .unwrap();
    for (id, kind) in [
        (a.id, ErrorKind::IntegrityFailure),
        (b.id, ErrorKind::IntegrityFailure),
        (c.id, ErrorKind::IntegrityFailure),
        (d.id, ErrorKind::NotFound),
    ] {
        let r = wait_state(&e, id, &[DownloadState::Failed]).await;
        assert_eq!(r.error, Some(kind), "download {id}");
    }
    let r = wait_state(&e, t.id, &[DownloadState::Failed]).await;
    assert!(r.error.is_some());
    assert!(
        final_files(&e).is_empty(),
        "no partial or final files left: {:?}",
        final_files(&e)
    );
    assert!(commit_of(&e).is_none());
}

#[tokio::test(flavor = "multi_thread")]
async fn recovery_marks_interrupted_and_removes_orphans() {
    let e = env().await;
    let s = summary(&e, "r", "ok.jpg", None);
    let id = e
        .storage
        .call(move |c| {
            let w = wallpapers::upsert(c, &s, storage::now_ms())?;
            let id = db::insert(c, w, "wallhaven-r.jpg", None, storage::now_ms())?;
            db::set_state(c, id, DownloadState::Running, None, storage::now_ms())?;
            Ok(id)
        })
        .await
        .unwrap();
    std::fs::create_dir_all(&e.temp).unwrap();
    std::fs::write(e.temp.join(format!("{id}.part")), b"partial").unwrap();
    std::fs::write(e.temp.join("9999.part"), b"orphan").unwrap();

    assert_eq!(e.mgr.recover_on_start().await.unwrap(), 1);
    let rec = e.mgr.list().await.unwrap().remove(0);
    assert_eq!(
        (rec.state, rec.error),
        (DownloadState::Failed, Some(ErrorKind::DownloadInterrupted))
    );
    assert!(final_files(&e).is_empty());
}

#[tokio::test(flavor = "multi_thread")]
async fn duplicate_policy_skip_and_keep_both() {
    let e = env().await;
    let first = e
        .mgr
        .start(summary(&e, "dup", "ok.jpg", None))
        .await
        .unwrap();
    wait_state(&e, first.id, &[DownloadState::AwaitingCommit]).await;
    // Already awaiting commit: same record regardless of policy.
    assert_eq!(
        e.mgr
            .start(summary(&e, "dup", "ok.jpg", None))
            .await
            .unwrap()
            .id,
        first.id
    );
    e.mgr
        .commit_done(first.id, "content://m/1".into())
        .await
        .unwrap();

    let again = e
        .mgr
        .start(summary(&e, "dup", "ok.jpg", None))
        .await
        .unwrap();
    assert_eq!(
        (again.id, again.state),
        (first.id, DownloadState::Completed)
    );
    assert_eq!(e.srv.hits.lock().unwrap()["ok.jpg"], 1);

    let lib = LibraryService::new(e.storage.clone());
    let mut prefs = lib.preferences().await.unwrap();
    prefs.duplicate_policy = DuplicatePolicy::KeepBoth;
    lib.set_preferences(prefs).await.unwrap();
    let copy = e
        .mgr
        .start(summary(&e, "dup", "ok.jpg", None))
        .await
        .unwrap();
    assert_ne!(copy.id, first.id);
    assert_ne!(copy.display_name, first.display_name);
    wait_state(&e, copy.id, &[DownloadState::AwaitingCommit]).await;
}

#[tokio::test(flavor = "multi_thread")]
async fn names_are_sanitized_and_foreign_hosts_rejected() {
    let e = env().await;
    let rec = e
        .mgr
        .start(summary(&e, "../../a b/c:d", "ok.jpg", None))
        .await
        .unwrap();
    assert!(
        rec.display_name
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-'))
    );
    assert!(!rec.display_name.contains(".."));
    assert!(rec.display_name.starts_with("wallhaven-"));

    let mut evil = summary(&e, "evil", "ok.jpg", None);
    evil.original_url = "https://evil.example.com/ok.jpg".into();
    assert_eq!(
        e.mgr.start(evil).await.unwrap_err().kind,
        ErrorKind::ContentRestricted
    );
    assert!(!e.srv.leaked_credentials.load(Ordering::SeqCst));
}

#[tokio::test(flavor = "multi_thread")]
async fn at_most_two_transfers_run_at_once() {
    let e = env().await;
    let mut ids = Vec::new();
    for i in 0..4 {
        ids.push(
            e.mgr
                .start(summary(&e, &format!("s{i}"), "slow.jpg", None))
                .await
                .unwrap()
                .id,
        );
    }
    tokio::time::sleep(Duration::from_millis(250)).await;
    let rows = e.mgr.list().await.unwrap();
    let running = rows
        .iter()
        .filter(|r| r.state == DownloadState::Running)
        .count();
    let queued = rows
        .iter()
        .filter(|r| r.state == DownloadState::Queued)
        .count();
    assert_eq!((running, queued), (2, 2));
    for id in ids {
        e.mgr.cancel(id).await.unwrap();
    }
}
