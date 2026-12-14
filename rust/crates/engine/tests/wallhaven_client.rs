//! Client behaviour against an in-process server: status mapping, key handling, retries,
//! redirects, cancellation, rate limiting.

mod wallhaven_support;

use std::time::Duration;

use engine::data::providers::{PageRequest, Provider};
use engine::domain::model::*;
use engine::infrastructure::net::{HttpClient, RateLimitConfig, RateLimiter, RetryPolicy};
use engine::runtime::CredentialStore;
use tokio::time::Instant;
use tokio_util::sync::CancellationToken;
use wallhaven_support::*;

const KEY: &str = "TESTKEY-not-a-real-key-0123456789";

fn ok_page() -> Resp {
    Resp::json(200, fixture("search_page1.json"))
}

async fn search(p: &(impl Provider + ?Sized), q: &SearchQuery) -> engine::CoreResult<SearchPage> {
    p.search(q, PageRequest::Page(1), &CancellationToken::new())
        .await
}

#[tokio::test]
async fn search_returns_24_items_and_builds_expected_request() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let page = search(
        &p,
        &SearchQuery {
            text: "mountains".into(),
            ..Default::default()
        },
    )
    .await
    .unwrap();
    assert_eq!(page.items.len(), 24);
    let reqs = server.requests();
    assert_eq!(reqs.len(), 1);
    let pq = &reqs[0].path_and_query;
    assert!(pq.starts_with("/api/v1/search?"), "{pq}");
    for want in [
        "q=mountains",
        "categories=111",
        "purity=100",
        "sorting=date_added",
        "page=1",
    ] {
        assert!(pq.contains(want), "{pq} missing {want}");
    }
}

#[tokio::test]
async fn api_key_is_header_only_and_absent_without_credential() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let creds = CredentialStore::default();
    let p = provider_for(&server, &creds, fast_http());
    search(&p, &SearchQuery::default()).await.unwrap();
    creds.set("wallhaven", Some(KEY.to_string()));
    search(&p, &SearchQuery::default()).await.unwrap();
    p.detail("21jqpy", &CancellationToken::new()).await.ok();
    let reqs = server.requests();
    assert_eq!(reqs[0].api_key, None);
    assert_eq!(reqs[1].api_key.as_deref(), Some(KEY));
    assert_eq!(reqs[2].api_key.as_deref(), Some(KEY));
    for r in &reqs {
        assert!(
            !r.path_and_query.contains("TESTKEY")
                && !r.path_and_query.to_lowercase().contains("apikey")
        );
    }
}

#[tokio::test]
async fn key_is_never_in_errors() {
    let server = TestServer::start(|_, _| Resp::json(401, fixture("error_401.json"))).await;
    let creds = CredentialStore::default();
    creds.set("wallhaven", Some(KEY.to_string()));
    let p = provider_for(&server, &creds, fast_http());
    let e = search(&p, &SearchQuery::default()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidApiKey);
    assert!(!format!("{e} {e:?}").contains("TESTKEY"));
}

#[tokio::test]
async fn restricted_without_credential_fails_before_any_request() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let q = SearchQuery {
        ratings: vec![ContentRating::Restricted],
        ..Default::default()
    };
    assert_eq!(
        search(&p, &q).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn unauthorised_without_key_requires_authentication() {
    let server = TestServer::start(|_, _| Resp::json(401, fixture("error_401.json"))).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default()).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert_eq!(server.requests().len(), 1, "401 is not retried");
}

#[tokio::test]
async fn detail_maps_404_and_parses_ok() {
    let server = TestServer::start(|r, _| {
        if r.path_and_query.ends_with("/w/missing1") {
            Resp::json(404, r#"{"error":"Nothing here"}"#)
        } else {
            Resp::json(200, fixture("detail.json"))
        }
    })
    .await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let c = CancellationToken::new();
    assert_eq!(
        p.detail("missing1", &c).await.unwrap_err().kind,
        ErrorKind::NotFound
    );
    assert_eq!(
        p.detail("21jqpy", &c).await.unwrap().uploader.as_deref(),
        Some("jrmnt")
    );
    assert_eq!(
        p.detail("../etc", &c).await.unwrap_err().kind,
        ErrorKind::InvalidQuery
    );
    assert_eq!(server.requests().len(), 2);
}

#[tokio::test]
async fn rate_limited_then_ok_retries_with_retry_after() {
    let server = TestServer::start(|_, n| {
        if n == 0 {
            Resp::json(429, fixture("error_429.json")).with_header("Retry-After", "0")
        } else {
            ok_page()
        }
    })
    .await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default())
            .await
            .unwrap()
            .items
            .len(),
        24
    );
    assert_eq!(server.requests().len(), 2);
}

