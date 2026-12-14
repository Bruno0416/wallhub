//! DeviantArt OAuth 2.1 (Authorization Code + PKCE S256, public client): authorize URL, callback
//! validation, token exchange, refresh, expiry, revocation and redaction. Local server only.

mod deviantart_support;

use std::collections::HashMap;

use deviantart_support::*;
use engine::data::providers::Provider;
use engine::data::providers::deviantart::{
    AccountNotifier, EXPIRY_SKEW_MS, PENDING_TTL_MS, challenge_s256, is_valid_verifier,
};
use engine::domain::model::{AccountChanged, ErrorKind, OAuthPendingFlow, OAuthState, SearchQuery};
use std::sync::{Arc, Mutex};
use tokio_util::sync::CancellationToken;

fn cancel() -> CancellationToken {
    CancellationToken::new()
}

/// Starts a flow and returns the authorize URL query.
fn start(p: &impl Provider) -> HashMap<String, String> {
    let start = p.oauth_start().unwrap();
    url::Url::parse(&start.authorize_url)
        .unwrap()
        .query_pairs()
        .into_owned()
        .collect()
}

fn callback(query: &str) -> String {
    format!("{REDIRECT}?{query}")
}

/// Token endpoint answers `token`, whoami answers `someone`, browse answers page 1.
fn happy(token: String) -> impl Fn(&Req, usize) -> Resp + Send + Sync + 'static {
    move |r, _| match r.path() {
        "/oauth2/token" => Resp::json(200, token.clone()),
        "/oauth2/revoke" => Resp::json(200, r#"{"success":true}"#),
        "/api/v1/oauth2/user/whoami" => Resp::json(200, r#"{"username":"someone"}"#),
        "/api/v1/oauth2/browse/tags" => Resp::ok("browse_page1.json"),
        _ => Resp::json(404, r#"{"error":"invalid_request"}"#),
    }
}

#[tokio::test]
async fn authorize_url_carries_every_pkce_parameter() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let start = p.oauth_start().unwrap();
    let url = url::Url::parse(&start.authorize_url).unwrap();
    assert_eq!(url.path(), "/oauth2/authorize");
    assert_eq!(start.expires_at_ms, T0 + PENDING_TTL_MS);
    let q: HashMap<String, String> = url.query_pairs().into_owned().collect();
    assert_eq!(q["response_type"], "code");
    assert_eq!(q["client_id"], CLIENT_ID);
    assert_eq!(q["redirect_uri"], REDIRECT);
    assert_eq!(q["scope"], "basic browse");
    assert_eq!(q["code_challenge_method"], "S256");
    assert_eq!(
        q["code_challenge"].len(),
        43,
        "base64url of a SHA-256 digest"
    );
    assert!(!q["code_challenge"].contains('='));
    assert_eq!(q["state"].len(), 43, "256-bit state");
    assert!(!q.contains_key("client_secret"));
    assert!(!q.contains_key("code_verifier"));
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Pending);
    // A second start replaces the first flow (single pending flow).
    let second = start_state(&p);
    assert_ne!(second, q["state"]);
    assert!(server.requests().is_empty(), "starting makes no request");
}

fn start_state(p: &impl Provider) -> String {
    start(p)["state"].clone()
}

#[tokio::test]
async fn user_denial_cancels_quietly_without_network() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    let e = p
        .oauth_complete(
            &callback(&format!(
                "error=access_denied&error_description=User+denied&state={state}"
            )),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::Cancelled);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn provider_errors_end_the_flow_as_authentication_required() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    let e = p
        .oauth_complete(
            &callback(&format!("error=server_error&state={state}")),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
}

#[tokio::test]
async fn a_wrong_state_is_refused_and_keeps_the_real_flow() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    for bad in [
        callback("code=abc&state=forged"),
        callback("code=abc"),
        callback("error=access_denied&state=forged"),
        // A forged error without our state must not end the real flow either (RFC 6749 4.1.2.1).
        callback("error=access_denied"),
        callback(&format!("code=abc&state={state}&state={state}")),
    ] {
        let e = p.oauth_complete(&bad, &cancel()).await.unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidInput, "{bad}");
        assert_eq!(p.oauth_status().unwrap().state, OAuthState::Pending);
    }
    assert!(server.requests().is_empty());
    // The genuine callback still completes.
    p.oauth_complete(&callback(&format!("code=abc&state={state}")), &cancel())
        .await
        .unwrap();
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Connected);
}

