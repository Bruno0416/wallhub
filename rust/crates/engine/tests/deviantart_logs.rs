//! Redaction of the DeviantArt OAuth flow. Alone in its binary: tracing caches callsite
//! interest per process, so a capture racing with parallel tests could see nothing.

mod deviantart_support;

use std::collections::HashMap;

use deviantart_support::*;
use engine::data::providers::Provider;
use engine::domain::model::SearchQuery;
use tokio_util::sync::CancellationToken;

fn cancel() -> CancellationToken {
    CancellationToken::new()
}

fn happy(token: String) -> impl Fn(&Req, usize) -> Resp + Send + Sync + 'static {
    move |r, _| match r.path() {
        "/oauth2/token" => Resp::json(200, token.clone()),
        "/oauth2/revoke" => Resp::json(200, r#"{"success":true}"#),
        "/api/v1/oauth2/user/whoami" => Resp::json(200, r#"{"username":"someone"}"#),
        "/api/v1/oauth2/browse/tags" => Resp::ok("browse_page1.json"),
        _ => Resp::json(404, "{}"),
    }
}

fn start(p: &impl Provider) -> HashMap<String, String> {
    let start = p.oauth_start().unwrap();
    url::Url::parse(&start.authorize_url)
        .unwrap()
        .query_pairs()
        .into_owned()
        .collect()
}

#[tokio::test]
async fn secrets_never_reach_the_logs() {
    let logs = LogCapture::default();
    let _guard = logs.install();
    let server = TestServer::start(happy(token_body(ACCESS, Some(REFRESH)))).await;
    let clock = TestClock::new();
    let p = provider(&server, &clock);
    let q = start(&p);
    p.oauth_complete(
        &format!("{REDIRECT}?code=secret-code-123&state={}", q["state"]),
        &cancel(),
    )
    .await
    .unwrap();
    clock.advance(3_600_000);
    p.search(
        &SearchQuery::default(),
        engine::data::providers::PageRequest::Page(1),
        &cancel(),
    )
    .await
    .unwrap();
    assert!(!format!("{:?}", p.oauth_tokens().unwrap()).contains(ACCESS));
    p.oauth_disconnect(&cancel()).await.unwrap();
    let text = logs.text();
    assert!(text.contains("oauth"), "flow is logged: {text}");
    for secret in [ACCESS, REFRESH, "secret-code-123", q["state"].as_str()] {
        assert!(!text.contains(secret), "{secret} leaked: {text}");
    }
    let verifier = server.requests()[0].form()["code_verifier"].clone();
    assert!(!text.contains(&verifier));
}
