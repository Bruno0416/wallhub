//! Shared helpers for the DeviantArt tests: a scripted in-process server that records every
//! request (method, path, `Authorization` header, form body), fixtures, a controllable clock and
//! provider builders. No live network.
#![allow(dead_code)]

use std::collections::HashMap;
use std::io;
use std::net::SocketAddr;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use axum::Router;
use axum::body::to_bytes;
use axum::extract::{Request, State};
use axum::http::{HeaderName, HeaderValue, StatusCode};
use axum::response::{IntoResponse, Response};
use engine::data::providers::deviantart::{Clock, DeviantArtProvider};
use engine::domain::model::{OAuthClientConfig, OAuthTokens};
use engine::infrastructure::net::{HttpClient, RateLimitConfig, RetryPolicy};

pub const CLIENT_ID: &str = "0";
pub const REDIRECT: &str = "io.github.bruno0416.wallhub:/oauth/deviantart";
pub const ACCESS: &str = "test-access-000";
pub const REFRESH: &str = "test-refresh-000";
pub const NEW_ACCESS: &str = "test-access-111";
/// Fixed "now" of the test clock (2026-12-12T00:00:00Z).
pub const T0: i64 = 1_796_947_200_000;

pub fn fixture(name: &str) -> String {
    let path = format!(
        "{}/tests/fixtures/deviantart/{name}",
        env!("CARGO_MANIFEST_DIR")
    );
    std::fs::read_to_string(&path).unwrap_or_else(|e| panic!("fixture {path}: {e}"))
}

/// The first deviation of `browse_page1.json`, as `/deviation/{id}` returns it.
pub fn single_deviation() -> String {
    let v: serde_json::Value = serde_json::from_str(&fixture("browse_page1.json")).unwrap();
    v["results"][0].to_string()
}

pub fn token_body(access: &str, refresh: Option<&str>) -> String {
    let mut v = serde_json::json!({
        "expires_in": 3600, "status": "success", "access_token": access,
        "token_type": "Bearer", "scope": "basic browse"
    });
    if let Some(r) = refresh {
        v["refresh_token"] = serde_json::json!(r);
    }
    v.to_string()
}

pub fn config() -> OAuthClientConfig {
    OAuthClientConfig {
        client_id: CLIENT_ID.into(),
        redirect_uri: REDIRECT.into(),
        licence_gate_open: true,
        account_testing: false,
    }
}

pub fn tokens(expires_at_ms: i64) -> OAuthTokens {
    OAuthTokens {
        access_token: ACCESS.into(),
        refresh_token: Some(REFRESH.into()),
        expires_at_ms,
        scope: "basic browse".into(),
        username: Some("someone".into()),
    }
}

#[derive(Debug, Clone)]
pub struct Req {
    pub method: String,
    pub path_and_query: String,
    pub authorization: Option<String>,
    pub body: String,
}

impl Req {
    pub fn path(&self) -> &str {
        self.path_and_query
            .split('?')
            .next()
            .unwrap_or(&self.path_and_query)
    }

    pub fn query(&self) -> HashMap<String, String> {
        url::Url::parse(&format!("http://x{}", self.path_and_query))
            .unwrap()
            .query_pairs()
            .into_owned()
            .collect()
    }

    pub fn form(&self) -> HashMap<String, String> {
        url::form_urlencoded::parse(self.body.as_bytes())
            .into_owned()
            .collect()
    }
}

#[derive(Debug, Clone)]
pub struct Resp {
    pub status: u16,
    pub body: Vec<u8>,
    pub headers: Vec<(String, String)>,
}

impl Resp {
    pub fn json(status: u16, body: impl Into<String>) -> Self {
        Self {
            status,
            body: body.into().into_bytes(),
            headers: vec![("content-type".into(), "application/json".into())],
        }
    }
    pub fn ok(fixture_name: &str) -> Self {
        Self::json(200, fixture(fixture_name))
    }
    pub fn bytes(status: u16, content_type: &str, body: &[u8]) -> Self {
        Self {
            status,
            body: body.to_vec(),
            headers: vec![("content-type".into(), content_type.into())],
        }
    }
    pub fn with_header(mut self, k: &str, v: &str) -> Self {
        self.headers.push((k.into(), v.into()));
        self
    }
}

type Handler = dyn Fn(&Req, usize) -> Resp + Send + Sync;

struct Inner {
    handler: Box<Handler>,
    requests: Mutex<Vec<Req>>,
}

