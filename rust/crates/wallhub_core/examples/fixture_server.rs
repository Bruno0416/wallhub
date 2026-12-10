//! Local Wallhaven fixture server for emulator smoke tests (never part of release builds).
//!
//! Usage: `cargo run -p wallhub_core --example fixture_server -- [PORT]` (or `FIXTURE_PORT`,
//! default 8787). Point the app at it with the debug base-URL override
//! `http://10.0.2.2:PORT` (Android emulator) or `http://127.0.0.1:PORT`.
//!
//! Serves the recorded fixtures under `tests/fixtures/wallhaven/`:
//! - `GET /api/v1/search`: 5 pages of 24 distinct items (ids suffixed with the page number);
//!   `sorting=random` echoes a seed, `ratios=portrait` serves the portrait fixture, `q=empty`
//!   returns no results.
//! - `GET /api/v1/w/<id>`: the detail fixture with the requested id.
//! - `GET /api/v1/settings`: 200 for the key `fixture-key`, 401 otherwise.
//! - `GET /img/<kind>/<id>`: generated PNG bytes (thumbnail, preview or original sizes).
//!
//! Image URLs inside the JSON are rewritten to this server's origin, taken from the Host header.

use std::collections::HashMap;

use axum::Router;
use axum::extract::{Path, Query};
use axum::http::{HeaderMap, StatusCode, header};
use axum::response::{IntoResponse, Response};
use axum::routing::get;
use serde_json::{Value, json};

const PAGE1: &str = include_str!("../tests/fixtures/wallhaven/search_page1.json");
const RANDOM: &str = include_str!("../tests/fixtures/wallhaven/search_random.json");
const PORTRAIT: &str = include_str!("../tests/fixtures/wallhaven/search_portrait.json");
const DETAIL: &str = include_str!("../tests/fixtures/wallhaven/detail.json");
const LAST_PAGE: u64 = 5;

fn origin(headers: &HeaderMap) -> String {
    let host = headers
        .get(header::HOST)
        .and_then(|h| h.to_str().ok())
        .unwrap_or("127.0.0.1");
    format!("http://{host}")
}

fn rewrite_item(item: &mut Value, origin: &str, suffix: &str) {
    let base = item["id"].as_str().unwrap_or("x").to_string();
    item["id"] = json!(format!("{base}{suffix}"));
    item["url"] = json!(format!("https://wallhaven.cc/w/{base}{suffix}"));
    item["path"] = json!(format!("{origin}/img/full/{base}"));
    item["thumbs"] = json!({
        "large": format!("{origin}/img/large/{base}"),
        "original": format!("{origin}/img/orig/{base}"),
        "small": format!("{origin}/img/small/{base}"),
    });
}

async fn search(headers: HeaderMap, Query(q): Query<HashMap<String, String>>) -> Response {
    let origin = origin(&headers);
    let page: u64 = q
        .get("page")
        .and_then(|p| p.parse().ok())
        .unwrap_or(1)
        .max(1);
    let source = if q.get("sorting").map(String::as_str) == Some("random") {
        RANDOM
    } else if q.get("ratios").map(String::as_str) == Some("portrait") {
        PORTRAIT
    } else {
        PAGE1
    };
    let Ok(mut doc) = serde_json::from_str::<Value>(source) else {
        return StatusCode::INTERNAL_SERVER_ERROR.into_response();
    };
    let suffix = if page > 1 {
        format!("p{page}")
    } else {
        String::new()
    };
    let empty = q.get("q").map(String::as_str) == Some("empty") || page > LAST_PAGE;
    if let Some(items) = doc["data"].as_array_mut() {
        if empty {
            items.clear();
        }
        for item in items.iter_mut() {
            rewrite_item(item, &origin, &suffix);
        }
    }
    doc["meta"]["current_page"] = json!(page);
    doc["meta"]["last_page"] = json!(LAST_PAGE);
    doc["meta"]["total"] = json!(if empty { 0 } else { LAST_PAGE * 24 });
    axum::Json(doc).into_response()
}

async fn detail(headers: HeaderMap, Path(id): Path<String>) -> Response {
    let origin = origin(&headers);
    let Ok(mut doc) = serde_json::from_str::<Value>(DETAIL) else {
        return StatusCode::INTERNAL_SERVER_ERROR.into_response();
    };
    rewrite_item(&mut doc["data"], &origin, "");
    doc["data"]["id"] = json!(id);
    doc["data"]["url"] = json!(format!("https://wallhaven.cc/w/{id}"));
    axum::Json(doc).into_response()
}

