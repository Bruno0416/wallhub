//! `HttpClient::get_api_with`: query credentials, redirect policy, error redaction, quota header
//! capture and per-host limits, against in-process servers.

use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use axum::Router;
use axum::extract::{Request, State};
use axum::http::{HeaderName, HeaderValue, StatusCode};
use axum::response::{IntoResponse, Response};
use engine::domain::error::Redacted;
use engine::domain::model::ErrorKind;
use engine::infrastructure::net::{ApiAuth, HttpClient, RateLimitConfig, RetryPolicy, host_key};
use tokio::time::Instant;
use tokio_util::sync::CancellationToken;

const KEY: &str = "SECRETKEY-not-a-real-key-0123456789";

#[derive(Debug, Clone)]
struct Seen {
    path_and_query: String,
    x_api_key: Option<String>,
}

type Handler = dyn Fn(&Seen, usize) -> (u16, Vec<(String, String)>, String) + Send + Sync;

struct Inner {
    handler: Box<Handler>,
    seen: Mutex<Vec<Seen>>,
}

struct Server {
    addr: SocketAddr,
    inner: Arc<Inner>,
    task: tokio::task::JoinHandle<()>,
}

impl Drop for Server {
    fn drop(&mut self) {
        self.task.abort();
    }
}

async fn handle(State(inner): State<Arc<Inner>>, req: Request) -> Response {
    let seen = Seen {
        path_and_query: req
            .uri()
            .path_and_query()
            .map(|p| p.as_str().to_string())
            .unwrap_or_default(),
        x_api_key: req
            .headers()
            .get("x-api-key")
            .and_then(|v| v.to_str().ok())
            .map(str::to_string),
    };
    let n = {
        let mut g = inner.seen.lock().unwrap();
        g.push(seen.clone());
        g.len() - 1
    };
    let (status, headers, body) = (inner.handler)(&seen, n);
    let mut out = (StatusCode::from_u16(status).unwrap(), body).into_response();
    for (k, v) in headers {
        out.headers_mut().insert(
            HeaderName::try_from(k).unwrap(),
            HeaderValue::try_from(v).unwrap(),
        );
    }
    out
}

impl Server {
    async fn start(
        handler: impl Fn(&Seen, usize) -> (u16, Vec<(String, String)>, String) + Send + Sync + 'static,
    ) -> Self {
        let inner = Arc::new(Inner {
            handler: Box::new(handler),
            seen: Mutex::new(vec![]),
        });
        let app = Router::new().fallback(handle).with_state(inner.clone());
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let task = tokio::spawn(async move {
            let _ = axum::serve(listener, app).await;
        });
        Self { addr, inner, task }
    }
    fn url(&self, path: &str) -> url::Url {
        url::Url::parse(&format!("http://{}{path}", self.addr)).unwrap()
    }
    fn seen(&self) -> Vec<Seen> {
        self.inner.seen.lock().unwrap().clone()
    }
}

fn ok(body: &str) -> (u16, Vec<(String, String)>, String) {
    (200, vec![], body.to_string())
}

fn client() -> HttpClient {
    HttpClient::with_policies(
        "test",
        RateLimitConfig {
            max_requests: 10_000,
            window: Duration::from_secs(60),
        },
        RetryPolicy {
            backoff: vec![Duration::from_millis(10)],
            max_retry_after: Duration::from_secs(2),
            request_timeout: Duration::from_secs(5),
            max_redirects: 3,
        },
    )
    .unwrap()
}

fn key() -> Redacted<String> {
    Redacted::new(KEY.to_string())
}

