//! Local Wallhaven fixture server for emulator smoke tests (never part of release builds).
//!
//! Usage: `cargo run -p engine --example fixture_server -- [PORT]` (or `FIXTURE_PORT`,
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
//! Alpha Coders (`base_url_overrides["alpha-coders"]`), recorded under `tests/fixtures/alpha_coders/`;
//! the key is the `auth` query parameter and must be `fixture-key`, otherwise the API answers
//! HTTP 200 `{"error":"invalid_auth","success":false}` like the real one:
//! - `GET /4.0/contents`, `/4.0/tags/<id>`, `/4.0/search?term=`: 5 pages of 30 items
//!   (`content_type=wallpaper` serves the desktop fixture, otherwise the mobile one); page 6 is
//!   `invalid_page`; `term=empty` returns no items, `term=dayquota` / `term=minutequota` return
//!   the matching `rate_limit` errors.
//! - `GET /4.0/random`: one batch of 30. `GET /4.0/contents/<id>`: the detail fixture.
//! - `GET /4.0/tags?term=`: the tag suggestions fixture. `GET /4.0/query-count`: personal tier.
//!
//! Image URLs inside the JSON are rewritten to this server's origin, taken from the Host header.
//!
//! Gallery mode (`FIXTURE_GALLERY=<dir>`), used for store screenshots: listings, searches and
//! details of both providers are built from `<dir>/gallery.json` (images the project has the right
//! to publish, each with its author, licence and source page) instead of the recorded items, and
//! `GET /gallery/<size>/<file>` serves `<dir>/<size>/<file>` (`small`, `large`, `full`). A text
//! query or a colour picks the matching theme (`mountain`, `nature`, `sunset`); the uploader shown
//! is the image's author. The recorded fixtures stay untouched for the smoke tests.

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::OnceLock;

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
const ALPHA_MOBILE: &str = include_str!("../tests/fixtures/alpha_coders/mobile.json");
const ALPHA_DESKTOP: &str = include_str!("../tests/fixtures/alpha_coders/desktop.json");
const ALPHA_DETAIL: &str = include_str!("../tests/fixtures/alpha_coders/detail.json");
const ALPHA_TAGS: &str = include_str!("../tests/fixtures/alpha_coders/tags.json");
const ALPHA_QUERY_COUNT: &str = include_str!("../tests/fixtures/alpha_coders/query_count.json");
const ALPHA_KEY: &str = "fixture-key";
const ALPHA_PAGE_SIZE: usize = 30;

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

// ---- Gallery mode ---------------------------------------------------------------------------

struct Gallery {
    dir: PathBuf,
    items: Vec<Value>,
}

static GALLERY: OnceLock<Option<Gallery>> = OnceLock::new();

fn gallery() -> Option<&'static Gallery> {
    GALLERY
        .get_or_init(|| {
            let dir = PathBuf::from(std::env::var("FIXTURE_GALLERY").ok()?);
            let text = std::fs::read_to_string(dir.join("gallery.json")).ok()?;
            let doc: Value = serde_json::from_str(&text).ok()?;
            let items = doc["items"].as_array()?.clone();
            Some(Gallery { dir, items })
        })
        .as_ref()
}

/// Theme for a hex colour: warm hues are sunsets, greens nature, the rest mountains.
fn colour_theme(hex: &str) -> &'static str {
    let v =
        u32::from_str_radix(hex.trim_start_matches('#').get(..6).unwrap_or("0"), 16).unwrap_or(0);
    let (r, g, b) = ((v >> 16) & 0xff, (v >> 8) & 0xff, v & 0xff);
    if r >= g && r > b {
        "sunset"
    } else if g > r && g >= b {
        "nature"
    } else {
        "mountain"
    }
}

/// Indexes (into the gallery) matching a text query or a colour, else every image.
fn gallery_pick(g: &Gallery, text: Option<&str>, colour: Option<&str>) -> Vec<usize> {
    let text = text.unwrap_or("").to_lowercase();
    let theme = if text.contains("mountain") {
        Some("mountain")
    } else if ["nature", "fern", "forest", "green", "leaf"]
        .iter()
        .any(|w| text.contains(w))
    {
        Some("nature")
    } else if text.contains("sunset") || text.contains("orange") {
        Some("sunset")
    } else {
        colour
            .and_then(|c| c.split(',').next())
            .filter(|c| !c.is_empty())
            .map(colour_theme)
    };
    let all: Vec<usize> = (0..g.items.len()).collect();
    match theme {
        Some(t) => all
            .into_iter()
            .filter(|&i| g.items[i]["theme"].as_str() == Some(t))
            .collect(),
        None => all,
    }
}

