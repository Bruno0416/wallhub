//! Shared helpers for the Alpha Coders integration tests: a scripted in-process HTTP server that
//! records requests (including the `auth` query parameter), fixture loaders, a tracing capture
//! and provider/client builders.
#![allow(dead_code)]

use std::io;
use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use axum::Router;
use axum::extract::{Request, State};
use axum::http::{HeaderName, HeaderValue, StatusCode};
use axum::response::{IntoResponse, Response};
use engine::data::providers::alpha_coders::AlphaCodersProvider;
use engine::infrastructure::net::{HttpClient, RateLimitConfig, RetryPolicy};
use engine::runtime::CredentialStore;

pub const KEY: &str = "TESTKEY-not-a-real-alpha-key-0123456789";

pub fn fixture(name: &str) -> String {
    let path = format!(
        "{}/tests/fixtures/alpha_coders/{name}",
        env!("CARGO_MANIFEST_DIR")
    );
    std::fs::read_to_string(&path).unwrap_or_else(|e| panic!("fixture {path}: {e}"))
}

#[derive(Debug, Clone)]
pub struct Req {
    pub path_and_query: String,
    /// Value of the `auth` query parameter, if any.
    pub auth: Option<String>,
    /// Any request header carrying the key (the key must never travel as a header).
    pub key_in_header: bool,
}

impl Req {
    pub fn path(&self) -> &str {
        self.path_and_query
            .split('?')
            .next()
            .unwrap_or(&self.path_and_query)
    }

    /// The query string without the `auth` pair, as `name=value&...`.
    pub fn query_without_auth(&self) -> String {
        self.path_and_query
            .split_once('?')
            .map(|(_, q)| {
                q.split('&')
                    .filter(|p| !p.starts_with("auth="))
                    .collect::<Vec<_>>()
                    .join("&")
            })
            .unwrap_or_default()
    }
}

#[derive(Debug, Clone)]
pub struct Resp {
    pub status: u16,
    pub body: String,
    pub headers: Vec<(String, String)>,
}

impl Resp {
    pub fn json(status: u16, body: impl Into<String>) -> Self {
        Self {
            status,
            body: body.into(),
            headers: Vec::new(),
        }
    }
    pub fn ok(fixture_name: &str) -> Self {
        Self::json(200, fixture(fixture_name))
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
    let path_and_query = req
        .uri()
        .path_and_query()
        .map(|p| p.as_str().to_string())
        .unwrap_or_default();
    let auth = url::Url::parse(&format!("http://x{path_and_query}"))
        .ok()
        .and_then(|u| {
            u.query_pairs()
                .find(|(k, _)| k == "auth")
                .map(|(_, v)| v.into_owned())
        });
    let key_in_header = req
        .headers()
        .iter()
        .any(|(_, v)| v.to_str().is_ok_and(|v| v.contains("TESTKEY")));
    let r = Req {
        path_and_query,
        auth,
        key_in_header,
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
            request_timeout: Duration::from_millis(500),
            max_redirects: 3,
        },
    )
    .unwrap()
}

pub fn creds_with_key() -> CredentialStore {
    let c = CredentialStore::default();
    c.set("alpha-coders", Some(KEY.to_string()));
    c
}

pub fn provider_for(
    server: &TestServer,
    creds: &CredentialStore,
    http: HttpClient,
) -> AlphaCodersProvider {
    AlphaCodersProvider::new(http, creds.clone(), Some(&server.origin())).unwrap()
}

/// Collects every tracing event (any level) of the current thread into a string.
#[derive(Clone, Default)]
pub struct LogCapture(Arc<Mutex<Vec<u8>>>);

impl LogCapture {
    pub fn text(&self) -> String {
        String::from_utf8_lossy(&self.0.lock().unwrap()).into_owned()
    }

    /// Installs the subscriber for the current thread; keep the guard alive for the test.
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