#[tokio::test]
async fn persistent_429_surfaces_rate_limited_after_two_retries() {
    let server = TestServer::start(|_, _| Resp::json(429, fixture("error_429.json"))).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let e = search(&p, &SearchQuery::default()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(server.requests().len(), 3, "1 try + 2 retries");
}

#[tokio::test]
async fn long_retry_after_is_not_waited_for() {
    let server =
        TestServer::start(|_, _| Resp::json(429, "{}").with_header("Retry-After", "120")).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let e = search(&p, &SearchQuery::default()).await.unwrap_err();
    assert_eq!(
        (e.kind, e.retry_after_ms),
        (ErrorKind::RateLimited, Some(120_000))
    );
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn server_errors_retry_then_surface() {
    let flaky = TestServer::start(|_, n| {
        if n < 2 {
            Resp::json(503, "{}")
        } else {
            ok_page()
        }
    })
    .await;
    let p = provider_for(&flaky, &CredentialStore::default(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default())
            .await
            .unwrap()
            .items
            .len(),
        24
    );
    assert_eq!(flaky.requests().len(), 3);

    let down = TestServer::start(|_, _| Resp::json(500, "{}")).await;
    let p = provider_for(&down, &CredentialStore::default(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default()).await.unwrap_err().kind,
        ErrorKind::ConnectionFailure
    );
    assert_eq!(down.requests().len(), 3);
}

#[tokio::test]
async fn timeouts_retry_then_surface() {
    let server = TestServer::start(|_, _| ok_page().delayed(1500)).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let e = search(&p, &SearchQuery::default()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::Timeout);
    assert_eq!(server.requests().len(), 3);
}

#[tokio::test]
async fn incomplete_json_is_invalid_response() {
    let body = fixture("search_page1.json");
    let cut = body[..body.len() / 3].to_string();
    let server = TestServer::start(move |_, _| Resp::json(200, cut.clone())).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default()).await.unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
}

#[tokio::test]
async fn cross_host_redirect_is_refused_and_key_not_forwarded() {
    let target = TestServer::start(|_, _| ok_page()).await;
    let t = format!("http://localhost:{}/steal", target.addr.port());
    let server =
        TestServer::start(move |_, _| Resp::json(302, "").with_header("Location", &t)).await;
    let creds = CredentialStore::default();
    creds.set("wallhaven", Some(KEY.into()));
    let p = provider_for(&server, &creds, fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default()).await.unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
    assert!(
        target.requests().is_empty(),
        "nothing reached the other host"
    );
}

#[tokio::test]
async fn scheme_change_redirect_is_refused() {
    // Same host and port, different scheme: following it could move the key to cleartext.
    let location = std::sync::Arc::new(std::sync::Mutex::new(String::new()));
    let shared = location.clone();
    let server = TestServer::start(move |_, _| {
        Resp::json(302, "").with_header("Location", &shared.lock().unwrap())
    })
    .await;
    *location.lock().unwrap() = server.origin().replacen("http://", "https://", 1) + "/moved";
    let creds = CredentialStore::default();
    creds.set("wallhaven", Some(KEY.into()));
    let p = provider_for(&server, &creds, fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default()).await.unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn long_retry_after_fails_later_requests_fast_without_a_request() {
    let server =
        TestServer::start(|_, _| Resp::json(429, "{}").with_header("Retry-After", "120")).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    search(&p, &SearchQuery::default()).await.unwrap_err();
    let second = tokio::time::timeout(
        std::time::Duration::from_millis(300),
        search(&p, &SearchQuery::default()),
    )
    .await;
    let err = second.expect("fails fast instead of waiting").unwrap_err();
    assert_eq!(err.kind, ErrorKind::RateLimited);
    assert!(err.retry_after_ms.unwrap() > 100_000);
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn same_host_redirect_is_followed_with_key() {
    let server = TestServer::start(|r, _| {
        if r.path_and_query.starts_with("/moved") {
            ok_page()
        } else {
            Resp::json(302, "").with_header("Location", "/moved")
        }
    })
    .await;
    let creds = CredentialStore::default();
    creds.set("wallhaven", Some(KEY.into()));
    let p = provider_for(&server, &creds, fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default())
            .await
            .unwrap()
            .items
            .len(),
        24
    );
    assert_eq!(server.requests()[1].api_key.as_deref(), Some(KEY));
}

#[tokio::test]
async fn cancellation_aborts_request() {
    let server = TestServer::start(|_, _| ok_page().delayed(1500)).await;
    let http =
        HttpClient::with_policies("t", RateLimitConfig::default(), RetryPolicy::default()).unwrap();
    let p = provider_for(&server, &CredentialStore::default(), http);
    let cancel = CancellationToken::new();
    let c2 = cancel.clone();
    tokio::spawn(async move {
        tokio::time::sleep(Duration::from_millis(50)).await;
        c2.cancel();
    });
    let t = std::time::Instant::now();
    let e = p
        .search(&SearchQuery::default(), PageRequest::Page(1), &cancel)
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::Cancelled);
    assert!(t.elapsed() < Duration::from_millis(1000));
}

#[tokio::test]
async fn validate_credential_maps_statuses() {
    let server = TestServer::start(|r, _| match r.api_key.as_deref() {
        Some("goodgoodgood") => Resp::json(200, r#"{"data":{}}"#),
        Some("badbadbadbad") => Resp::json(401, fixture("error_401.json")),
        _ => Resp::json(500, "{}"),
    })
    .await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    assert!(p.validate_credential("  goodgoodgood ").await.unwrap());
    assert!(!p.validate_credential("badbadbadbad").await.unwrap());
    assert_eq!(
        p.validate_credential("other").await.unwrap_err().kind,
        ErrorKind::ConnectionFailure
    );
    assert!(
        server
            .requests()
            .iter()
            .all(|r| r.path_and_query == "/api/v1/settings")
    );
}

#[tokio::test]
async fn image_hosts_are_checked_and_never_receive_the_key() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let img = |s: &str| p.is_image_url(s);
    assert!(img("https://th.wallhaven.cc/lg/21/21jqpy.jpg"));
    assert!(img("https://w.wallhaven.cc/full/21/wallhaven-21jqpy.jpg"));
    assert!(!img("http://th.wallhaven.cc/lg/21/21jqpy.jpg"));
    assert!(!img("https://wallhaven.cc/api/v1/search"));
    assert!(!img("https://evil.example/th.wallhaven.cc/x.jpg"));
    assert!(!img("https://th.wallhaven.cc.evil.example/x.jpg"));
    assert!(!img("not a url"));
    assert!(
        img(&format!("{}/img/large/x", server.origin())),
        "override host accepted"
    );
    assert!(!img(&format!(
        "http://127.0.0.1:{}/x",
        server.addr.port().wrapping_add(1)
    )));
}

#[tokio::test]
async fn registry_registers_wallhaven_with_override() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let mut ov = std::collections::HashMap::new();
    ov.insert("wallhaven".to_string(), server.origin());
    let reg = engine::data::providers::ProviderRegistry::new(
        fast_http(),
        CredentialStore::default(),
        &ov,
    );
    let d = reg.descriptors();
    assert_eq!(d.len(), 2); // wallhaven, alpha-coders
    assert_eq!(d[1].id, "alpha-coders");
    assert_eq!(
        (d[0].id.as_str(), d[0].display_name.as_str(), d[0].auth),
        ("wallhaven", "Wallhaven", AuthMode::OptionalApiKey)
    );
    assert_eq!(d[0].website_url, "https://wallhaven.cc");
    let p = reg.get("wallhaven").unwrap();
    assert_eq!(
        search(&*p, &SearchQuery::default())
            .await
            .unwrap()
            .items
            .len(),
        24
    );
    assert_eq!(
        reg.get("nope").err().map(|e| e.kind),
        Some(ErrorKind::NotFound)
    );
}

