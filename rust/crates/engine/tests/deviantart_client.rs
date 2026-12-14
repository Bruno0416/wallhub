//! DeviantArt provider against a local server: tag browse paging, normalisation, autocomplete,
//! detail, per-item download availability and sources, content restrictions, 429 handling,
//! registry gating and independent feed sessions per provider.

mod deviantart_support;

use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use deviantart_support::*;
use engine::CoreResult;
use engine::application::downloads::DownloadManager;
use engine::application::pagination::FeedManager;
use engine::data::providers::deviantart::{self, DeviantArtProvider};
use engine::data::providers::{PageRequest, Provider, ProviderGates, ProviderRegistry};
use engine::data::storage::Storage;
use engine::domain::model::*;
use engine::runtime::CredentialStore;
use tokio_util::sync::CancellationToken;

const ID_A: &str = "8f1c2c3e-1111-4a5b-9c0d-0123456789ab";

fn cancel() -> CancellationToken {
    CancellationToken::new()
}

fn connected(server: &TestServer, clock: &TestClock) -> DeviantArtProvider {
    let p = provider(server, clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    p
}

fn query(text: &str) -> SearchQuery {
    SearchQuery {
        text: text.into(),
        ..SearchQuery::default()
    }
}

async fn page(p: &DeviantArtProvider, q: &SearchQuery, n: u32) -> CoreResult<SearchPage> {
    p.search(q, PageRequest::Page(n), &cancel()).await
}

fn browse(r: &Req, _: usize) -> Resp {
    match (r.path(), r.query().get("offset").map(String::as_str)) {
        ("/api/v1/oauth2/browse/tags", Some("0")) => Resp::ok("browse_page1.json"),
        ("/api/v1/oauth2/browse/tags", _) => Resp::ok("browse_last.json"),
        _ => Resp::json(404, "{}"),
    }
}

#[tokio::test]
async fn browse_pages_by_offset_and_ends_with_has_more_false() {
    let server = TestServer::start(browse).await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let first = page(&p, &SearchQuery::default(), 1).await.unwrap();
    assert_eq!(first.last_page, None, "has_more: true");
    assert_eq!(first.total, None);
    let second = page(&p, &SearchQuery::default(), 2).await.unwrap();
    assert_eq!(second.last_page, Some(2), "has_more: false");
    assert_eq!(second.items.len(), 1);
    let reqs = server.requests();
    let q0 = reqs[0].query();
    assert_eq!(
        q0["tag"], "mobilewallpaper",
        "default tag of the mobile catalogue"
    );
    assert_eq!((q0["offset"].as_str(), q0["limit"].as_str()), ("0", "24"));
    assert_eq!(reqs[1].query()["offset"], "24");
    for r in &reqs {
        assert!(!r.path_and_query.contains(ACCESS), "token never in the URL");
        assert_eq!(r.authorization.as_deref(), Some("Bearer test-access-000"));
    }
}

#[tokio::test]
async fn typed_text_and_catalogue_choose_the_tag() {
    let server = TestServer::start(browse).await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    page(&p, &query("  #Dark Fantasy "), 1).await.unwrap();
    let desktop = SearchQuery {
        catalog: Some(Catalog::Desktop),
        ..SearchQuery::default()
    };
    page(&p, &desktop, 1).await.unwrap();
    let tags: Vec<String> = server
        .requests()
        .iter()
        .map(|r| r.query()["tag"].clone())
        .collect();
    assert_eq!(tags, vec!["darkfantasy", "wallpaper"]);
}

#[tokio::test]
async fn unsupported_filters_are_refused_without_a_request() {
    let server = TestServer::start(browse).await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let cases = [
        SearchQuery {
            ratings: vec![ContentRating::Safe, ContentRating::Restricted],
            ..SearchQuery::default()
        },
        SearchQuery {
            min_resolution: Some(Resolution {
                width: 1080,
                height: 2400,
            }),
            ..SearchQuery::default()
        },
        SearchQuery {
            required_tags: vec!["a".into()],
            ..SearchQuery::default()
        },
        SearchQuery {
            sort: SortKey::Random,
            ..SearchQuery::default()
        },
        SearchQuery {
            color: Some(0xff0000),
            ..SearchQuery::default()
        },
    ];
    for q in &cases {
        let e = page(&p, q, 1).await.unwrap_err();
        assert_eq!(e.kind, ErrorKind::UnsupportedCapability, "{q:?}");
    }
    assert_eq!(
        page(&p, &query("!!!"), 1).await.unwrap_err().kind,
        ErrorKind::InvalidQuery
    );
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn browse_items_are_normalised_and_restricted_items_dropped() {
    let p = deviantart::parse_browse(fixture("browse_page1.json").as_bytes(), 1).unwrap();
    let ids: Vec<&str> = p.items.iter().map(|i| i.key.external_id.as_str()).collect();
    // Mature (3333), deleted (7777) and image-less literature (4444) are not shown.
    assert_eq!(
        ids,
        vec![
            ID_A,
            "22222222-aaaa-4bbb-8ccc-dddddddddddd",
            "55555555-aaaa-4bbb-8ccc-dddddddddddd",
            "66666666-aaaa-4bbb-8ccc-dddddddddddd",
        ]
    );
    let a = &p.items[0];
    assert_eq!(a.key.provider_id, "deviantart");
    assert_eq!((a.width, a.height), (1080, 2400));
    assert_eq!(a.rating, ContentRating::Safe);
    assert!(a.thumb_url.ends_with("night-300w.jpg"), "largest thumb");
    assert!(a.preview_url.contains("night-pre.jpg"));
    assert!(a.original_url.contains("night-full.jpg"));
    assert_eq!(
        a.page_url,
        "https://www.deviantart.com/someone/art/Night-Sky-1001"
    );
    assert_eq!(a.favorites, Some(42));
    assert_eq!(a.created_at, Some(1_796_899_683_000));
    assert_eq!(
        a.file_size,
        Some(2_481_152),
        "size of the downloadable original"
    );
    assert_eq!(a.mime, None);
    let attr = a.attribution.as_ref().unwrap();
    assert_eq!(attr.title.as_deref(), Some("Night Sky"));
    assert_eq!(attr.author.as_deref(), Some("someone"));
    assert_eq!(
        attr.credit_url.as_deref(),
        Some("https://www.deviantart.com/someone")
    );
    // Nested `author.user` form is read too.
    let b = &p.items[1];
    assert_eq!(
        b.attribution.as_ref().unwrap().author.as_deref(),
        Some("painter")
    );
    assert_eq!(
        b.file_size, None,
        "no size when the original is not offered"
    );
}

#[tokio::test]
async fn download_availability_covers_every_state() {
    let v: serde_json::Value = serde_json::from_str(&fixture("browse_page1.json")).unwrap();
    let states: Vec<DownloadAvailability> = v["results"]
        .as_array()
        .unwrap()
        .iter()
        .map(|d| {
            deviantart::availability(
                &deviantart::parse_deviation(d.to_string().as_bytes()).unwrap(),
            )
        })
        .collect();
    assert_eq!(
        states,
        vec![
            DownloadAvailability::Available,
            DownloadAvailability::DisabledByArtist,
            DownloadAvailability::Restricted,
            DownloadAvailability::UnsupportedFile,
            DownloadAvailability::Premium,
            DownloadAvailability::ExternalSource,
            DownloadAvailability::UnsupportedFile,
        ]
    );
    let p = deviantart::parse_browse(fixture("browse_page1.json").as_bytes(), 1).unwrap();
    let shown: Vec<Option<DownloadAvailability>> =
        p.items.iter().map(|i| i.download_availability).collect();
    assert_eq!(
        shown,
        vec![
            Some(DownloadAvailability::Available),
            Some(DownloadAvailability::DisabledByArtist),
            Some(DownloadAvailability::Premium),
            Some(DownloadAvailability::ExternalSource),
        ]
    );
}

#[tokio::test]
async fn detail_merges_metadata_tags_description_and_licence() {
    let server = TestServer::start(|r, _| match r.path() {
        "/api/v1/oauth2/deviation/8f1c2c3e-1111-4a5b-9c0d-0123456789ab" => {
            Resp::json(200, single_deviation())
        }
        "/api/v1/oauth2/deviation/metadata" => Resp::ok("metadata.json"),
        _ => Resp::json(404, "{}"),
    })
    .await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let d = p.detail(ID_A, &cancel()).await.unwrap();
    assert_eq!(d.summary.key.external_id, ID_A);
    assert_eq!(d.uploader.as_deref(), Some("someone"));
    let names: Vec<&str> = d.tags.iter().map(|t| t.name.as_str()).collect();
    assert_eq!(names, vec!["wallpaper", "nightsky"]);
    let attr = d.summary.attribution.as_ref().unwrap();
    assert_eq!(
        attr.description.as_deref(),
        Some("A quiet night sky. Made with love & patience.")
    );
    assert_eq!(attr.license.kind, LicenseKind::CcBySa);
    assert_eq!(
        attr.license.name,
        "Creative Commons Attribution-Share Alike 3.0 License"
    );
    assert_eq!(
        d.summary.download_availability,
        Some(DownloadAvailability::Available)
    );
    let reqs = server.requests();
    assert_eq!(reqs[1].query()["deviationids[]"], ID_A);
}

#[tokio::test]
async fn detail_survives_a_failing_metadata_call_and_rejects_bad_ids() {
    let server = TestServer::start(|r, _| match r.path() {
        "/api/v1/oauth2/deviation/metadata" => Resp::json(500, "{}"),
        p if p.starts_with("/api/v1/oauth2/deviation/") => Resp::json(200, single_deviation()),
        _ => Resp::json(404, "{}"),
    })
    .await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let d = p.detail(ID_A, &cancel()).await.unwrap();
    assert!(d.tags.is_empty());
    let n = server.requests().len();
    assert_eq!(
        p.detail("../x", &cancel()).await.unwrap_err().kind,
        ErrorKind::InvalidQuery
    );
    assert_eq!(server.requests().len(), n);
}

#[tokio::test]
async fn a_mature_detail_is_marked_restricted() {
    let v: serde_json::Value = serde_json::from_str(&fixture("browse_page1.json")).unwrap();
    let d = deviantart::parse_deviation(v["results"][2].to_string().as_bytes()).unwrap();
    let detail = deviantart::detail(&d, None).unwrap();
    assert_eq!(detail.summary.rating, ContentRating::Restricted);
    assert_eq!(
        detail.summary.download_availability,
        Some(DownloadAvailability::Restricted)
    );
}

#[tokio::test]
async fn tag_suggestions_put_curated_tags_first_and_skip_short_terms() {
    let server = TestServer::start(|r, _| match r.path() {
        "/api/v1/oauth2/browse/tags/search" => Resp::ok("tag_search.json"),
        _ => Resp::json(404, "{}"),
    })
    .await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let all = p.tag_suggestions("", None, &cancel()).await.unwrap();
    assert_eq!(all.len(), deviantart::FEATURED_TAGS.len());
    let m = p.tag_suggestions("m", None, &cancel()).await.unwrap();
    let m: Vec<&str> = m.iter().map(|s| s.name.as_str()).collect();
    assert_eq!(m, vec!["mobilewallpaper", "minimalist"]);
    assert!(server.requests().is_empty(), "short terms stay local");
    let wa = p.tag_suggestions("Wa", None, &cancel()).await.unwrap();
    let wa: Vec<&str> = wa.iter().map(|s| s.name.as_str()).collect();
    assert_eq!(wa, vec!["wallpaper", "wallpapers", "wallpaperengine"]);
    assert_eq!(server.requests()[0].query()["tag_name"], "wa");
}

/// 1x1 PNG.
const PNG: &[u8] = &[
    0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
    0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1f, 0x15, 0xc4,
    0x89, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9c, 0x63, 0xf8, 0xff, 0xff, 0x3f,
    0x00, 0x05, 0xfe, 0x02, 0xfe, 0xa7, 0x35, 0x81, 0x84, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4e,
    0x44, 0xae, 0x42, 0x60, 0x82,
];

/// Scripted `/deviation/download` answers whose `src` points back at the test server.
async fn source_server(filename: &'static str, foreign: bool) -> TestServer {
    let host = Arc::new(Mutex::new(String::new()));
    let h = host.clone();
    let server = TestServer::start(move |r, _| match r.path() {
        p if p.starts_with("/api/v1/oauth2/deviation/download/") => {
            let origin = if foreign {
                "https://cdn.example.org".to_string()
            } else {
                h.lock().unwrap().clone()
            };
            Resp::json(
                200,
                format!(
                    r#"{{"src":"{origin}/img/{filename}","filename":"{filename}","width":1,"height":1,"filesize":{}}}"#,
                    PNG.len()
                ),
            )
        }
        p if p.starts_with("/img/") => Resp::bytes(200, "image/png", PNG),
        _ => Resp::json(404, "{}"),
    })
    .await;
    *host.lock().unwrap() = server.origin();
    server
}

fn item(availability: Option<DownloadAvailability>) -> WallpaperSummary {
    let mut s = deviantart::parse_browse(fixture("browse_page1.json").as_bytes(), 1)
        .unwrap()
        .items
        .remove(0);
    s.download_availability = availability;
    s
}

#[tokio::test]
async fn download_source_comes_only_from_the_download_endpoint() {
    let server = source_server("night.png", false).await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let src = p
        .download_source(&item(Some(DownloadAvailability::Available)), &cancel())
        .await
        .unwrap();
    assert_eq!(src.url, format!("{}/img/night.png", server.origin()));
    assert_eq!(src.file_size, Some(PNG.len() as u64));
    assert_ne!(src.url, item(None).preview_url, "never the preview");
    assert_eq!(
        server.requests()[0].path(),
        format!("/api/v1/oauth2/deviation/download/{ID_A}")
    );
    // A stored snapshot (availability unknown) is decided by the endpoint.
    p.download_source(&item(None), &cancel()).await.unwrap();
    // A known refusal never reaches the API.
    let n = server.requests().len();
    for state in [
        DownloadAvailability::DisabledByArtist,
        DownloadAvailability::Premium,
        DownloadAvailability::ExternalSource,
        DownloadAvailability::UnsupportedFile,
        DownloadAvailability::Restricted,
    ] {
        let e = p
            .download_source(&item(Some(state)), &cancel())
            .await
            .unwrap_err();
        assert_eq!(e.kind, ErrorKind::DownloadNotAuthorized, "{state:?}");
    }
    assert_eq!(server.requests().len(), n);
}

#[tokio::test]
async fn download_refusals_from_the_api_are_typed() {
    let clock = TestClock::new();
    let archive = source_server("set.zip", false).await;
    let p = connected(&archive, &clock);
    let e = p.download_source(&item(None), &cancel()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::DownloadNotAuthorized, "unsupported file");

    let foreign = source_server("night.png", true).await;
    let p = connected(&foreign, &clock);
    let e = p.download_source(&item(None), &cancel()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::DownloadNotAuthorized, "external source");

    for (code, kind) in [
        (2, ErrorKind::DownloadNotAuthorized),
        (1, ErrorKind::NotFound),
        (3, ErrorKind::NotFound),
    ] {
        let server = TestServer::start(move |_, _| {
            Resp::json(
                400,
                format!(
                    r#"{{"error":"invalid_request","error_description":"x","error_code":{code}}}"#
                ),
            )
        })
        .await;
        let p = connected(&server, &clock);
        let e = p.download_source(&item(None), &cancel()).await.unwrap_err();
        assert_eq!(e.kind, kind, "error_code {code}");
    }
}

#[tokio::test]
async fn a_download_never_sends_the_token_to_the_image_host() {
    let server = source_server("night.png", false).await;
    let clock = TestClock::new();
    let p = Arc::new(connected(&server, &clock));
    let mut registry = ProviderRegistry::empty();
    registry.register(p.clone());
    let http = fast_http();
    let storage = Storage::open_in_memory().unwrap();
    let tmp = tempfile::tempdir().unwrap();
    let mgr =
        DownloadManager::new(storage, http, Arc::new(registry), tmp.path().join("dl")).unwrap();
    let events = Arc::new(Mutex::new(Vec::<DownloadEvent>::new()));
    let sink = events.clone();
    mgr.set_event_sink(Arc::new(move |e| sink.lock().unwrap().push(e)));

    // The preview-only item is refused up front.
    let e = mgr
        .start(item(Some(DownloadAvailability::DisabledByArtist)))
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::DownloadNotAuthorized);

    let mut s = item(Some(DownloadAvailability::Available));
    s.file_size = None;
    let record = mgr.start(s).await.unwrap();
    let mut ready = false;
    for _ in 0..200 {
        if events
            .lock()
            .unwrap()
            .iter()
            .any(|e| e.kind == DownloadEventKind::ReadyToCommit && e.download_id == record.id)
        {
            ready = true;
            break;
        }
        tokio::time::sleep(Duration::from_millis(10)).await;
    }
    assert!(ready, "verified file offered for commit");
    let reqs = server.requests();
    let api = reqs.iter().find(|r| r.path().starts_with("/api/")).unwrap();
    assert!(api.authorization.is_some());
    let img = reqs.iter().find(|r| r.path() == "/img/night.png").unwrap();
    assert!(img.authorization.is_none(), "no token on the image request");
}

#[tokio::test]
async fn http_429_is_reported_without_endless_retries() {
    let server = TestServer::start(|_, _| {
        Resp::json(429, r#"{"error":"server_error"}"#).with_header("retry-after", "60")
    })
    .await;
    let clock = TestClock::new();
    let p = connected(&server, &clock);
    let e = page(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(e.retry_after_ms, Some(60_000));
    assert_eq!(server.requests().len(), 1, "a long wait is not slept here");

    let server = TestServer::start(|_, _| Resp::json(429, "{}")).await;
    let p = connected(&server, &clock);
    let e = page(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(server.requests().len(), 3, "two bounded backoff retries");
}

#[tokio::test]
async fn token_endpoint_429_is_rate_limited() {
    let server =
        TestServer::start(|_, _| Resp::json(429, "{}").with_header("retry-after", "5")).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 - 1))).unwrap();
    let e = page(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(
        (e.kind, e.retry_after_ms),
        (ErrorKind::RateLimited, Some(5000))
    );
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Connected);
}

fn ids(reg: &ProviderRegistry) -> Vec<String> {
    reg.descriptors().into_iter().map(|d| d.id).collect()
}

#[tokio::test]
async fn the_gate_decides_whether_the_provider_exists() {
    let overrides = HashMap::new();
    let closed = ProviderRegistry::new(fast_http(), CredentialStore::default(), &overrides);
    assert_eq!(ids(&closed), vec!["wallhaven", "alpha-coders"]);
    assert_eq!(
        closed.get("deviantart").err().unwrap().kind,
        ErrorKind::NotFound
    );
    for gate in [
        OAuthClientConfig {
            licence_gate_open: false,
            ..config()
        },
        OAuthClientConfig {
            client_id: "  ".into(),
            ..config()
        },
        OAuthClientConfig::default(),
    ] {
        let reg = ProviderRegistry::with_gates(
            fast_http(),
            CredentialStore::default(),
            &overrides,
            &ProviderGates {
                deviantart: gate,
                ..Default::default()
            },
        );
        assert_eq!(ids(&reg).len(), 2);
        assert!(
            reg.account("deviantart").is_err(),
            "no account sign-in either"
        );
        assert!(reg.account_descriptors().is_empty());
    }
    let open = ProviderRegistry::with_gates(
        fast_http(),
        CredentialStore::default(),
        &overrides,
        &ProviderGates {
            deviantart: config(),
            ..Default::default()
        },
    );
    assert_eq!(ids(&open), vec!["wallhaven", "alpha-coders", "deviantart"]);
    let accounts = open.account_descriptors();
    assert_eq!(accounts.len(), 1);
    assert_eq!(accounts[0].0.id, "deviantart");
    assert!(
        accounts[0].1,
        "content offered when the licence gate is open"
    );
    let d = &open.descriptors()[2];
    assert_eq!(d.auth, AuthMode::OAuthAccount);
    assert_eq!(d.capabilities.download, DownloadAuthorization::PerItem);
    assert_eq!(d.capabilities.orientation, FilterSupport::LocalRefinement);
    assert_eq!(d.capabilities.fit_screen, FilterSupport::LocalRefinement);
    assert!(
        open.is_image_url(
            "deviantart",
            "https://images-wixmp-ed30a86b8c4ca887773594c2.wixmp.com/f/x.jpg"
        )
        .unwrap()
    );
    assert!(
        !open
            .is_image_url(
                "deviantart",
                "https://www.deviantart.com/api/v1/oauth2/placebo"
            )
            .unwrap()
    );
    assert!(
        !open
            .is_image_url("deviantart", "http://images-wixmp-x.wixmp.com/f/x.jpg")
            .unwrap()
    );
}

#[tokio::test]
async fn switching_providers_keeps_independent_feed_sessions() {
    let wallhaven_page = std::fs::read_to_string(format!(
        "{}/tests/fixtures/wallhaven/search_page1.json",
        env!("CARGO_MANIFEST_DIR")
    ))
    .unwrap();
    let server = TestServer::start(move |r, n| match r.path() {
        "/api/v1/search" => Resp::json(200, wallhaven_page.clone()),
        _ => browse(r, n),
    })
    .await;
    let clock = TestClock::new();
    let da = Arc::new(connected(&server, &clock));
    let overrides = HashMap::from([(
        "wallhaven".to_string(),
        format!("{}/api/v1/", server.origin()),
    )]);
    let mut registry = ProviderRegistry::new(fast_http(), CredentialStore::default(), &overrides);
    registry.register(da);
    let feeds = FeedManager::new(Arc::new(registry));

    let d = feeds
        .open("deviantart", "explore", SearchQuery::default())
        .unwrap();
    let d1 = feeds.next_page(d.feed_id, d.generation).await.unwrap();
    assert_eq!(d1.page, 1);
    assert!(!d1.end_reached);

    // Explore the other provider, then come back: DeviantArt continues at offset 24.
    let w = feeds
        .open("wallhaven", "explore", SearchQuery::default())
        .unwrap();
    assert_ne!(w.feed_id, d.feed_id);
    feeds.next_page(w.feed_id, w.generation).await.unwrap();
    let d2 = feeds.next_page(d.feed_id, d.generation).await.unwrap();
    assert_eq!(d2.page, 2);
    assert!(d2.end_reached, "has_more: false ends the DeviantArt feed");
    assert!(d2.items.iter().all(|i| i.key.provider_id == "deviantart"));
    let offsets: Vec<String> = server
        .requests()
        .iter()
        .filter(|r| r.path() == "/api/v1/oauth2/browse/tags")
        .map(|r| r.query()["offset"].clone())
        .collect();
    assert_eq!(offsets, vec!["0", "24"]);
}

#[test]
fn account_testing_exposes_the_sign_in_but_never_the_content() {
    let overrides = HashMap::new();
    let testing = OAuthClientConfig {
        licence_gate_open: false,
        account_testing: true,
        ..config()
    };
    let reg = ProviderRegistry::with_gates(
        fast_http(),
        CredentialStore::default(),
        &overrides,
        &ProviderGates {
            deviantart: testing.clone(),
            ..Default::default()
        },
    );
    // Not listed, not browsable, not searchable, not downloadable: `get` is the content path.
    assert_eq!(ids(&reg), vec!["wallhaven", "alpha-coders"]);
    assert!(reg.get("deviantart").is_err());
    assert!(
        reg.is_image_url("deviantart", "https://images-wixmp-x.wixmp.com/f/x.jpg")
            .is_err()
    );
    // The account path exists.
    let account = reg
        .account("deviantart")
        .expect("account sign-in registered");
    assert_eq!(
        account.oauth_status().unwrap().state,
        OAuthState::Disconnected
    );
    let accounts = reg.account_descriptors();
    assert_eq!(accounts.len(), 1);
    assert_eq!(accounts[0].0.id, "deviantart");
    assert!(!accounts[0].1, "content not offered");
    // Testing without a client id does nothing.
    let none = ProviderRegistry::with_gates(
        fast_http(),
        CredentialStore::default(),
        &overrides,
        &ProviderGates {
            deviantart: OAuthClientConfig {
                client_id: String::new(),
                ..testing
            },
            ..Default::default()
        },
    );
    assert!(none.account("deviantart").is_err());
}
