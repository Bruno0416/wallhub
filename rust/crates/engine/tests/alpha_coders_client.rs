//! Alpha Coders client behaviour against an in-process server: key placement, error mapping,
//! endpoints, pagination edges, tag suggestions, quota tracking and credential leak checks.

mod alpha_support;

use std::collections::HashMap;

use alpha_support::*;
use engine::data::providers::alpha_coders::AlphaCodersProvider;
use engine::data::providers::{PageRequest, Provider, ProviderRegistry};
use engine::domain::model::*;
use engine::runtime::CredentialStore;
use tokio_util::sync::CancellationToken;

async fn search(
    p: &(impl Provider + ?Sized),
    q: &SearchQuery,
    page: u32,
) -> engine::CoreResult<SearchPage> {
    p.search(q, PageRequest::Page(page), &CancellationToken::new())
        .await
}

fn text(t: &str) -> SearchQuery {
    SearchQuery {
        text: t.into(),
        ..Default::default()
    }
}

fn listing() -> Resp {
    Resp::ok("mobile.json")
}

// ---- key handling ---------------------------------------------------------------------------

#[tokio::test]
async fn key_travels_only_as_the_auth_query_parameter() {
    let server = TestServer::start(|r, _| match r.path() {
        "/4.0/contents/3589607" => Resp::ok("detail.json"),
        "/4.0/tags" => Resp::ok("tags.json"),
        "/4.0/query-count" => Resp::ok("query_count.json"),
        _ => listing(),
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    search(&p, &SearchQuery::default(), 1).await.unwrap();
    p.detail("3589607", &CancellationToken::new())
        .await
        .unwrap();
    p.tag_suggestions("naruto", None, &CancellationToken::new())
        .await
        .unwrap();
    p.refresh_quota(&CancellationToken::new()).await.unwrap();
    let reqs = server.requests();
    assert_eq!(reqs.len(), 4);
    for r in &reqs {
        assert_eq!(r.auth.as_deref(), Some(KEY), "{}", r.path_and_query);
        assert!(!r.key_in_header);
        assert!(r.path_and_query.starts_with("/4.0/"));
    }
    assert_eq!(
        reqs[0].query_without_auth(),
        "content_type=mobile_wallpaper&sort=newest&page=1"
    );
}

#[tokio::test]
async fn no_key_means_authentication_required_and_zero_requests() {
    let server = TestServer::start(|_, _| listing()).await;
    let p = provider_for(&server, &CredentialStore::default(), fast_http());
    let c = CancellationToken::new();
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(
        p.detail("1", &c).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert_eq!(
        p.tag_suggestions("na", None, &c).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert_eq!(
        p.refresh_quota(&c).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    let random = SearchQuery {
        sort: SortKey::Random,
        ..Default::default()
    };
    assert_eq!(
        search(&p, &random, 2).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert!(server.requests().is_empty(), "no request without a key");
}

#[tokio::test]
async fn unsupported_query_fails_before_any_request() {
    let server = TestServer::start(|_, _| listing()).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let q = SearchQuery {
        uploader: Some("x".into()),
        ..Default::default()
    };
    assert_eq!(
        search(&p, &q, 1).await.unwrap_err().kind,
        ErrorKind::UnsupportedCapability
    );
    let seeded = PageRequest::Seeded {
        seed: "abcdef".into(),
        page: 1,
    };
    let e = p
        .search(&SearchQuery::default(), seeded, &CancellationToken::new())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidQuery);
    assert!(server.requests().is_empty());
}

// ---- endpoints and pages --------------------------------------------------------------------

#[tokio::test]
async fn endpoint_selection_on_the_wire() {
    let server = TestServer::start(|r, _| {
        if r.path() == "/4.0/search" {
            Resp::ok("search_tag.json")
        } else {
            listing()
        }
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let page = search(&p, &text("jujutsu kaisen"), 2).await.unwrap();
    assert_eq!(page.items.len(), 5);
    assert_eq!(
        page.last_page,
        Some(2),
        "the documented end of a list: fewer than 30 raw items"
    );
    search(
        &p,
        &SearchQuery {
            tag_id: Some("108020".into()),
            catalog: Some(Catalog::Desktop),
            sort: SortKey::HighestRated,
            ..Default::default()
        },
        1,
    )
    .await
    .unwrap();
    let reqs = server.requests();
    assert_eq!(
        reqs[0].query_without_auth(),
        "content_type=mobile_wallpaper&sort=newest&page=2&term=jujutsu%20kaisen"
            .replace("%20", "+")
    );
    assert_eq!(reqs[1].path(), "/4.0/tags/108020");
    assert_eq!(
        reqs[1].query_without_auth(),
        "content_type=wallpaper&sort=highest_rated&page=1"
    );
}

#[tokio::test]
async fn short_or_empty_page_is_the_end() {
    let server = TestServer::start(|r, _| {
        if r.path_and_query.contains("page=9") {
            Resp::ok("empty.json")
        } else {
            Resp::ok("last_page.json")
        }
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let last = search(&p, &SearchQuery::default(), 7).await.unwrap();
    // Documented contract (api/instructions, 2026-12-12): fewer than 30 items ends the list.
    assert_eq!((last.items.len(), last.last_page), (29, Some(7)));
    let empty = search(&p, &SearchQuery::default(), 9).await.unwrap();
    assert_eq!((empty.items.len(), empty.last_page), (0, Some(9)));
}

#[tokio::test]
async fn full_page_leaves_last_page_open() {
    let server = TestServer::start(|_, _| Resp::ok("desktop.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let page = search(&p, &SearchQuery::default(), 1).await.unwrap();
    assert_eq!(
        (page.items.len(), page.last_page, page.total),
        (30, None, None)
    );
}

#[tokio::test]
async fn random_is_one_batch_and_later_pages_are_empty_without_a_request() {
    let server = TestServer::start(|_, _| listing()).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let q = SearchQuery {
        sort: SortKey::Random,
        catalog: Some(Catalog::Desktop),
        ..Default::default()
    };
    let first = search(&p, &q, 1).await.unwrap();
    assert_eq!(first.items.len(), 29);
    let second = search(&p, &q, 2).await.unwrap();
    assert!(second.items.is_empty());
    assert_eq!((second.page, second.last_page), (2, Some(1)));
    let reqs = server.requests();
    assert_eq!(reqs.len(), 1);
    assert_eq!(reqs[0].path(), "/4.0/random");
    assert_eq!(reqs[0].query_without_auth(), "content_type=wallpaper");
}

#[tokio::test]
async fn invalid_page_is_an_empty_end_of_results() {
    let server = TestServer::start(|_, _| Resp::ok("invalid_page.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let page = search(&p, &SearchQuery::default(), 201).await.unwrap();
    assert!(page.items.is_empty());
    assert_eq!((page.page, page.last_page), (201, Some(200)));
}

#[tokio::test]
async fn detail_uses_contents_id_and_rejects_bad_ids_locally() {
    let server = TestServer::start(|_, _| Resp::ok("detail.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let c = CancellationToken::new();
    let d = p.detail("3589607", &c).await.unwrap();
    assert_eq!(d.uploader.as_deref(), Some("patrika"));
    assert_eq!(server.requests()[0].path(), "/4.0/contents/3589607");
    for bad in ["", "abc", "12/../x", "1?auth=x"] {
        assert_eq!(
            p.detail(bad, &c).await.unwrap_err().kind,
            ErrorKind::InvalidQuery
        );
    }
    assert_eq!(server.requests().len(), 1);
}

// ---- error mapping --------------------------------------------------------------------------

#[tokio::test]
async fn invalid_auth_over_http_200_is_invalid_api_key() {
    let server = TestServer::start(|_, _| Resp::ok("invalid_auth.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidApiKey);
    assert_eq!(server.requests().len(), 1, "not retried");
}

#[tokio::test]
async fn http_401_is_invalid_api_key() {
    let server = TestServer::start(|_, _| Resp::json(401, "{}")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidApiKey);
}

#[tokio::test]
async fn rate_limit_minute_is_rate_limited_with_retry_after() {
    let server = TestServer::start(|_, n| {
        let resp = Resp::ok("rate_limit_minute.json");
        if n == 0 {
            resp.with_header("retry-after", "7")
        } else {
            resp
        }
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(e.retry_after_ms, Some(7000));
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(
        e.retry_after_ms,
        Some(60_000),
        "default without Retry-After"
    );
}

#[tokio::test]
async fn rate_limit_day_is_quota_exhausted_and_short_circuits_the_next_call() {
    let server = TestServer::start(|_, _| Resp::ok("rate_limit_day.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::QuotaExhausted);
    assert_eq!(p.quota_status().unwrap().day_remaining, Some(0));
    let again = search(&p, &text("x"), 1).await.unwrap_err();
    assert_eq!(again.kind, ErrorKind::QuotaExhausted);
    let detail = p.detail("1", &CancellationToken::new()).await.unwrap_err();
    assert_eq!(detail.kind, ErrorKind::QuotaExhausted);
    assert_eq!(
        server.requests().len(),
        1,
        "no request once the day is spent"
    );
}

#[tokio::test]
async fn http_429_with_retry_after_is_rate_limited() {
    let server =
        TestServer::start(|_, _| Resp::json(429, "{}").with_header("retry-after", "120")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::RateLimited);
    assert_eq!(e.retry_after_ms, Some(120_000));
    assert_eq!(
        server.requests().len(),
        1,
        "a long Retry-After is not waited for"
    );
}

#[tokio::test]
async fn unknown_provider_error_and_bad_bodies_are_invalid_response() {
    let server = TestServer::start(|r, _| {
        if r.path_and_query.contains("page=2") {
            Resp::json(200, "<html>oops</html>")
        } else {
            Resp::json(200, r#"{"success":false,"error":"weird error!"}"#)
        }
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
    assert!(e.detail.contains("weirderror"), "sanitised: {}", e.detail);
    let e = search(&p, &SearchQuery::default(), 2).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
}

#[tokio::test]
async fn server_errors_and_403_are_mapped() {
    let server = TestServer::start(|r, _| {
        if r.path_and_query.contains("page=2") {
            Resp::json(403, "{}")
        } else {
            Resp::json(404, "{}")
        }
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default(), 1)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::NotFound
    );
    assert_eq!(
        search(&p, &SearchQuery::default(), 2)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::ContentRestricted
    );
}

// ---- tag suggestions ------------------------------------------------------------------------

#[tokio::test]
async fn tag_suggestions_use_the_catalog_count_and_drop_empty_tags() {
    let server = TestServer::start(|_, _| Resp::ok("tags.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let c = CancellationToken::new();
    let mobile = p.tag_suggestions(" naruto ", None, &c).await.unwrap();
    let got: Vec<_> = mobile.iter().map(|t| (t.id.as_str(), t.count)).collect();
    assert_eq!(
        got,
        [
            ("246230", Some(370)),
            ("22232", Some(73)),
            ("257586", Some(11)),
            ("141789", Some(1)),
            ("257582", Some(4)),
        ]
    );
    assert_eq!(mobile[0].name, "Naruto");
    let desktop = p
        .tag_suggestions("naruto", Some(Catalog::Desktop), &c)
        .await
        .unwrap();
    assert_eq!(desktop.len(), 14);
    assert_eq!(desktop[0].count, Some(5658));
    let reqs = server.requests();
    assert_eq!(reqs[0].path(), "/4.0/tags");
    assert_eq!(reqs[0].query_without_auth(), "term=naruto");
}

#[tokio::test]
async fn tag_suggestion_terms_are_validated_locally() {
    let server = TestServer::start(|_, _| Resp::ok("tags.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let c = CancellationToken::new();
    for bad in ["", "   ", &"x".repeat(65)] {
        assert_eq!(
            p.tag_suggestions(bad, None, &c).await.unwrap_err().kind,
            ErrorKind::InvalidQuery
        );
    }
    assert!(p.tag_suggestions(&"x".repeat(64), None, &c).await.is_ok());
    assert_eq!(server.requests().len(), 1);
}

// ---- quota ----------------------------------------------------------------------------------

#[tokio::test]
async fn quota_headers_are_captured_on_authenticated_calls() {
    let server = TestServer::start(|_, _| {
        listing()
            .with_header("x-ratelimit-limit", "30")
            .with_header("x-ratelimit-remaining", "25")
            .with_header("x-ratelimit-limit-day", "500")
            .with_header("x-ratelimit-remaining-day", "412")
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    assert_eq!(p.quota_status(), None);
    search(&p, &SearchQuery::default(), 1).await.unwrap();
    let q = p.quota_status().unwrap();
    assert_eq!(q.provider_id, "alpha-coders");
    assert_eq!(
        (
            q.minute_limit,
            q.minute_remaining,
            q.day_limit,
            q.day_remaining
        ),
        (Some(30), Some(25), Some(500), Some(412))
    );
    assert!(q.observed_at > 0);
}

#[tokio::test]
async fn zero_day_remaining_header_short_circuits_the_next_request() {
    let server =
        TestServer::start(|_, _| listing().with_header("x-ratelimit-remaining-day", "0")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    search(&p, &SearchQuery::default(), 1).await.unwrap();
    let e = search(&p, &SearchQuery::default(), 2).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::QuotaExhausted);
    assert_eq!(server.requests().len(), 1);
    // refresh_quota does not spend another request either; it reports what is known.
    let snap = p
        .refresh_quota(&CancellationToken::new())
        .await
        .unwrap()
        .unwrap();
    assert_eq!(snap.day_remaining, Some(0));
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn refresh_quota_reads_query_count() {
    let server = TestServer::start(|_, _| Resp::ok("query_count.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let q = p
        .refresh_quota(&CancellationToken::new())
        .await
        .unwrap()
        .unwrap();
    assert_eq!(
        (
            q.minute_limit,
            q.minute_remaining,
            q.day_limit,
            q.day_remaining,
            q.max_page
        ),
        (Some(30), Some(29), Some(500), Some(488), Some(200))
    );
    assert_eq!(q.tier.as_deref(), Some("personal"));
    assert_eq!(p.quota_status(), Some(q));
    assert_eq!(server.requests()[0].path(), "/4.0/query-count");
}

#[tokio::test]
async fn validate_credential_true_false_and_errors() {
    let server = TestServer::start(|r, _| match r.auth.as_deref() {
        Some("good-key") => Resp::ok("query_count.json"),
        Some("boom-key") => Resp::json(500, "{}"),
        _ => Resp::ok("invalid_auth.json"),
    })
    .await;
    let creds = CredentialStore::default();
    let p = provider_for(&server, &creds, fast_http());
    assert!(p.validate_credential(" good-key ").await.unwrap());
    assert_eq!(
        p.quota_status(),
        None,
        "a candidate key never feeds the stored key's tracker"
    );
    assert!(!p.validate_credential("wrong-key").await.unwrap());
    assert_eq!(
        p.validate_credential("boom-key").await.unwrap_err().kind,
        ErrorKind::ConnectionFailure
    );
    let before = server.requests().len();
    assert!(!p.validate_credential("has space").await.unwrap());
    assert!(!p.validate_credential("").await.unwrap());
    assert_eq!(
        server.requests().len(),
        before,
        "malformed keys never leave the device"
    );
    assert!(
        !creds.has("alpha-coders"),
        "validation does not store the key"
    );
}

// ---- image hosts and registry ---------------------------------------------------------------

#[tokio::test]
async fn image_host_policy() {
    let p = AlphaCodersProvider::new(fast_http(), CredentialStore::default(), None).unwrap();
    for ok in [
        "https://mfiles.alphacoders.com/101/1013143.png",
        "https://images4.alphacoders.com/140/thumb-350-1405510.webp",
        "https://IMAGES.alphacoders.com/1/2.jpg",
    ] {
        assert!(p.is_image_url(ok), "{ok}");
    }
    for bad in [
        "https://api.alphacoders.com/4.0/contents",
        "http://mfiles.alphacoders.com/1.png",
        "https://mfiles.alphacoders.com:8443/1.png",
        "https://alphacoders.com/1.png",
        "https://evilalphacoders.com/1.png",
        "https://mfiles.alphacoders.com.evil.net/1.png",
        "https://wallhaven.cc/x.png",
        "not a url",
    ] {
        assert!(!p.is_image_url(bad), "{bad}");
    }
}

#[tokio::test]
async fn override_host_counts_as_image_host() {
    let server = TestServer::start(|_, _| listing()).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    assert!(p.is_image_url(&format!("{}/img/x", server.origin())));
    assert!(!p.is_image_url("http://127.0.0.1:1/img/x"));
}

#[tokio::test]
async fn registry_registers_alpha_coders_after_wallhaven_with_override() {
    let server = TestServer::start(|_, _| listing()).await;
    let mut overrides = HashMap::new();
    overrides.insert("alpha-coders".to_string(), server.origin());
    let reg = ProviderRegistry::new(fast_http(), creds_with_key(), &overrides);
    let ids: Vec<_> = reg.descriptors().into_iter().map(|d| d.id).collect();
    // Only the two active providers, in drawer order; retired ones are never registered.
    assert_eq!(ids, ["wallhaven", "alpha-coders"]);
    let d = reg.get("alpha-coders").unwrap().descriptor().clone();
    assert_eq!(d.auth, AuthMode::RequiredApiKey);
    assert_eq!(d.display_name, "Alpha Coders");
    assert_eq!(
        d.quota,
        Some(QuotaPolicy {
            per_minute: 30,
            per_day: Some(500)
        })
    );
    assert_eq!(
        d.key_help_url.as_deref(),
        Some("https://api.alphacoders.com/api/instructions")
    );
    assert!(d.content_notice.unwrap().contains("non commercial"));
    let page = reg
        .get("alpha-coders")
        .unwrap()
        .search(
            &SearchQuery::default(),
            PageRequest::Page(1),
            &CancellationToken::new(),
        )
        .await
        .unwrap();
    assert_eq!(page.items.len(), 29);
}

// ---- credential leak checks -----------------------------------------------------------------

#[tokio::test]
async fn key_never_leaks_into_errors_logs_or_image_urls() {
    let logs = LogCapture::default();
    let _guard = logs.install();
    let mut seen: Vec<String> = Vec::new();

    let scripted = TestServer::start(|r, _| {
        let p = &r.path_and_query;
        if p.contains("sort=highest_rated") {
            Resp::ok("invalid_auth.json")
        } else if p.contains("page=2") {
            Resp::ok("rate_limit_minute.json")
        } else if p.contains("page=3") {
            Resp::ok("rate_limit_day.json")
        } else if p.contains("page=4") {
            Resp::json(
                500,
                "{\"leak\":\"TESTKEY-not-a-real-alpha-key-0123456789\"}",
            )
        } else if p.contains("page=5") {
            Resp::json(200, "garbage")
        } else if p.contains("page=6") {
            Resp::json(429, "{}").with_header("retry-after", "120")
        } else if r.path() == "/4.0/contents/1" {
            Resp::json(200, "{\"content\":{}}")
        } else {
            listing()
        }
    })
    .await;

    let creds = creds_with_key();
    let c = CancellationToken::new();
    for page in [2, 3, 4, 5, 6] {
        // Day exhaustion is sticky: use a fresh provider per probe.
        let p = provider_for(&scripted, &creds, fast_http());
        let e = search(&p, &SearchQuery::default(), page).await.unwrap_err();
        seen.push(format!("{e} | {e:?}"));
    }
    let p = provider_for(&scripted, &creds, fast_http());
    let hr = SearchQuery {
        sort: SortKey::HighestRated,
        ..Default::default()
    };
    let e = search(&p, &hr, 1).await.unwrap_err();
    seen.push(format!("{e} | {e:?}"));
    let e = p.detail("1", &c).await.unwrap_err();
    seen.push(format!("{e} | {e:?}"));
    let e = p.validate_credential(KEY).await;
    seen.push(format!("{e:?}"));

    // Success path: image URLs and normalised items never contain the key.
    let p = provider_for(&scripted, &creds, fast_http());
    let page = search(&p, &SearchQuery::default(), 1).await.unwrap();
    for i in &page.items {
        for u in [&i.thumb_url, &i.preview_url, &i.original_url, &i.page_url] {
            assert!(!u.contains("TESTKEY") && !u.contains("auth="), "{u}");
        }
    }
    seen.push(format!("{:?}", p.quota_status()));
    seen.push(format!("{:?}", p.descriptor()));

    for s in &seen {
        assert!(!s.contains("TESTKEY"), "key leaked: {s}");
    }
    let log = logs.text();
    assert!(!log.is_empty(), "the capture must actually record events");
    assert!(!log.contains("TESTKEY"), "key leaked in logs: {log}");
    assert!(
        !log.contains("auth="),
        "credential parameter in logs: {log}"
    );
}

#[tokio::test]
async fn redirect_to_another_host_is_refused_and_the_key_is_not_forwarded() {
    let target = TestServer::start(|_, _| listing()).await;
    let target_url = format!("{}/4.0/contents", target.origin());
    let source =
        TestServer::start(move |_, _| Resp::json(302, "").with_header("location", &target_url))
            .await;
    let logs = LogCapture::default();
    let _guard = logs.install();
    let p = provider_for(&source, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
    assert!(!format!("{e} {e:?}").contains("TESTKEY"));
    assert!(
        target.requests().is_empty(),
        "redirect target was never contacted"
    );
    assert_eq!(source.requests().len(), 1);
    assert!(!logs.text().contains("TESTKEY"));
}

// ---- QA fixes: 429 handling, credential change, validation, tag cache ---------------------

#[tokio::test]
async fn http_429_day_window_is_quota_exhausted_and_never_retried() {
    for resp in [
        Resp::json(
            429,
            r#"{"success":false,"error":"rate_limit","window":"day"}"#,
        ),
        Resp::json(429, "{}").with_header("x-ratelimit-remaining-day", "0"),
        Resp::json(429, "{}").with_header("retry-after", "7200"),
    ] {
        let server = TestServer::start(move |_, _| resp.clone()).await;
        let p = provider_for(&server, &creds_with_key(), fast_http());
        let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
        assert_eq!(e.kind, ErrorKind::QuotaExhausted);
        assert_eq!(p.quota_status().unwrap().day_remaining, Some(0));
        let again = search(&p, &SearchQuery::default(), 2).await.unwrap_err();
        assert_eq!(again.kind, ErrorKind::QuotaExhausted);
        assert_eq!(server.requests().len(), 1, "no retry, no further request");
    }
}

#[tokio::test]
async fn http_429_minute_window_is_not_retried_and_fails_fast_afterwards() {
    let server =
        TestServer::start(|_, _| Resp::json(429, "{}").with_header("retry-after", "60")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let e = search(&p, &SearchQuery::default(), 1).await.unwrap_err();
    assert_eq!(
        (e.kind, e.retry_after_ms),
        (ErrorKind::RateLimited, Some(60_000))
    );
    assert_eq!(server.requests().len(), 1, "a 429 is never retried");
    let again = tokio::time::timeout(
        std::time::Duration::from_secs(2),
        search(&p, &SearchQuery::default(), 1),
    )
    .await
    .expect("must not wait out the penalty window")
    .unwrap_err();
    assert_eq!(again.kind, ErrorKind::RateLimited);
    assert!(again.retry_after_ms.unwrap() > 50_000);
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn credential_change_resets_the_quota_state() {
    let server = TestServer::start(|_, _| Resp::ok("rate_limit_day.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    assert_eq!(
        search(&p, &SearchQuery::default(), 1)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::QuotaExhausted
    );
    p.credential_changed();
    assert_eq!(p.quota_status(), None);
    // The new key gets a fresh attempt: a request goes out again.
    let _ = search(&p, &SearchQuery::default(), 1).await;
    assert_eq!(server.requests().len(), 2);
}

#[tokio::test]
async fn validating_a_candidate_key_does_not_touch_the_stored_keys_quota() {
    let server = TestServer::start(|r, _| match r.auth.as_deref() {
        Some("other-key") => Resp::ok("query_count.json"),
        _ => listing().with_header("x-ratelimit-remaining-day", "400"),
    })
    .await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    search(&p, &SearchQuery::default(), 1).await.unwrap();
    let before = p.quota_status().unwrap();
    assert!(p.validate_credential("other-key").await.unwrap());
    assert_eq!(p.quota_status().unwrap(), before);
}

#[tokio::test]
async fn tag_suggestions_are_cached_and_short_terms_cost_nothing() {
    let server = TestServer::start(|_, _| Resp::ok("tags.json")).await;
    let p = provider_for(&server, &creds_with_key(), fast_http());
    let c = CancellationToken::new();
    assert!(p.tag_suggestions("n", None, &c).await.unwrap().is_empty());
    assert_eq!(server.requests().len(), 0, "one character: no request");
    let a = p.tag_suggestions("Naruto", None, &c).await.unwrap();
    let b = p.tag_suggestions("  naruto ", None, &c).await.unwrap();
    assert_eq!(a, b);
    assert_eq!(server.requests().len(), 1, "normalised term hits the cache");
    p.tag_suggestions("naruto", Some(Catalog::Desktop), &c)
        .await
        .unwrap();
    assert_eq!(server.requests().len(), 2, "catalog is part of the key");
}