#[tokio::test]
async fn a_missing_code_fails_and_ends_the_flow() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    let e = p
        .oauth_complete(&callback(&format!("state={state}")), &cancel())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn only_the_exact_redirect_uri_is_accepted() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    for wrong in [
        format!("io.github.bruno0416.wallhub:/oauth/other?code=a&state={state}"),
        format!("io.github.bruno0416.wallhub:/oauth/deviantart/x?code=a&state={state}"),
        format!("io.github.bruno0416.evil:/oauth/deviantart?code=a&state={state}"),
        format!("https://www.deviantart.com/oauth/deviantart?code=a&state={state}"),
        "not a uri".to_string(),
    ] {
        let e = p.oauth_complete(&wrong, &cancel()).await.unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidInput, "{wrong}");
    }
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Pending);
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn an_expired_pending_flow_cannot_complete() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    clock.advance(PENDING_TTL_MS + 1);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
    let e = p
        .oauth_complete(&callback(&format!("code=abc&state={state}")), &cancel())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert!(server.requests().is_empty());
}

#[tokio::test]
async fn cancelling_the_flow_returns_to_disconnected() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    assert_eq!(p.oauth_cancel().unwrap().state, OAuthState::Disconnected);
    let e = p
        .oauth_complete(&callback(&format!("code=abc&state={state}")), &cancel())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
}

#[tokio::test]
async fn token_exchange_sends_the_verifier_and_no_secret() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let q = start(&p);
    let status = p
        .oauth_complete(
            &callback(&format!("code=the-code&state={}", q["state"])),
            &cancel(),
        )
        .await
        .unwrap();
    assert_eq!(status.state, OAuthState::Connected);
    assert_eq!(status.username.as_deref(), Some("someone"));
    let reqs = server.requests();
    assert_eq!(reqs[0].method, "POST");
    assert_eq!(reqs[0].path(), "/oauth2/token");
    let form = reqs[0].form();
    assert_eq!(form["grant_type"], "authorization_code");
    assert_eq!(form["client_id"], CLIENT_ID);
    assert_eq!(form["redirect_uri"], REDIRECT);
    assert_eq!(form["code"], "the-code");
    assert!(is_valid_verifier(&form["code_verifier"]));
    assert_eq!(challenge_s256(&form["code_verifier"]), q["code_challenge"]);
    assert!(!form.contains_key("client_secret"));
    assert!(reqs[0].authorization.is_none());
    // whoami carries the new token in the header, never in the URL.
    assert_eq!(reqs[1].path(), "/api/v1/oauth2/user/whoami");
    assert_eq!(
        reqs[1].authorization.as_deref(),
        Some(format!("Bearer {ACCESS}").as_str())
    );
    assert!(!reqs[1].path_and_query.contains(ACCESS));
    let tokens = p.oauth_tokens().unwrap().unwrap();
    assert_eq!(tokens.access_token, ACCESS);
    assert_eq!(tokens.refresh_token.as_deref(), Some(REFRESH));
    assert_eq!(tokens.expires_at_ms, T0 + 3_600_000);
    assert_eq!(tokens.username.as_deref(), Some("someone"));
    assert!(p.has_account());
}

