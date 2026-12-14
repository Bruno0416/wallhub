//! Test harness: an in-process Wallhaven-like server plus a bridge wired to it.
#![allow(dead_code)]

use std::collections::HashMap;
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};

use axum::Router;
use axum::extract::Query;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use axum::routing::{get, post};
use engine::domain::model::OAuthClientConfig;
use engine_jni::bridge::{Bridge, InitConfig};
use serde_json::{Value, json};

const SEARCH: &str = include_str!("../../../engine/tests/fixtures/wallhaven/search_page1.json");
const DETAIL: &str = include_str!("../../../engine/tests/fixtures/wallhaven/detail.json");

async fn search(Query(q): Query<HashMap<String, String>>) -> impl IntoResponse {
    if q.get("q").map(String::as_str) == Some("slow") {
        tokio::time::sleep(std::time::Duration::from_secs(30)).await;
    }
    (StatusCode::OK, SEARCH)
}

async fn detail() -> impl IntoResponse {
    (StatusCode::OK, DETAIL)
}

/// 1x1 PNG served for every original.
pub const PNG: &[u8] = &[
    0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
    0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1f, 0x15, 0xc4,
    0x89, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9c, 0x63, 0xf8, 0xff, 0xff, 0x3f,
    0x00, 0x05, 0xfe, 0x02, 0xfe, 0xa7, 0x35, 0x81, 0x84, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4e,
    0x44, 0xae, 0x42, 0x60, 0x82,
];

async fn image() -> impl IntoResponse {
    ([("content-type", "image/png")], PNG)
}

async fn revoke() -> impl IntoResponse {
    (StatusCode::OK, r#"{"success":true}"#)
}

/// Fixture DeviantArt registration with the gate open (no real client id exists).
pub fn deviantart_enabled() -> OAuthClientConfig {
    OAuthClientConfig {
        client_id: "0".into(),
        redirect_uri: "io.github.bruno0416.wallhub:/oauth/deviantart".into(),
        licence_gate_open: true,
        account_testing: false,
    }
}

/// Fixture DeviantArt registration with the licence gate closed and account testing on.
pub fn deviantart_account_testing() -> OAuthClientConfig {
    OAuthClientConfig {
        licence_gate_open: false,
        account_testing: true,
        ..deviantart_enabled()
    }
}

pub struct Harness {
    pub origin: String,
    pub bridge: Arc<Bridge>,
    next_id: AtomicU64,
    // Declared after `bridge` is irrelevant; kept alive for the test duration.
    _server: tokio::runtime::Runtime,
    _dir: tempfile::TempDir,
}

impl Harness {
    /// Production configuration: the DeviantArt gate is closed.
    pub fn new() -> Self {
        Self::with_deviantart(OAuthClientConfig::default())
    }

    pub fn with_deviantart(deviantart: OAuthClientConfig) -> Self {
        let server = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(1)
            .enable_all()
            .build()
            .unwrap();
        let listener = server
            .block_on(tokio::net::TcpListener::bind("127.0.0.1:0"))
            .unwrap();
        let origin = format!("http://{}", listener.local_addr().unwrap());
        let app = Router::new()
            .route("/api/v1/search", get(search))
            .route("/api/v1/w/{id}", get(detail))
            .route("/img/full/{id}", get(image))
            .route("/oauth2/revoke", post(revoke));
        server.spawn(async move {
            let _ = axum::serve(listener, app).await;
        });
        let dir = tempfile::tempdir().unwrap();
        let bridge = Bridge::init(InitConfig {
            data_dir: dir.path().join("data").display().to_string(),
            cache_dir: dir.path().join("cache").display().to_string(),
            user_agent: "engine-jni-test/0".into(),
            debug_base_urls: HashMap::from([
                ("wallhaven".to_string(), origin.clone()),
                ("deviantart".to_string(), origin.clone()),
            ]),
            deviantart,
        })
        .unwrap();
        Self {
            origin,
            bridge: Arc::new(bridge),
            next_id: AtomicU64::new(1),
            _server: server,
            _dir: dir,
        }
    }

    /// Calls a method and returns the raw envelope.
    pub fn envelope(&self, method: &str, payload: Value) -> Value {
        let id = self.next_id.fetch_add(1, Ordering::Relaxed);
        let raw = self.bridge.call(id, method, &payload.to_string());
        serde_json::from_str(&raw).expect("envelope is JSON")
    }

    /// Calls a method and returns the `ok` value, panicking on an error envelope.
    pub fn ok(&self, method: &str, payload: Value) -> Value {
        let e = self.envelope(method, payload);
        match e.get("ok") {
            Some(v) => v.clone(),
            None => panic!("{method} failed: {e}"),
        }
    }

    /// Calls a method and returns the error kind.
    pub fn err_kind(&self, method: &str, payload: Value) -> String {
        let e = self.envelope(method, payload);
        e["err"]["kind"]
            .as_str()
            .unwrap_or_else(|| panic!("{method} unexpectedly succeeded: {e}"))
            .to_string()
    }
}

pub fn default_query() -> Value {
    json!({
        "text": "", "required_tags": [], "excluded_tags": [], "uploader": null, "tag_id": null,
        "similar_to": null, "file_type": null, "categories": [], "ratings": [],
        "sort": "DateAdded", "order": "Descending", "time_range": null, "seed": null,
        "min_resolution": null, "exact_resolutions": [], "ratios": [], "orientation": "Any",
        "color": null, "fit": null
    })
}