pub struct TestServer {
    pub addr: SocketAddr,
    inner: Arc<Inner>,
    task: tokio::task::JoinHandle<()>,
}

impl Drop for TestServer {
    fn drop(&mut self) {
        self.task.abort();
    }
}

async fn handle(State(inner): State<Arc<Inner>>, req: Request) -> Response {
    let method = req.method().to_string();
    let path_and_query = req
        .uri()
        .path_and_query()
        .map(|p| p.as_str().to_string())
        .unwrap_or_default();
    let authorization = req
        .headers()
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .map(str::to_string);
    let body = to_bytes(req.into_body(), 1 << 20).await.unwrap_or_default();
    let r = Req {
        method,
        path_and_query,
        authorization,
        body: String::from_utf8_lossy(&body).into_owned(),
    };
    let n = {
        let mut g = inner.requests.lock().unwrap();
        g.push(r.clone());
        g.len() - 1
    };
    let resp = (inner.handler)(&r, n);
    let mut out = (
        StatusCode::from_u16(resp.status).unwrap_or(StatusCode::OK),
        resp.body,
    )
        .into_response();
    for (k, v) in resp.headers {
        if let (Ok(k), Ok(v)) = (HeaderName::try_from(k), HeaderValue::try_from(v)) {
            out.headers_mut().insert(k, v);
        }
    }
    out
}

impl TestServer {
    /// `handler(request, zero_based_request_index)` scripts every response.
    pub async fn start(handler: impl Fn(&Req, usize) -> Resp + Send + Sync + 'static) -> Self {
        let inner = Arc::new(Inner {
            handler: Box::new(handler),
            requests: Mutex::new(Vec::new()),
        });
        let app = Router::new().fallback(handle).with_state(inner.clone());
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let task = tokio::spawn(async move {
            let _ = axum::serve(listener, app).await;
        });
        Self { addr, inner, task }
    }

    pub fn origin(&self) -> String {
        format!("http://{}", self.addr)
    }

    pub fn requests(&self) -> Vec<Req> {
        self.inner.requests.lock().unwrap().clone()
    }
}

/// Test clock starting at [`T0`]; `advance` moves it.
#[derive(Clone)]
pub struct TestClock(Arc<AtomicI64>);

impl TestClock {
    pub fn new() -> Self {
        Self(Arc::new(AtomicI64::new(T0)))
    }
    pub fn now(&self) -> i64 {
        self.0.load(Ordering::SeqCst)
    }
    pub fn advance(&self, ms: i64) {
        self.0.fetch_add(ms, Ordering::SeqCst);
    }
    pub fn clock(&self) -> Clock {
        let c = self.0.clone();
        Arc::new(move || c.load(Ordering::SeqCst))
    }
}

/// Fast policies so retry tests run in milliseconds.
pub fn fast_http() -> HttpClient {
    HttpClient::with_policies(
        "test",
        RateLimitConfig {
            max_requests: 10_000,
            window: Duration::from_secs(60),
        },
        RetryPolicy {
            backoff: vec![Duration::from_millis(10), Duration::from_millis(20)],
            max_retry_after: Duration::from_secs(2),
            request_timeout: Duration::from_millis(1500),
            max_redirects: 3,
        },
    )
    .unwrap()
}

pub fn provider(server: &TestServer, clock: &TestClock) -> DeviantArtProvider {
    DeviantArtProvider::new(
        fast_http(),
        &config(),
        Some(&server.origin()),
        clock.clock(),
    )
    .unwrap()
}

/// Collects every tracing event (any level) of the current thread into a string.
#[derive(Clone, Default)]
pub struct LogCapture(Arc<Mutex<Vec<u8>>>);

impl LogCapture {
    pub fn text(&self) -> String {
        String::from_utf8_lossy(&self.0.lock().unwrap()).into_owned()
    }

    pub fn install(&self) -> tracing::subscriber::DefaultGuard {
        let sub = tracing_subscriber::fmt()
            .with_writer(self.clone())
            .with_max_level(tracing::Level::TRACE)
            .with_ansi(false)
            .finish();
        tracing::subscriber::set_default(sub)
    }
}

impl io::Write for LogCapture {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        self.0.lock().unwrap().extend_from_slice(buf);
        Ok(buf.len())
    }
    fn flush(&mut self) -> io::Result<()> {
        Ok(())
    }
}

impl<'a> tracing_subscriber::fmt::MakeWriter<'a> for LogCapture {
    type Writer = LogCapture;
    fn make_writer(&'a self) -> Self::Writer {
        self.clone()
    }
}