#[tokio::test]
async fn a_refused_code_exchange_fails_and_the_code_is_not_reused() {
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => Resp::json(
            400,
            r#"{"error":"invalid_request","error_description":"Incorrect authorization code."}"#,
        ),
        _ => Resp::json(404, "{}"),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    let cb = callback(&format!("code=bad&state={state}"));
    let e = p.oauth_complete(&cb, &cancel()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
    let e = p.oauth_complete(&cb, &cancel()).await.unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(server.requests().len(), 1, "no second exchange");
}

#[tokio::test]
async fn a_token_response_without_bearer_type_is_rejected() {
    let server = TestServer::start(|_, _| {
        Resp::json(
            200,
            r#"{"access_token":"x-1","token_type":"mac","expires_in":3600}"#,
        )
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let state = start_state(&p);
    let e = p
        .oauth_complete(&callback(&format!("code=c&state={state}")), &cancel())
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
    assert!(!p.has_account());
}

#[tokio::test]
async fn a_token_close_to_expiry_is_refreshed_before_the_request() {
    let server = TestServer::start(happy(token_body(NEW_ACCESS, None))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + EXPIRY_SKEW_MS / 2)))
        .unwrap();
    let rev = p.oauth_status().unwrap().token_revision;
    p.search(
        &SearchQuery::default(),
        engine::data::providers::PageRequest::Page(1),
        &cancel(),
    )
    .await
    .unwrap();
    let reqs = server.requests();
    assert_eq!(reqs[0].path(), "/oauth2/token");
    let form = reqs[0].form();
    assert_eq!(form["grant_type"], "refresh_token");
    assert_eq!(form["refresh_token"], REFRESH);
    assert_eq!(form["client_id"], CLIENT_ID);
    assert!(!form.contains_key("client_secret"));
    assert_eq!(
        reqs[1].authorization.as_deref(),
        Some(format!("Bearer {NEW_ACCESS}").as_str())
    );
    let t = p.oauth_tokens().unwrap().unwrap();
    assert_eq!(t.access_token, NEW_ACCESS);
    assert_eq!(
        t.refresh_token.as_deref(),
        Some(REFRESH),
        "kept when not rotated"
    );
    assert!(p.oauth_status().unwrap().token_revision > rev);
}

#[tokio::test]
async fn a_valid_token_is_used_without_refreshing() {
    let server = TestServer::start(happy(token_body(NEW_ACCESS, None))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    p.search(
        &SearchQuery::default(),
        engine::data::providers::PageRequest::Page(1),
        &cancel(),
    )
    .await
    .unwrap();
    let reqs = server.requests();
    assert_eq!(reqs.len(), 1);
    assert_eq!(
        reqs[0].authorization.as_deref(),
        Some(format!("Bearer {ACCESS}").as_str())
    );
}

#[tokio::test]
async fn a_rejected_token_is_refreshed_once_and_the_request_repeated() {
    let server = TestServer::start(|r, n| match (r.path(), n) {
        ("/api/v1/oauth2/browse/tags", 0) => Resp::json(
            401,
            r#"{"error":"invalid_token","error_description":"Expired oAuth2 user token."}"#,
        ),
        ("/oauth2/token", _) => Resp::json(200, token_body(NEW_ACCESS, Some("test-refresh-111"))),
        ("/api/v1/oauth2/browse/tags", _) => Resp::ok("browse_page1.json"),
        _ => Resp::json(404, "{}"),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    let page = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await
        .unwrap();
    assert!(!page.items.is_empty());
    let paths: Vec<String> = server
        .requests()
        .iter()
        .map(|r| r.path().to_string())
        .collect();
    assert_eq!(
        paths,
        vec![
            "/api/v1/oauth2/browse/tags",
            "/oauth2/token",
            "/api/v1/oauth2/browse/tags"
        ]
    );
    let t = p.oauth_tokens().unwrap().unwrap();
    assert_eq!(t.refresh_token.as_deref(), Some("test-refresh-111"));
}

#[tokio::test]
async fn a_token_rejected_again_after_refresh_requires_reconnecting() {
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => Resp::json(200, token_body(NEW_ACCESS, None)),
        _ => Resp::json(401, r#"{"error":"invalid_token"}"#),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    let e = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(
        server.requests().len(),
        3,
        "one refresh, one repeat, no loop"
    );
    assert_eq!(
        p.oauth_status().unwrap().state,
        OAuthState::ReconnectRequired
    );
    assert!(p.oauth_tokens().unwrap().is_none());
}

#[tokio::test]
async fn a_refused_refresh_requires_reconnecting() {
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => Resp::json(400, r#"{"error":"invalid_grant"}"#),
        _ => Resp::ok("browse_page1.json"),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 - 1))).unwrap();
    let e = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert_eq!(
        p.oauth_status().unwrap().state,
        OAuthState::ReconnectRequired
    );
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn a_refresh_that_fails_on_the_network_keeps_the_grant() {
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => Resp::json(503, "{}"),
        _ => Resp::ok("browse_page1.json"),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 - 1))).unwrap();
    let e = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::ConnectionFailure);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Connected);
}

#[tokio::test]
async fn without_an_account_no_request_is_made() {
    let server = TestServer::start(happy(token_body(ACCESS, None))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let e = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::AuthenticationRequired);
    assert!(server.requests().is_empty());
    assert!(!p.has_account());
}