async fn settings(headers: HeaderMap) -> Response {
    match headers.get("x-api-key").and_then(|v| v.to_str().ok()) {
        Some("fixture-key") => axum::Json(json!({"data": {"per_page": "24"}})).into_response(),
        _ => (
            StatusCode::UNAUTHORIZED,
            axum::Json(json!({"error": "Unauthorized"})),
        )
            .into_response(),
    }
}

fn crc32(data: &[u8]) -> u32 {
    let mut crc = 0xFFFF_FFFFu32;
    for &b in data {
        crc ^= u32::from(b);
        for _ in 0..8 {
            crc = if crc & 1 != 0 {
                (crc >> 1) ^ 0xEDB8_8320
            } else {
                crc >> 1
            };
        }
    }
    !crc
}

fn chunk(out: &mut Vec<u8>, kind: &[u8; 4], data: &[u8]) {
    out.extend_from_slice(&(data.len() as u32).to_be_bytes());
    let mut body = kind.to_vec();
    body.extend_from_slice(data);
    out.extend_from_slice(&body);
    out.extend_from_slice(&crc32(&body).to_be_bytes());
}

/// Uncompressed (stored-deflate) RGB PNG with a diagonal gradient tinted by `seed`.
fn png(w: u32, h: u32, seed: u32) -> Vec<u8> {
    let mut raw = Vec::with_capacity(((w * 3 + 1) * h) as usize);
    for y in 0..h {
        raw.push(0);
        for x in 0..w {
            let t = (x * 255 / w + y * 255 / h) / 2;
            raw.push(((seed >> 16) as u8 / 2).saturating_add(t as u8 / 2));
            raw.push(((seed >> 8) as u8 / 2).saturating_add(t as u8 / 2));
            raw.push((seed as u8 / 2).saturating_add(t as u8 / 2));
        }
    }
    let mut z = vec![0x78, 0x01];
    let mut chunks = raw.chunks(65_535).peekable();
    while let Some(c) = chunks.next() {
        z.push(u8::from(chunks.peek().is_none()));
        z.extend_from_slice(&(c.len() as u16).to_le_bytes());
        z.extend_from_slice(&(!(c.len() as u16)).to_le_bytes());
        z.extend_from_slice(c);
    }
    let (mut a, mut b) = (1u32, 0u32);
    for &v in &raw {
        a = (a + u32::from(v)) % 65_521;
        b = (b + a) % 65_521;
    }
    z.extend_from_slice(&((b << 16) | a).to_be_bytes());
    let mut out = b"\x89PNG\r\n\x1a\n".to_vec();
    let mut ihdr = Vec::new();
    ihdr.extend_from_slice(&w.to_be_bytes());
    ihdr.extend_from_slice(&h.to_be_bytes());
    ihdr.extend_from_slice(&[8, 2, 0, 0, 0]);
    chunk(&mut out, b"IHDR", &ihdr);
    chunk(&mut out, b"IDAT", &z);
    chunk(&mut out, b"IEND", &[]);
    out
}

async fn image(Path((kind, id)): Path<(String, String)>) -> Response {
    let seed = id.bytes().fold(2_166_136_261u32, |h, b| {
        (h ^ u32::from(b)).wrapping_mul(16_777_619)
    });
    let (w, h) = match kind.as_str() {
        "small" => (150, 100),
        "large" => (300, 200),
        "orig" => (480, 300),
        _ => (640, 400),
    };
    ([(header::CONTENT_TYPE, "image/png")], png(w, h, seed)).into_response()
}

#[tokio::main]
async fn main() {
    let port = std::env::args()
        .nth(1)
        .or_else(|| std::env::var("FIXTURE_PORT").ok())
        .and_then(|p| p.parse::<u16>().ok())
        .unwrap_or(8787);
    let app = Router::new()
        .route("/api/v1/search", get(search))
        .route("/api/v1/w/{id}", get(detail))
        .route("/api/v1/settings", get(settings))
        .route("/img/{kind}/{id}", get(image));
    let listener = match tokio::net::TcpListener::bind(("0.0.0.0", port)).await {
        Ok(l) => l,
        Err(e) => {
            eprintln!("cannot bind port {port}: {e}");
            std::process::exit(1);
        }
    };
    println!("wallhaven fixture server on 0.0.0.0:{port}");
    if let Err(e) = axum::serve(listener, app).await {
        eprintln!("server error: {e}");
        std::process::exit(1);
    }
}
