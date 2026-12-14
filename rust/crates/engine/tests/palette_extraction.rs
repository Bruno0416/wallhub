//! Dominant colours from cached thumbnails (offline, in-process server, synthetic images).

use std::collections::HashMap;
use std::io::Cursor;
use std::sync::Arc;
use std::sync::atomic::{AtomicUsize, Ordering};

use axum::Router;
use axum::body::Body;
use axum::extract::{Path, State};
use axum::http::{Response, header};
use axum::routing::get;
use engine::application::palette::PaletteService;
use engine::data::providers::ProviderRegistry;
use engine::domain::colors;
use engine::domain::model::{
    ContentRating, ErrorKind, WallpaperCategory, WallpaperKey, WallpaperSummary,
};
use engine::domain::provider::CancelToken;
use engine::infrastructure::cache::ImageCache;
use engine::infrastructure::net::HttpClient;
use engine::runtime::CredentialStore;
use image::{ImageFormat, Rgb, RgbImage};

fn png(img: &RgbImage) -> Vec<u8> {
    let mut out = Vec::new();
    img.write_to(&mut Cursor::new(&mut out), ImageFormat::Png)
        .unwrap();
    out
}

fn image_for(name: &str) -> Vec<u8> {
    match name {
        "red.png" => png(&RgbImage::from_pixel(32, 32, Rgb([255, 0, 0]))),
        // 100 columns: 70 blue, 30 green.
        "split.png" => png(&RgbImage::from_fn(100, 20, |x, _| {
            if x < 70 {
                Rgb([0, 0, 255])
            } else {
                Rgb([0, 255, 0])
            }
        })),
        // Horizontal black-to-white ramp, larger than the sample size (downscaled).
        "ramp.png" => png(&RgbImage::from_fn(256, 128, |x, _| Rgb([x as u8; 3]))),
        // Over the dimension cap (cheap to encode: flat colour).
        "wide.png" => png(&RgbImage::from_pixel(4100, 4, Rgb([9, 9, 9]))),
        _ => b"not an image".to_vec(),
    }
}

#[derive(Default)]
struct Srv {
    hits: AtomicUsize,
}

async fn img(State(st): State<Arc<Srv>>, Path(name): Path<String>) -> Response<Body> {
    st.hits.fetch_add(1, Ordering::SeqCst);
    let bytes = if name == "bomb.png" {
        // Valid PNG magic, then padding over the analysis limit (the thumbnail cache cap).
        let mut v = image_for("red.png");
        v.resize(
            engine::infrastructure::cache::MAX_THUMB_BYTES as usize + 10,
            0,
        );
        v
    } else if name == "big.png" {
        // Between the old 4 MiB decode cap and the thumbnail cap: must still decode.
        let mut v = image_for("red.png");
        v.resize(4 * 1024 * 1024 + 512 * 1024, 0);
        v
    } else {
        image_for(&name)
    };
    Response::builder()
        .header(header::CONTENT_TYPE, "image/png")
        .body(Body::from(bytes))
        .unwrap()
}

struct Env {
    service: PaletteService,
    srv: Arc<Srv>,
    base: String,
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
    let overrides = HashMap::from([("wallhaven".to_string(), format!("http://{addr}/api/v1/"))]);
    let registry = Arc::new(ProviderRegistry::new(
        http.clone(),
        CredentialStore::default(),
        &overrides,
    ));
    let tmp = tempfile::tempdir().unwrap();
    let cache = Arc::new(ImageCache::new(tmp.path().join("images"), http, registry).unwrap());
    Env {
        service: PaletteService::new(cache),
        srv,
        base: format!("http://{addr}/img/"),
        _tmp: tmp,
    }
}

fn item(e: &Env, id: &str, file: &str, colors: Vec<u32>) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: id.into(),
        },
        width: 1920,
        height: 1080,
        file_size: None,
        mime: Some("image/png".into()),
        category: Some(WallpaperCategory::General),
        rating: ContentRating::Safe,
        thumb_url: format!("{}{file}", e.base),
        preview_url: String::new(),
        original_url: String::new(),
        page_url: String::new(),
        source_url: None,
        colors,
        favorites: None,
        views: None,
        created_at: None,
        md5: None,
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