#[tokio::test]
async fn disconnect_revokes_the_grant_and_forgets_it() {
    let server = TestServer::start(happy(token_body(ACCESS, None))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    let status = p.oauth_disconnect(&cancel()).await.unwrap();
    assert_eq!(status.state, OAuthState::Disconnected);
    assert!(status.username.is_none());
    assert!(p.oauth_tokens().unwrap().is_none());
    let reqs = server.requests();
    assert_eq!(reqs.len(), 1);
    assert_eq!(
        (reqs[0].method.as_str(), reqs[0].path()),
        ("POST", "/oauth2/revoke")
    );
    assert_eq!(reqs[0].form()["token"], REFRESH);
    assert!(reqs[0].authorization.is_none());
}

#[tokio::test]
async fn disconnect_forgets_the_grant_even_when_revocation_fails() {
    let server = TestServer::start(|_, _| Resp::json(500, "{}")).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + 3_600_000))).unwrap();
    assert_eq!(
        p.oauth_disconnect(&cancel()).await.unwrap().state,
        OAuthState::Disconnected
    );
    assert!(!p.has_account());
    // Disconnecting again is a no-op without a request.
    p.oauth_disconnect(&cancel()).await.unwrap();
    assert_eq!(server.requests().len(), 1);
}

#[tokio::test]
async fn restore_validates_and_clears() {
    let server = TestServer::start(happy(token_body(ACCESS, None))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let mut bad = tokens(T0);
    bad.access_token = "has space".into();
    assert_eq!(
        p.oauth_restore(Some(bad)).unwrap_err().kind,
        ErrorKind::InvalidInput
    );
    assert_eq!(
        p.oauth_restore(Some(tokens(T0))).unwrap().state,
        OAuthState::Connected
    );
    assert_eq!(
        p.oauth_restore(None).unwrap().state,
        OAuthState::Disconnected
    );
    assert!(server.requests().is_empty());
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn disconnecting_during_a_refresh_does_not_bring_the_grant_back() {
    // The token endpoint is slow; the user disconnects while the refresh is in flight.
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => {
            std::thread::sleep(std::time::Duration::from_millis(400));
            Resp::json(200, token_body(NEW_ACCESS, Some("test-refresh-late")))
        }
        "/oauth2/revoke" => Resp::json(200, r#"{"success":true}"#),
        "/api/v1/oauth2/browse/tags" => Resp::ok("browse_page1.json"),
        _ => Resp::json(404, r#"{"error":"invalid_request"}"#),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + EXPIRY_SKEW_MS / 2)))
        .unwrap();
    let (search_cancel, disconnect_cancel) = (cancel(), cancel());
    let query = SearchQuery::default();
    let (search, status) = tokio::join!(
        p.search(
            &query,
            engine::data::providers::PageRequest::Page(1),
            &search_cancel,
        ),
        async {
            tokio::time::sleep(std::time::Duration::from_millis(100)).await;
            p.oauth_disconnect(&disconnect_cancel).await.unwrap()
        }
    );
    assert_eq!(status.state, OAuthState::Disconnected);
    assert_eq!(search.unwrap_err().kind, ErrorKind::AuthenticationRequired);
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Disconnected);
    assert!(
        p.oauth_tokens().unwrap().is_none(),
        "the late pair is not stored"
    );
    let revoked: Vec<String> = server
        .requests()
        .iter()
        .filter(|r| r.path() == "/oauth2/revoke")
        .map(|r| r.form()["token"].clone())
        .collect();
    assert_eq!(
        revoked,
        vec![REFRESH.to_string(), "test-refresh-late".to_string()]
    );
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn concurrent_requests_share_one_refresh() {
    // Three requests find the same expiring token; a rotating refresh token is single use, so
    // only one refresh may reach the server and every request must use its result.
    let server = TestServer::start(|r, _| match r.path() {
        "/oauth2/token" => {
            std::thread::sleep(std::time::Duration::from_millis(200));
            Resp::json(200, token_body(NEW_ACCESS, Some("test-refresh-rotated")))
        }
        "/api/v1/oauth2/browse/tags" => Resp::ok("browse_page1.json"),
        _ => Resp::json(404, r#"{"error":"invalid_request"}"#),
    })
    .await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    p.oauth_restore(Some(tokens(T0 + EXPIRY_SKEW_MS / 2)))
        .unwrap();
    let query = SearchQuery::default();
    let (c1, c2, c3) = (cancel(), cancel(), cancel());
    let page = engine::data::providers::PageRequest::Page;
    let (a, b, c) = tokio::join!(
        p.search(&query, page(1), &c1),
        p.search(&query, page(1), &c2),
        p.search(&query, page(1), &c3),
    );
    a.unwrap();
    b.unwrap();
    c.unwrap();
    let reqs = server.requests();
    assert_eq!(
        reqs.iter().filter(|r| r.path() == "/oauth2/token").count(),
        1,
        "one refresh for all waiting requests"
    );
    let bearer = format!("Bearer {NEW_ACCESS}");
    assert!(
        reqs.iter()
            .filter(|r| r.path() == "/api/v1/oauth2/browse/tags")
            .all(|r| r.authorization.as_deref() == Some(bearer.as_str()))
    );
    let t = p.oauth_tokens().unwrap().unwrap();
    assert_eq!(t.refresh_token.as_deref(), Some("test-refresh-rotated"));
}

// --- Process death during sign-in (OAuth-01) and grant change events (OAuth-03) ---

#[tokio::test]
async fn a_pending_flow_survives_process_death_and_completes_once() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let before = provider(&server, &clock);
    let q = start(&before);
    let saved = before
        .oauth_pending()
        .unwrap()
        .expect("pending flow exported");
    assert_eq!(saved.state, q["state"]);
    assert_eq!(challenge_s256(&saved.code_verifier), q["code_challenge"]);
    assert!(
        !format!("{saved:?}").contains(&saved.code_verifier),
        "Debug is redacted"
    );
    drop(before); // the process dies while the browser is in front

    let after = provider(&server, &clock);
    assert_eq!(
        after.oauth_status().unwrap().state,
        OAuthState::Disconnected
    );
    assert!(after.oauth_restore_pending(saved.clone()).unwrap());
    assert_eq!(after.oauth_status().unwrap().state, OAuthState::Pending);
    let cb = callback(&format!("code=the-code&state={}", q["state"]));
    let status = after.oauth_complete(&cb, &cancel()).await.unwrap();
    assert_eq!(status.state, OAuthState::Connected);
    // The verifier of the original flow was sent.
    let form = server.requests()[0].form();
    assert_eq!(form["code_verifier"], saved.code_verifier);
    // Single use: the same callback (or the same saved flow) cannot be replayed.
    assert!(after.oauth_pending().unwrap().is_none());
    assert_eq!(
        after.oauth_complete(&cb, &cancel()).await.unwrap_err().kind,
        ErrorKind::AuthenticationRequired
    );
    assert!(
        !after.oauth_restore_pending(saved).unwrap(),
        "an ended flow is never restored"
    );
    assert_eq!(after.oauth_status().unwrap().state, OAuthState::Connected);
}

#[tokio::test]
async fn expired_malformed_or_superseded_pending_flows_are_refused() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let first = provider(&server, &clock);
    start(&first);
    let saved = first.oauth_pending().unwrap().unwrap();

    let p = provider(&server, &clock);
    // Malformed verifier, empty state, expiry beyond a fresh flow's lifetime.
    for bad in [
        OAuthPendingFlow {
            code_verifier: "short".into(),
            ..saved.clone()
        },
        OAuthPendingFlow {
            state: String::new(),
            ..saved.clone()
        },
        OAuthPendingFlow {
            expires_at_ms: clock.now() + PENDING_TTL_MS + 1,
            ..saved.clone()
        },
    ] {
        assert!(!p.oauth_restore_pending(bad).unwrap());
    }
    // A newer flow already pending in memory is never replaced.
    start(&p);
    let newer = p.oauth_pending().unwrap().unwrap();
    assert!(!p.oauth_restore_pending(saved.clone()).unwrap());
    assert_eq!(p.oauth_pending().unwrap().unwrap().state, newer.state);

    // Expired while the process was dead.
    let late = provider(&server, &clock);
    clock.advance(PENDING_TTL_MS);
    assert!(!late.oauth_restore_pending(saved).unwrap());
    assert_eq!(late.oauth_status().unwrap().state, OAuthState::Disconnected);
    assert!(server.requests().is_empty(), "no network for any of this");
}

fn recording_notifier() -> (AccountNotifier, Arc<Mutex<Vec<AccountChanged>>>) {
    let seen = Arc::new(Mutex::new(Vec::new()));
    let notifier = AccountNotifier::default();
    let sink = seen.clone();
    assert!(notifier.install(Arc::new(move |e| sink.lock().unwrap().push(e))));
    (notifier, seen)
}

#[tokio::test]
async fn a_background_refresh_is_announced_with_its_revision() {
    let server = TestServer::start(happy(token_body(NEW_ACCESS, Some("test-refresh-111")))).await;
    let clock = TestClock::new();
    let mut p = provider(&server, &clock);
    let (notifier, seen) = recording_notifier();
    p.set_account_notifier(notifier);
    p.oauth_restore(Some(tokens(T0 + EXPIRY_SKEW_MS / 2)))
        .unwrap();
    assert!(
        seen.lock().unwrap().is_empty(),
        "restore comes from the app itself"
    );
    p.search(
        &SearchQuery::default(),
        engine::data::providers::PageRequest::Page(1),
        &cancel(),
    )
    .await
    .unwrap();
    let events = seen.lock().unwrap().clone();
    assert_eq!(events.len(), 1, "one event for the refresh");
    assert_eq!(events[0].provider_id, "deviantart");
    assert_eq!(
        events[0].token_revision,
        p.oauth_status().unwrap().token_revision
    );
    assert_eq!(
        p.oauth_tokens().unwrap().unwrap().refresh_token.as_deref(),
        Some("test-refresh-111")
    );
}

#[tokio::test]
async fn connect_disconnect_and_a_refused_grant_are_announced() {
    let server = TestServer::start(move |r: &Req, _| match r.path() {
        "/oauth2/token" if r.form()["grant_type"] == "refresh_token" => {
            Resp::json(400, r#"{"error":"invalid_grant"}"#)
        }
        _ => happy(token_body(ACCESS, Some(REFRESH)))(r, 0),
    })
    .await;
    let clock = TestClock::new();
    let mut p = provider(&server, &clock);
    let (notifier, seen) = recording_notifier();
    p.set_account_notifier(notifier);
    let q = start(&p);
    p.oauth_complete(
        &callback(&format!("code=c&state={}", q["state"])),
        &cancel(),
    )
    .await
    .unwrap();
    let after_connect = seen.lock().unwrap().len();
    assert!(after_connect >= 1, "connect announced (and the username)");
    // The provider refuses the refresh: the grant is dropped and that is announced too.
    clock.advance(3_600_000);
    let _ = p
        .search(
            &SearchQuery::default(),
            engine::data::providers::PageRequest::Page(1),
            &cancel(),
        )
        .await;
    assert_eq!(
        p.oauth_status().unwrap().state,
        OAuthState::ReconnectRequired
    );
    let after_refusal = seen.lock().unwrap().len();
    assert!(after_refusal > after_connect);
    p.oauth_disconnect(&cancel()).await.unwrap();
    assert!(
        seen.lock().unwrap().len() > after_refusal,
        "disconnect announced"
    );
    assert!(p.oauth_tokens().unwrap().is_none());
}

// --- Redirect as DeviantArt really sends it (verified against www.deviantart.com) ---

#[tokio::test]
async fn the_redirect_as_deviantart_sends_it_completes() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let q = start(&p);
    // DeviantArt re-serialises `scheme:/path` as `scheme://path` and adds `iss` (RFC 9207).
    let double = REDIRECT.replacen(":/", "://", 1);
    let iss = server.origin();
    let cb = format!(
        "{double}?code=the-code&state={}&iss={}",
        q["state"],
        urlencode(&iss)
    );
    let status = p.oauth_complete(&cb, &cancel()).await.unwrap();
    assert_eq!(status.state, OAuthState::Connected);
    // The token request still carries the registered spelling, exactly.
    assert_eq!(server.requests()[0].form()["redirect_uri"], REDIRECT);
}

#[tokio::test]
async fn a_redirect_naming_another_issuer_is_refused_and_keeps_the_flow() {
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let q = start(&p);
    let cb = callback(&format!(
        "code=c&state={}&iss={}",
        q["state"],
        urlencode("https://evil.example")
    ));
    assert_eq!(
        p.oauth_complete(&cb, &cancel()).await.unwrap_err().kind,
        ErrorKind::InvalidInput
    );
    assert_eq!(p.oauth_status().unwrap().state, OAuthState::Pending);
    assert!(server.requests().is_empty(), "no token exchange");
}

fn urlencode(s: &str) -> String {
    url::form_urlencoded::byte_serialize(s.as_bytes()).collect()
}