fn gallery_urls(origin: &str, item: &Value) -> (String, String, String) {
    let file = item["file"].as_str().unwrap_or("");
    (
        format!("{origin}/gallery/small/{file}"),
        format!("{origin}/gallery/large/{file}"),
        format!("{origin}/gallery/full/{file}"),
    )
}

/// Byte size of the full image, declared like the providers do (downloads verify it).
fn gallery_size(g: &Gallery, item: &Value) -> u64 {
    let file = item["file"].as_str().unwrap_or("");
    std::fs::metadata(g.dir.join("full").join(file)).map_or(0, |m| m.len())
}

fn theme_tag(item: &Value, id: u64) -> Value {
    let theme = item["theme"].as_str().unwrap_or("nature");
    let name = format!("{}{}", theme[..1].to_uppercase(), &theme[1..]);
    json!({"id": id, "name": name, "alias": "", "category_id": 1, "category": "Nature",
           "purity": "sfw", "created_at": "2026-12-14 00:00:00"})
}

/// A Wallhaven item for gallery image `index`, built on the recorded item's shape.
fn wallhaven_gallery_item(
    template: &Value,
    g: &Gallery,
    index: usize,
    suffix: &str,
    origin: &str,
) -> Value {
    let item = &g.items[index];
    let mut out = template.clone();
    let id = format!("{}{suffix}", item["id"].as_str().unwrap_or("g00"));
    let (small, large, full) = gallery_urls(origin, item);
    out["id"] = json!(id);
    out["url"] = json!(format!("https://wallhaven.cc/w/{id}"));
    out["short_url"] = json!(format!("https://whvn.cc/{id}"));
    out["source"] = item["source_page"].clone();
    out["purity"] = json!("sfw");
    out["category"] = json!("general");
    out["dimension_x"] = item["width"].clone();
    out["dimension_y"] = item["height"].clone();
    out["resolution"] = json!(format!("{}x{}", item["width"], item["height"]));
    out["ratio"] = json!("0.56");
    out["file_type"] = json!("image/jpeg");
    out["file_size"] = json!(gallery_size(g, item));
    out["colors"] = item["colors"].clone();
    out["path"] = json!(full);
    out["thumbs"] = json!({"large": large, "original": full, "small": small});
    out["views"] = json!(1200 + index * 37);
    out["favorites"] = json!(40 + index * 3);
    out
}

fn gallery_index_of(g: &Gallery, id: &str) -> Option<usize> {
    let base = id.get(..3)?;
    g.items.iter().position(|i| i["id"].as_str() == Some(base))
}