#[tokio::test]
async fn shared_limiter_spaces_api_calls() {
    let server = TestServer::start(|_, _| ok_page()).await;
    let http = HttpClient::with_policies(
        "t",
        RateLimitConfig {
            max_requests: 2,
            window: Duration::from_millis(400),
        },
        RetryPolicy::default(),
    )
    .unwrap();
    let p = provider_for(&server, &CredentialStore::default(), http);
    let start = std::time::Instant::now();
    for _ in 0..3 {
        search(&p, &SearchQuery::default()).await.unwrap();
    }
    assert!(
        start.elapsed() >= Duration::from_millis(380),
        "third call waited for the window"
    );
}

// ---- limiter with a paused clock -------------------------------------------------------------

fn limiter(max: usize, secs: u64) -> RateLimiter {
    RateLimiter::new(RateLimitConfig {
        max_requests: max,
        window: Duration::from_secs(secs),
    })
}

#[tokio::test(start_paused = true)]
async fn limiter_allows_burst_then_waits_for_window() {
    let l = limiter(3, 10);
    let c = CancellationToken::new();
    let t0 = Instant::now();
    for _ in 0..3 {
        l.acquire(&c).await.unwrap();
    }
    assert_eq!(t0.elapsed(), Duration::ZERO);
    l.acquire(&c).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::from_secs(10));
}

#[tokio::test(start_paused = true)]
async fn limiter_default_is_40_per_minute() {
    let l = RateLimiter::new(RateLimitConfig::default());
    let c = CancellationToken::new();
    let t0 = Instant::now();
    for _ in 0..40 {
        l.acquire(&c).await.unwrap();
    }
    assert_eq!(t0.elapsed(), Duration::ZERO);
    l.acquire(&c).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::from_secs(60));
}

#[tokio::test(start_paused = true)]
async fn limiter_honours_block_and_cancellation() {
    let l = limiter(100, 60);
    let c = CancellationToken::new();
    let t0 = Instant::now();
    l.block_for(Duration::from_secs(7));
    l.acquire(&c).await.unwrap();
    assert_eq!(t0.elapsed(), Duration::from_secs(7));

    l.block_for(Duration::from_secs(30));
    let c2 = c.clone();
    tokio::spawn(async move {
        tokio::time::sleep(Duration::from_secs(1)).await;
        c2.cancel();
    });
    let before = Instant::now();
    assert_eq!(l.acquire(&c).await.unwrap_err().kind, ErrorKind::Cancelled);
    assert_eq!(before.elapsed(), Duration::from_secs(1));
}
