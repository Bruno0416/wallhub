//! Shared helpers for the Wallhaven integration tests: a scripted in-process HTTP server that
//! records requests, fixture loaders and provider/client builders.
#![allow(dead_code)]

use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use axum::Router;
use axum::extract::{Request, State};
use axum::http::{HeaderName, HeaderValue, StatusCode};
use axum::response::{IntoResponse, Response};
use engine::data::providers::wallhaven::WallhavenProvider;
use engine::infrastructure::net::{HttpClient, RateLimitConfig, RetryPolicy};
use engine::runtime::CredentialStore;

pub fn fixture(name: &str) -> String {
    let path = format!(
        "{}/tests/fixtures/wallhaven/{name}",
        env!("CARGO_MANIFEST_DIR")
    );
    std::fs::read_to_string(&path).unwrap_or_else(|e| panic!("fixture {path}: {e}"))
}

#[derive(Debug, Clone)]
pub struct Req {
    pub path_and_query: String,
    pub api_key: Option<String>,
}

#[derive(Debug, Clone)]
pub struct Resp {
    pub status: u16,
    pub body: String,
    pub headers: Vec<(String, String)>,
    pub delay_ms: u64,
}

impl Resp {
    pub fn json(status: u16, body: impl Into<String>) -> Self {
        Self {
            status,
            body: body.into(),
            headers: Vec::new(),
            delay_ms: 0,
        }
    }
    pub fn with_header(mut self, k: &str, v: &str) -> Self {
        self.headers.push((k.into(), v.into()));
        self
    }
    pub fn delayed(mut self, ms: u64) -> Self {
        self.delay_ms = ms;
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
    let r = Req {
        path_and_query: req
            .uri()
            .path_and_query()
            .map(|p| p.as_str().to_string())
            .unwrap_or_default(),
        api_key: req
            .headers()
            .get("x-api-key")
            .and_then(|v| v.to_str().ok())
            .map(str::to_string),
    };
    let n = {
        let mut g = inner.requests.lock().unwrap();
        g.push(r.clone());
        g.len() - 1
    };
    let resp = (inner.handler)(&r, n);
    if resp.delay_ms > 0 {
        tokio::time::sleep(Duration::from_millis(resp.delay_ms)).await;
    }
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

/// Fast policies so retry tests run in milliseconds; the limiter is effectively off.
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
            request_timeout: Duration::from_millis(300),
            max_redirects: 3,
        },
    )
    .unwrap()
}

pub fn provider_for(
    server: &TestServer,
    creds: &CredentialStore,
    http: HttpClient,
) -> WallhavenProvider {
    WallhavenProvider::new(http, creds.clone(), Some(&server.origin())).unwrap()
}