#[tokio::test]
async fn query_credential_reaches_the_same_host_as_auth_param() {
    let server = Server::start(|_, _| ok("{}")).await;
    let k = key();
    let r = client()
        .get_api_with(
            &server.url("/api/x?page=2"),
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap();
    assert_eq!(r.status, 200);
    let seen = server.seen();
    assert_eq!(seen.len(), 1);
    assert!(
        seen[0].path_and_query.contains(&format!("auth={KEY}")),
        "{}",
        seen[0].path_and_query
    );
    assert!(seen[0].path_and_query.contains("page=2"));
    assert_eq!(seen[0].x_api_key, None, "query auth must not add a header");
}

#[tokio::test]
async fn header_credential_is_sent_as_header_only() {
    let server = Server::start(|_, _| ok("{}")).await;
    let k = key();
    client()
        .get_api_with(
            &server.url("/api/x"),
            Some(ApiAuth::Header {
                name: "X-API-Key",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap();
    let seen = server.seen();
    assert_eq!(seen[0].x_api_key.as_deref(), Some(KEY));
    assert!(!seen[0].path_and_query.contains(KEY));
}

#[tokio::test]
async fn malformed_query_credential_is_rejected_without_a_request() {
    let server = Server::start(|_, _| ok("{}")).await;
    for bad in ["", "has space", "new\nline"] {
        let k = Redacted::new(bad.to_string());
        let e = client()
            .get_api_with(
                &server.url("/api/x"),
                Some(ApiAuth::Query {
                    param: "auth",
                    value: &k,
                }),
                &CancellationToken::new(),
            )
            .await
            .unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidApiKey, "{bad:?}");
    }
    assert!(server.seen().is_empty());
}

#[tokio::test]
async fn redirect_to_another_host_is_refused_and_never_sees_the_key() {
    let other = Server::start(|_, _| ok("stolen")).await;
    let target = other.url("/loot").to_string();
    let origin = Server::start(move |_, _| {
        (
            302,
            vec![("location".into(), target.clone())],
            String::new(),
        )
    })
    .await;
    assert_ne!(host_key(&origin.url("/")), host_key(&other.url("/")));
    let k = key();
    let err = client()
        .get_api_with(
            &origin.url("/api/x"),
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::InvalidResponse);
    assert!(other.seen().is_empty(), "second host received a request");
    // The origin only saw the first hop.
    assert_eq!(origin.seen().len(), 1);
    let text = format!("{err} {err:?}");
    assert!(!text.contains(KEY), "{text}");
}

#[tokio::test]
async fn header_credential_is_not_forwarded_on_cross_host_redirect_either() {
    let other = Server::start(|_, _| ok("stolen")).await;
    let target = other.url("/loot").to_string();
    let origin = Server::start(move |_, _| {
        (
            307,
            vec![("location".into(), target.clone())],
            String::new(),
        )
    })
    .await;
    let k = key();
    let _ = client()
        .get_api_with(
            &origin.url("/api/x"),
            Some(ApiAuth::Header {
                name: "X-API-Key",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap_err();
    assert!(other.seen().is_empty());
}

#[tokio::test]
async fn same_host_redirect_is_followed_and_resends_auth_once() {
    let server = Server::start(|seen, _| {
        if seen.path_and_query.starts_with("/old") {
            (
                301,
                vec![("location".into(), "/new?page=3".into())],
                String::new(),
            )
        } else {
            ok("moved")
        }
    })
    .await;
    let k = key();
    let r = client()
        .get_api_with(
            &server.url("/old"),
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap();
    assert_eq!(r.body, b"moved");
    let seen = server.seen();
    assert_eq!(seen.len(), 2);
    assert!(seen[1].path_and_query.starts_with("/new?page=3"));
    for s in &seen {
        assert_eq!(
            s.path_and_query.matches("auth=").count(),
            1,
            "{}",
            s.path_and_query
        );
        assert!(s.path_and_query.contains(KEY));
    }
}

#[tokio::test]
async fn same_host_redirect_chain_is_bounded() {
    let server = Server::start(|_, _| {
        (
            302,
            vec![("location".into(), "/loop".into())],
            String::new(),
        )
    })
    .await;
    let k = key();
    let err = client()
        .get_api_with(
            &server.url("/loop"),
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::InvalidResponse);
    // initial request + max_redirects follow-ups
    assert_eq!(server.seen().len(), 4);
    assert!(!format!("{err} {err:?}").contains(KEY));
}

#[tokio::test]
async fn error_display_and_debug_never_contain_the_key() {
    // 401 from the server.
    let server = Server::start(|seen, _| {
        (
            401,
            vec![],
            format!("rejected {}", seen.path_and_query.len()),
        )
    })
    .await;
    let k = key();
    let err = client()
        .get_api_with(
            &server.url("/api/x"),
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .and_then(|r| r.into_success())
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::InvalidApiKey);
    let text = format!("{err} {err:?} {}", err.detail);
    assert!(!text.contains(KEY), "{text}");

    // Connection failure to a closed port: the transport error must not echo the URL.
    let closed = {
        let l = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        l.local_addr().unwrap()
    };
    let url = url::Url::parse(&format!("http://{closed}/api/x")).unwrap();
    let err = client()
        .get_api_with(
            &url,
            Some(ApiAuth::Query {
                param: "auth",
                value: &k,
            }),
            &CancellationToken::new(),
        )
        .await
        .unwrap_err();
    let text = format!("{err} {err:?} {}", err.detail);
    assert!(!text.contains(KEY), "{text}");
    // And the credential wrapper itself.
    assert!(!format!("{k:?} {k}").contains(KEY));
}

#[tokio::test]
async fn only_quota_headers_are_captured() {
    let server = Server::start(|_, _| {
        (
            200,
            vec![
                ("x-ratelimit-limit".into(), "30".into()),
                ("X-RateLimit-Remaining".into(), "29".into()),
                ("x-ratelimit-reset".into(), "1700000000".into()),
                ("set-cookie".into(), "session=abc".into()),
                ("x-request-id".into(), "r-1".into()),
                ("content-type".into(), "application/json".into()),
            ],
            "{}".into(),
        )
    })
    .await;
    let r = client()
        .get_api_with(&server.url("/api/x"), None, &CancellationToken::new())
        .await
        .unwrap();
    assert_eq!(r.header("x-ratelimit-limit"), Some("30"));
    assert_eq!(r.header("x-ratelimit-remaining"), Some("29"));
    assert_eq!(r.header("x-ratelimit-reset"), Some("1700000000"));
    assert!(
        r.headers
            .iter()
            .all(|(k, _)| k.starts_with("x-ratelimit-") || k == "retry-after"),
        "{:?}",
        r.headers
    );
    assert_eq!(r.header("set-cookie"), None);
    assert_eq!(r.header("x-request-id"), None);
    assert_eq!(r.header("content-type"), None);
}

#[tokio::test]
async fn overlong_quota_header_values_are_dropped() {
    let long = "9".repeat(65);
    let server = Server::start(move |_, _| {
        (
            200,
            vec![("x-ratelimit-limit".into(), long.clone())],
            "{}".into(),
        )
    })
    .await;
    let r = client()
        .get_api_with(&server.url("/api/x"), None, &CancellationToken::new())
        .await
        .unwrap();
    assert_eq!(r.header("x-ratelimit-limit"), None);
}

#[tokio::test]
async fn configure_host_limit_is_applied_to_real_requests() {
    let server = Server::start(|_, _| ok("{}")).await;
    let http = client();
    http.configure_host(
        &host_key(&server.url("/")).to_ascii_uppercase(),
        RateLimitConfig {
            max_requests: 1,
            window: Duration::from_millis(400),
        },
    );
    let cancel = CancellationToken::new();
    let t0 = Instant::now();
    http.get_api_with(&server.url("/a"), None, &cancel)
        .await
        .unwrap();
    let first = t0.elapsed();
    http.get_api_with(&server.url("/b"), None, &cancel)
        .await
        .unwrap();
    let second = t0.elapsed();
    assert!(first < Duration::from_millis(300), "{first:?}");
    assert!(second >= Duration::from_millis(390), "{second:?}");
    assert_eq!(server.seen().len(), 2);
}

#[tokio::test(start_paused = true)]
async fn configure_host_limiter_waits_a_full_window_with_paused_time() {
    let http = client();
    http.configure_host(
        "api.example.test",
        RateLimitConfig {
            max_requests: 2,
            window: Duration::from_secs(60),
        },
    );
    let limiter = http.limiter_for("api.example.test");
    let cancel = CancellationToken::new();
    let t0 = Instant::now();
    limiter.acquire(&cancel).await.unwrap();
    limiter.acquire(&cancel).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::ZERO);
    limiter.acquire(&cancel).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::from_secs(60));
    // Another host keeps the client default (10_000 / minute): no wait.
    let other = http.limiter_for("other.example.test");
    for _ in 0..5 {
        other.acquire(&cancel).await.unwrap();
    }
    assert_eq!(t0.elapsed(), Duration::from_secs(60));
}

fn too_many(retry_after: &str) -> (u16, Vec<(String, String)>, String) {
    (
        429,
        vec![("retry-after".to_string(), retry_after.to_string())],
        "{}".to_string(),
    )
}

#[tokio::test]
async fn long_penalty_window_fails_fast_instead_of_parking_the_next_call() {
    let server = Server::start(|_, _| too_many("120")).await;
    let http = client();
    let cancel = CancellationToken::new();
    let first = http
        .get_api_with(&server.url("/a"), None, &cancel)
        .await
        .unwrap_err();
    assert_eq!(first.kind, ErrorKind::RateLimited);
    let second = tokio::time::timeout(
        Duration::from_secs(2),
        http.get_api_with(&server.url("/b"), None, &cancel),
    )
    .await
    .expect("must not wait inside the limiter")
    .unwrap_err();
    assert_eq!(second.kind, ErrorKind::RateLimited);
    let ms = second.retry_after_ms.unwrap();
    assert!((100_000..=120_000).contains(&ms), "{ms}");
    assert_eq!(server.seen().len(), 1, "no request while blocked");
}

#[tokio::test]
async fn passed_through_429_fails_fast_on_the_next_call_too() {
    let server = Server::start(|_, _| too_many("600")).await;
    let http = client();
    let cancel = CancellationToken::new();
    let r = http
        .get_api_with_429(&server.url("/a"), None, &cancel)
        .await
        .unwrap();
    assert_eq!(r.status, 429);
    assert_eq!(r.header("retry-after"), Some("600"));
    let e = tokio::time::timeout(
        Duration::from_secs(2),
        http.get_api_with_429(&server.url("/b"), None, &cancel),
    )
    .await
    .expect("must not wait inside the limiter")
    .unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(server.seen().len(), 1);
}

#[tokio::test(start_paused = true)]
async fn short_blocks_and_pacing_are_still_awaited() {
    let l = RateLimitConfig {
        max_requests: 10,
        window: Duration::from_secs(60),
    };
    let http = client();
    http.configure_host("short.example.test", l);
    let limiter = http.limiter_for("short.example.test");
    let cancel = CancellationToken::new();
    limiter.block_for(Duration::from_secs(3));
    let t0 = Instant::now();
    limiter.acquire_or_fail_fast(&cancel).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::from_secs(3));
    limiter.block_for(Duration::from_secs(300));
    let e = limiter.acquire_or_fail_fast(&cancel).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(e.retry_after_ms, Some(300_000));
}