async fn gallery_image(Path((size, file)): Path<(String, String)>) -> Response {
    let Some(g) = gallery() else {
        return StatusCode::NOT_FOUND.into_response();
    };
    let safe = |s: &str| {
        !s.is_empty()
            && s.chars()
                .all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-')
            && !s.contains("..")
    };
    if !["small", "large", "full"].contains(&size.as_str()) || !safe(&file) {
        return StatusCode::NOT_FOUND.into_response();
    }
    match std::fs::read(g.dir.join(&size).join(&file)) {
        Ok(bytes) => ([(header::CONTENT_TYPE, "image/jpeg")], bytes).into_response(),
        Err(_) => StatusCode::NOT_FOUND.into_response(),
    }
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
    if let Some(g) = gallery() {
        let template = doc["data"][0].clone();
        let picked = if empty {
            Vec::new()
        } else {
            gallery_pick(
                g,
                q.get("q").map(String::as_str),
                q.get("colors").map(String::as_str),
            )
        };
        doc["data"] = Value::Array(
            picked
                .iter()
                .map(|&i| wallhaven_gallery_item(&template, g, i, &suffix, &origin))
                .collect(),
        );
    } else if let Some(items) = doc["data"].as_array_mut() {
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
    if let (Some(g), Some(index)) = (gallery(), gallery().and_then(|g| gallery_index_of(g, &id))) {
        let suffix = id.get(3..).unwrap_or("").to_string();
        let mut data = wallhaven_gallery_item(&doc["data"], g, index, &suffix, &origin);
        let item = &g.items[index];
        let (small, ..) = gallery_urls(&origin, item);
        data["uploader"] = json!({
            "username": item["author"],
            "group": "User",
            "avatar": {"200px": small, "128px": small, "32px": small, "20px": small},
        });
        data["tags"] = json!([theme_tag(item, 9000 + index as u64)]);
        doc["data"] = data;
        return axum::Json(doc).into_response();
    }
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

// ---- Alpha Coders ---------------------------------------------------------------------------

fn alpha_error(error: &str, window: Option<&str>) -> Response {
    let mut doc = json!({"error": error, "success": false});
    if let Some(w) = window {
        doc["window"] = json!(w);
    }
    axum::Json(doc).into_response()
}

fn alpha_authorised(q: &HashMap<String, String>) -> bool {
    q.get("auth").map(String::as_str) == Some(ALPHA_KEY)
}

fn alpha_rewrite(item: &mut Value, origin: &str, id: u64) {
    item["content_id"] = json!(id);
    item["url_page"] = json!(format!("https://alphacoders.com/wallpapers/view/{id}"));
    item["src"] = json!(format!("{origin}/img/full/a{id}"));
    item["thumb"] = json!(format!("{origin}/img/large/a{id}"));
    item["thumb_350"] = json!(format!("{origin}/img/large/a{id}"));
    item["thumb_800"] = json!(format!("{origin}/img/orig/a{id}"));
    item["thumb_1920"] = json!(format!("{origin}/img/orig/a{id}"));
    item["file_type"] = json!("png");
    item["md5_checksum"] = json!(format!("{id:032x}"));
}

/// An Alpha Coders item for gallery image `index`; the id encodes the index for the detail route.
fn alpha_gallery_item(
    template: &Value,
    g: &Gallery,
    index: usize,
    page: u64,
    origin: &str,
) -> Value {
    let item = &g.items[index];
    let id = 9_000_000 + page * 1000 + index as u64;
    let mut out = template.clone();
    alpha_rewrite(&mut out, origin, id);
    let (_, large, full) = gallery_urls(origin, item);
    out["src"] = json!(full);
    out["thumb"] = json!(large);
    out["thumb_350"] = json!(large);
    out["thumb_800"] = json!(large);
    out["thumb_1920"] = json!(full);
    out["file_type"] = json!("jpg");
    out["file_size"] = json!(gallery_size(g, item));
    out["content_type"] = json!("mobile_wallpaper");
    out["width"] = item["width"].clone();
    out["height"] = item["height"].clone();
    out["name"] = item["title"].clone();
    out["alt_text"] = item["title"].clone();
    out["submitted_by"] = json!({"id": 1, "name": item["author"], "url": item["source_page"]});
    let tag = theme_tag(item, 9000 + index as u64);
    out["tags"] = json!([{"id": tag["id"], "name": tag["name"], "slug": item["theme"]}]);
    out["view_count"] = json!(1200 + index * 37);
    out["favorite_count"] = json!(40 + index * 3);
    out
}

/// 30 distinct still items for `page` (the recorded sets are cycled; video items are skipped).
fn alpha_items(q: &HashMap<String, String>, origin: &str, page: u64) -> Vec<Value> {
    let source = if q.get("content_type").map(String::as_str) == Some("wallpaper") {
        ALPHA_DESKTOP
    } else {
        ALPHA_MOBILE
    };
    let doc: Value = serde_json::from_str(source).unwrap_or(Value::Null);
    if let Some(g) = gallery() {
        let Some(template) = doc["contents"].as_array().and_then(|a| a.first()).cloned() else {
            return Vec::new();
        };
        return gallery_pick(g, q.get("term").map(String::as_str), None)
            .into_iter()
            .map(|i| alpha_gallery_item(&template, g, i, page, origin))
            .collect();
    }
    let stills: Vec<Value> = doc["contents"]
        .as_array()
        .map(|a| {
            a.iter()
                .filter(|i| i["file_type"].as_str() != Some("mp4"))
                .cloned()
                .collect()
        })
        .unwrap_or_default();
    if stills.is_empty() {
        return Vec::new();
    }
    (0..ALPHA_PAGE_SIZE)
        .map(|i| {
            let mut item = stills[i % stills.len()].clone();
            alpha_rewrite(&mut item, origin, 9_000_000 + page * 100 + i as u64);
            item
        })
        .collect()
}

async fn alpha_listing(
    headers: HeaderMap,
    Query(q): Query<HashMap<String, String>>,
    random: bool,
) -> Response {
    if !alpha_authorised(&q) {
        return alpha_error("invalid_auth", None);
    }
    match q.get("term").map(String::as_str) {
        Some("dayquota") => return alpha_error("rate_limit", Some("day")),
        Some("minutequota") => return alpha_error("rate_limit", Some("minute")),
        _ => {}
    }
    let page: u64 = q
        .get("page")
        .and_then(|p| p.parse().ok())
        .unwrap_or(1)
        .max(1);
    if !random && page > LAST_PAGE {
        return alpha_error("invalid_page", None);
    }
    let origin = origin(&headers);
    let items = if q.get("term").map(String::as_str) == Some("empty") {
        Vec::new()
    } else {
        alpha_items(&q, &origin, if random { 0 } else { page })
    };
    let mut resp = axum::Json(json!({
        "contents": items,
        "page": page,
        "query_time": 0.01,
        "success": true,
    }))
    .into_response();
    alpha_quota_headers(&mut resp);
    resp
}

fn alpha_quota_headers(resp: &mut Response) {
    for (k, v) in [("x-ratelimit-limit", "30"), ("x-ratelimit-remaining", "29")] {
        resp.headers_mut().insert(
            axum::http::HeaderName::from_static(k),
            axum::http::HeaderValue::from_static(v),
        );
    }
}

async fn alpha_contents(headers: HeaderMap, q: Query<HashMap<String, String>>) -> Response {
    alpha_listing(headers, q, false).await
}

async fn alpha_tag_contents(
    headers: HeaderMap,
    Path(_id): Path<String>,
    q: Query<HashMap<String, String>>,
) -> Response {
    alpha_listing(headers, q, false).await
}

async fn alpha_random(headers: HeaderMap, q: Query<HashMap<String, String>>) -> Response {
    alpha_listing(headers, q, true).await
}

async fn alpha_detail(
    headers: HeaderMap,
    Path(id): Path<String>,
    Query(q): Query<HashMap<String, String>>,
) -> Response {
    if !alpha_authorised(&q) {
        return alpha_error("invalid_auth", None);
    }
    let Ok(numeric) = id.parse::<u64>() else {
        return StatusCode::BAD_REQUEST.into_response();
    };
    let Ok(mut doc) = serde_json::from_str::<Value>(ALPHA_DETAIL) else {
        return StatusCode::INTERNAL_SERVER_ERROR.into_response();
    };
    if let Some(g) = gallery() {
        let index = (numeric % 1000) as usize;
        if numeric >= 9_000_000 && index < g.items.len() {
            let page = (numeric - 9_000_000) / 1000;
            doc["content"] = alpha_gallery_item(&doc["content"], g, index, page, &origin(&headers));
            return axum::Json(doc).into_response();
        }
    }
    alpha_rewrite(&mut doc["content"], &origin(&headers), numeric);
    axum::Json(doc).into_response()
}

async fn alpha_tags(Query(q): Query<HashMap<String, String>>) -> Response {
    if !alpha_authorised(&q) {
        return alpha_error("invalid_auth", None);
    }
    match serde_json::from_str::<Value>(ALPHA_TAGS) {
        Ok(doc) => axum::Json(doc).into_response(),
        Err(_) => StatusCode::INTERNAL_SERVER_ERROR.into_response(),
    }
}

async fn alpha_query_count(Query(q): Query<HashMap<String, String>>) -> Response {
    if !alpha_authorised(&q) {
        return alpha_error("invalid_auth", None);
    }
    match serde_json::from_str::<Value>(ALPHA_QUERY_COUNT) {
        Ok(doc) => axum::Json(doc).into_response(),
        Err(_) => StatusCode::INTERNAL_SERVER_ERROR.into_response(),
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
        .route("/4.0/contents", get(alpha_contents))
        .route("/4.0/contents/{id}", get(alpha_detail))
        .route("/4.0/search", get(alpha_contents))
        .route("/4.0/random", get(alpha_random))
        .route("/4.0/tags", get(alpha_tags))
        .route("/4.0/tags/{id}", get(alpha_tag_contents))
        .route("/4.0/query-count", get(alpha_query_count))
        .route("/img/{kind}/{id}", get(image))
        .route("/gallery/{size}/{file}", get(gallery_image));
    if let Some(g) = gallery() {
        println!(
            "gallery mode: {} images from {}",
            g.items.len(),
            g.dir.display()
        );
    }
    let listener = match tokio::net::TcpListener::bind(("0.0.0.0", port)).await {
        Ok(l) => l,
        Err(e) => {
            eprintln!("cannot bind port {port}: {e}");
            std::process::exit(1);
        }
    };
    println!("wallhaven and alpha-coders fixture server on 0.0.0.0:{port}");
    if let Err(e) = axum::serve(listener, app).await {
        eprintln!("server error: {e}");
        std::process::exit(1);
    }
}