#[tokio::test(flavor = "multi_thread")]
async fn solid_image_yields_its_exact_colour() {
    let e = env().await;
    let cancel = CancelToken::new();
    let p = e
        .service
        .palette(&item(&e, "r", "red.png", vec![]), &cancel)
        .await
        .unwrap();
    assert_eq!(p, vec![0xFF0000]);
}

#[tokio::test(flavor = "multi_thread")]
async fn two_colour_split_orders_by_weight() {
    let e = env().await;
    let cancel = CancelToken::new();
    let p = e
        .service
        .palette(&item(&e, "s", "split.png", vec![]), &cancel)
        .await
        .unwrap();
    // Downscaling blends the seam, so the cluster means may sit a hair off the pure colours.
    assert_eq!(p.len(), 2, "{p:06x?}");
    assert!(colors::distance(p[0], 0x0000FF) < 0.02, "{p:06x?}");
    assert!(colors::distance(p[1], 0x00FF00) < 0.02, "{p:06x?}");
}

#[tokio::test(flavor = "multi_thread")]
async fn gradient_is_deterministic_bounded_and_spans_the_range() {
    let e = env().await;
    let cancel = CancelToken::new();
    let first = e
        .service
        .palette(&item(&e, "g1", "ramp.png", vec![]), &cancel)
        .await
        .unwrap();
    // A second service decodes the same bytes again and must agree exactly.
    let e2 = env().await;
    let second = e2
        .service
        .palette(&item(&e2, "g2", "ramp.png", vec![]), &cancel)
        .await
        .unwrap();
    assert_eq!(first, second);
    assert!(!first.is_empty() && first.len() <= 5, "{first:06x?}");
    let lum = |c: u32| (c >> 16) & 0xFF;
    assert!(first.iter().any(|&c| lum(c) < 64), "{first:06x?}");
    assert!(first.iter().any(|&c| lum(c) > 192), "{first:06x?}");
    assert!(
        first
            .iter()
            .all(|&c| (c >> 16) == (c >> 8 & 0xFF) && (c >> 8 & 0xFF) == (c & 0xFF))
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn provider_palette_short_circuits_without_network() {
    let e = env().await;
    let cancel = CancelToken::new();
    let p = e
        .service
        .palette(&item(&e, "p", "red.png", vec![0x112233, 0x445566]), &cancel)
        .await
        .unwrap();
    assert_eq!(p, vec![0x112233, 0x445566]);
    assert_eq!(e.srv.hits.load(Ordering::SeqCst), 0);
    assert_eq!(e.service.decode_count(), 0);
}

#[tokio::test(flavor = "multi_thread")]
async fn oversized_or_invalid_input_is_refused() {
    let e = env().await;
    let cancel = CancelToken::new();
    for (id, file) in [("b", "bomb.png"), ("w", "wide.png")] {
        let err = e
            .service
            .palette(&item(&e, id, file, vec![]), &cancel)
            .await
            .unwrap_err();
        assert_eq!(err.kind, ErrorKind::IntegrityFailure, "{file}");
    }
}

#[tokio::test(flavor = "multi_thread")]
async fn results_are_reused_and_decoded_once() {
    let e = env().await;
    let cancel = CancelToken::new();
    let it = item(&e, "once", "split.png", vec![]);
    let a = e.service.palette(&it, &cancel).await.unwrap();
    let b = e.service.palette(&it, &cancel).await.unwrap();
    assert_eq!(a, b);
    assert_eq!(e.service.decode_count(), 1);
    assert_eq!(e.srv.hits.load(Ordering::SeqCst), 1);
}

#[tokio::test(flavor = "multi_thread")]
async fn cancelled_token_aborts() {
    let e = env().await;
    let cancel = CancelToken::new();
    cancel.cancel();
    let err = e
        .service
        .palette(&item(&e, "c", "red.png", vec![]), &cancel)
        .await
        .unwrap_err();
    assert_eq!(err.kind, ErrorKind::Cancelled);
}

#[tokio::test(flavor = "multi_thread")]
async fn decode_accepts_everything_the_thumbnail_cache_accepts() {
    let e = env().await;
    let cancel = CancelToken::new();
    let p = e
        .service
        .palette(&item(&e, "big", "big.png", vec![]), &cancel)
        .await
        .unwrap();
    assert!(!p.is_empty());
    assert_eq!(
        engine::infrastructure::decode::MAX_INPUT_BYTES,
        engine::infrastructure::cache::MAX_THUMB_BYTES
    );
}
