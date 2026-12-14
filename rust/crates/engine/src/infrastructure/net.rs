//! The single HTTP client, error mapping and URL redaction. Owner: provider team (B1), which
//! adds the per-host rate limiter and retry/backoff here.
//!
//! TLS: rustls with the `aws-lc-rs` provider and bundled Mozilla roots (`webpki-roots`), passed
//! as a pre-configured `ClientConfig` so reqwest never uses the platform verifier (which needs
//! JNI on Android). See docs/architecture/networking.md.

use std::collections::{HashMap, VecDeque};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use reqwest::StatusCode;
use tokio::time::Instant;
use tokio_util::sync::CancellationToken;

use crate::domain::error::{CoreError, CoreResult, Redacted};
use crate::domain::model::ErrorKind;

/// Connect timeout for every request.
pub const CONNECT_TIMEOUT: Duration = Duration::from_secs(10);
/// Read timeout between chunks (streaming downloads keep going while bytes arrive).
pub const READ_TIMEOUT: Duration = Duration::from_secs(30);

/// Largest provider JSON body accepted (enforced while streaming).
pub const MAX_API_BODY: usize = 2 * 1024 * 1024;

/// Per-host sliding-window limit for API calls. The default (40 per 60 s) stays below the 45/min
/// Wallhaven documents.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct RateLimitConfig {
    pub max_requests: usize,
    pub window: Duration,
}

impl Default for RateLimitConfig {
    fn default() -> Self {
        Self {
            max_requests: 40,
            window: Duration::from_secs(60),
        }
    }
}

/// Retry schedule for idempotent API GETs. Deterministic (no jitter) so tests can assert it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct RetryPolicy {
    /// Waits before retry 1, 2, ... The number of entries is the maximum number of retries.
    pub backoff: Vec<Duration>,
    /// A `Retry-After` longer than this is not waited for: the error is surfaced instead.
    pub max_retry_after: Duration,
    /// Total time allowed for one attempt (headers and body).
    pub request_timeout: Duration,
    /// Same-host redirects followed manually for API calls.
    pub max_redirects: u8,
}

impl Default for RetryPolicy {
    fn default() -> Self {
        Self {
            backoff: vec![Duration::from_secs(1), Duration::from_secs(2)],
            max_retry_after: Duration::from_secs(30),
            request_timeout: Duration::from_secs(20),
            max_redirects: 3,
        }
    }
}

/// Longest server-imposed block a new call waits for; beyond it the call fails fast.
pub const FAIL_FAST_BLOCK: Duration = Duration::from_secs(5);

/// Sliding-window limiter with an externally imposed block (429 `Retry-After`). Waits are
/// cancellable and use `tokio::time`, so tests can pause the clock.
#[derive(Debug)]
pub struct RateLimiter {
    cfg: RateLimitConfig,
    state: Mutex<LimiterState>,
}

#[derive(Debug, Default)]
struct LimiterState {
    stamps: VecDeque<Instant>,
    blocked_until: Option<Instant>,
}

impl RateLimiter {
    pub fn new(cfg: RateLimitConfig) -> Self {
        Self {
            cfg,
            state: Mutex::new(LimiterState::default()),
        }
    }

    /// Blocks every acquire for `d` (server-imposed wait).
    pub fn block_for(&self, d: Duration) {
        let until = Instant::now() + d;
        let mut st = self.state.lock().unwrap_or_else(|p| p.into_inner());
        if st.blocked_until.is_none_or(|b| b < until) {
            st.blocked_until = Some(until);
        }
    }

    /// Takes one slot, waiting if needed. Returns `Cancelled` if `cancel` fires while waiting.
    pub async fn acquire(&self, cancel: &CancellationToken) -> CoreResult<()> {
        self.acquire_within(cancel, None).await
    }

    /// Like [`acquire`](Self::acquire), but a server-imposed block (429 `Retry-After`) longer than
    /// [`FAIL_FAST_BLOCK`] fails at once with `RateLimited` carrying the remaining wait, instead
    /// of parking the caller. Ordinary pacing waits are still awaited.
    pub async fn acquire_or_fail_fast(&self, cancel: &CancellationToken) -> CoreResult<()> {
        self.acquire_within(cancel, Some(FAIL_FAST_BLOCK)).await
    }

    async fn acquire_within(
        &self,
        cancel: &CancellationToken,
        max_block: Option<Duration>,
    ) -> CoreResult<()> {
        loop {
            if cancel.is_cancelled() {
                return Err(CoreError::cancelled());
            }
            let wait = {
                let now = Instant::now();
                let mut st = self.state.lock().unwrap_or_else(|p| p.into_inner());
                while st
                    .stamps
                    .front()
                    .is_some_and(|t| now.saturating_duration_since(*t) >= self.cfg.window)
                {
                    st.stamps.pop_front();
                }
                let mut wait = Duration::ZERO;
                if let Some(b) = st.blocked_until {
                    let remaining = b.saturating_duration_since(now);
                    if max_block.is_some_and(|m| remaining > m) {
                        return Err(status_error(
                            StatusCode::TOO_MANY_REQUESTS,
                            Some(remaining.as_millis() as u64),
                        ));
                    }
                    wait = wait.max(remaining);
                }
                if st.stamps.len() >= self.cfg.max_requests.max(1)
                    && let Some(oldest) = st.stamps.front()
                {
                    wait = wait.max((*oldest + self.cfg.window).saturating_duration_since(now));
                }
                if wait.is_zero() {
                    st.stamps.push_back(now);
                    return Ok(());
                }
                wait
            };
            tokio::select! {
                _ = cancel.cancelled() => return Err(CoreError::cancelled()),
                _ = tokio::time::sleep(wait) => {}
            }
        }
    }
}

/// Final answer of an API GET. 2xx and non-retryable statuses (401, 404, ...) are returned as is
/// so callers can interpret them; retryable failures that exhausted their retries are errors.
#[derive(Debug, Clone)]
pub struct ApiResponse {
    pub status: u16,
    pub body: Vec<u8>,
    /// Quota-related headers only (`x-ratelimit-*`, `retry-after`, `x-developer-api-plan`),
    /// names lowercase.
    pub headers: Vec<(String, String)>,
}

impl ApiResponse {
    /// First header named `name` (lowercase) among the kept quota headers.
    pub fn header(&self, name: &str) -> Option<&str> {
        self.headers
            .iter()
            .find(|(k, _)| k == name)
            .map(|(_, v)| v.as_str())
    }
}

/// How a credential travels to a provider API. The value never appears in logs, errors or
/// redirects: query credentials are only attached to the exact host of the request URL.
#[derive(Debug, Clone, Copy)]
pub enum ApiAuth<'a> {
    Header {
        name: &'static str,
        value: &'a Redacted<String>,
    },
    Query {
        param: &'static str,
        value: &'a Redacted<String>,
    },
}

impl ApiResponse {
    /// Maps a non-2xx status to its [`CoreError`].
    pub fn into_success(self) -> CoreResult<Self> {
        if (200..300).contains(&self.status) {
            Ok(self)
        } else {
            Err(status_error(
                StatusCode::from_u16(self.status).unwrap_or(StatusCode::BAD_GATEWAY),
                None,
            ))
        }
    }
}

#[derive(Clone)]
pub struct HttpClient {
    client: reqwest::Client,
    /// Redirect-free client for credentialed API calls: redirects are followed manually and only
    /// within the same host so a key is never forwarded elsewhere.
    api_client: reqwest::Client,
    limiters: Arc<Mutex<HashMap<String, Arc<RateLimiter>>>>,
    /// Per-host limits set by providers (`configure_host`); other hosts use `rate`.
    host_rates: Arc<Mutex<HashMap<String, RateLimitConfig>>>,
    rate: RateLimitConfig,
    retry: RetryPolicy,
}

impl HttpClient {
    pub fn new(user_agent: &str) -> CoreResult<Self> {
        Self::with_policies(
            user_agent,
            RateLimitConfig::default(),
            RetryPolicy::default(),
        )
    }

    /// `user_agent` is supplied by the app (product name and version live in app configuration).
    pub fn with_policies(
        user_agent: &str,
        rate: RateLimitConfig,
        retry: RetryPolicy,
    ) -> CoreResult<Self> {
        let mut roots = rustls::RootCertStore::empty();
        roots.extend(webpki_roots::TLS_SERVER_ROOTS.iter().cloned());
        let provider = Arc::new(rustls::crypto::aws_lc_rs::default_provider());
        let tls = rustls::ClientConfig::builder_with_provider(provider)
            .with_safe_default_protocol_versions()
            .map_err(|e| CoreError::unexpected(format!("tls versions: {e}")))?
            .with_root_certificates(roots)
            .with_no_client_auth();
        let build = |redirect: reqwest::redirect::Policy| {
            reqwest::Client::builder()
                .tls_backend_preconfigured(tls.clone())
                .user_agent(user_agent)
                .connect_timeout(CONNECT_TIMEOUT)
                .read_timeout(READ_TIMEOUT)
                .redirect(redirect)
                .https_only(false)
                .build()
                .map_err(|e| CoreError::unexpected(format!("http client: {}", e.without_url())))
        };
        Ok(Self {
            client: build(reqwest::redirect::Policy::limited(5))?,
            api_client: build(reqwest::redirect::Policy::none())?,
            limiters: Arc::new(Mutex::new(HashMap::new())),
            host_rates: Arc::new(Mutex::new(HashMap::new())),
            rate,
            retry,
        })
    }

    /// The shared limiter of an API host (`host[:port]`).
    pub fn limiter_for(&self, host_key: &str) -> Arc<RateLimiter> {
        let cfg = self
            .host_rates
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .get(host_key)
            .copied()
            .unwrap_or(self.rate);
        let mut map = self.limiters.lock().unwrap_or_else(|p| p.into_inner());
        map.entry(host_key.to_string())
            .or_insert_with(|| Arc::new(RateLimiter::new(cfg)))
            .clone()
    }

    /// Sets the sliding-window limit of one API host (`host[:port]`). Call before the first
    /// request to that host (providers do it when built); a later call replaces the limiter.
    pub fn configure_host(&self, host_key: &str, cfg: RateLimitConfig) {
        let key = host_key.to_ascii_lowercase();
        self.host_rates
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .insert(key.clone(), cfg);
        self.limiters
            .lock()
            .unwrap_or_else(|p| p.into_inner())
            .insert(key, Arc::new(RateLimiter::new(cfg)));
    }

    /// GET against a provider API: shared per-host rate limit, optional `X-API-Key` header (sent
    /// only to `url`'s host; redirects to another host are refused), retries with deterministic
    /// backoff on 429 / 5xx / timeouts / connection resets, cancellation at every await point.
    pub async fn get_api(
        &self,
        url: &url::Url,
        api_key: Option<&Redacted<String>>,
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        let auth = api_key.map(|value| ApiAuth::Header {
            name: "X-API-Key",
            value,
        });
        self.get_api_with(url, auth, cancel).await
    }

    /// [`get_api`](Self::get_api) with an explicit credential placement (header or query).
    pub async fn get_api_with(
        &self,
        url: &url::Url,
        auth: Option<ApiAuth<'_>>,
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        self.get_api_inner(url, auth, cancel, false).await
    }

    /// [`get_api_with`](Self::get_api_with) for providers that interpret 429 themselves (body and
    /// quota headers carry the window): a 429 is returned as an [`ApiResponse`], never retried.
    /// The host limiter is still blocked for the server's `Retry-After`.
    pub async fn get_api_with_429(
        &self,
        url: &url::Url,
        auth: Option<ApiAuth<'_>>,
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        self.get_api_inner(url, auth, cancel, true).await
    }

    async fn get_api_inner(
        &self,
        url: &url::Url,
        auth: Option<ApiAuth<'_>>,
        cancel: &CancellationToken,
        pass_429: bool,
    ) -> CoreResult<ApiResponse> {
        let host_key = host_key(url);
        let limiter = self.limiter_for(&host_key);
        let mut attempt = 0usize;
        loop {
            // The first attempt of a call refuses to sit out a long penalty window; retries of
            // this call wait for the (short, bounded) block they just set.
            if attempt == 0 {
                limiter.acquire_or_fail_fast(cancel).await?;
            } else {
                limiter.acquire(cancel).await?;
            }
            let outcome = self.attempt(url, auth, cancel).await;
            let backoff = self.retry.backoff.get(attempt).copied();
            let (err, wait) = match outcome {
                Ok(r) if r.status == 429 && pass_429 => {
                    if let Some(ms) = r.retry_after_ms {
                        limiter.block_for(Duration::from_millis(ms));
                    }
                    return Ok(ApiResponse {
                        status: r.status,
                        body: r.body,
                        headers: r.headers,
                    });
                }
                Ok(r) if r.status == 429 => {
                    let ra = r.retry_after_ms.map(Duration::from_millis);
                    if let Some(d) = ra.filter(|d| *d > self.retry.max_retry_after) {
                        // Too long to retry here, but the server's penalty window still applies to
                        // every later request on this host.
                        limiter.block_for(d);
                        return Err(status_error(
                            StatusCode::TOO_MANY_REQUESTS,
                            r.retry_after_ms,
                        ));
                    }
                    let wait = ra.or(backoff);
                    if let Some(w) = wait {
                        limiter.block_for(w);
                    }
                    (
                        status_error(StatusCode::TOO_MANY_REQUESTS, r.retry_after_ms),
                        wait,
                    )
                }
                Ok(r) if (500..600).contains(&r.status) => (
                    status_error(
                        StatusCode::from_u16(r.status).unwrap_or(StatusCode::BAD_GATEWAY),
                        None,
                    ),
                    backoff,
                ),
                Ok(r) => {
                    return Ok(ApiResponse {
                        status: r.status,
                        body: r.body,
                        headers: r.headers,
                    });
                }
                Err(e) if matches!(e.kind, ErrorKind::Timeout | ErrorKind::ConnectionFailure) => {
                    (e, backoff)
                }
                Err(e) => return Err(e),
            };
            let Some(wait) = wait else {
                tracing::debug!(kind = ?err.kind, "api request failed, retries exhausted");
                return Err(err);
            };
            tracing::debug!(kind = ?err.kind, attempt, wait_ms = wait.as_millis() as u64, "api retry");
            attempt += 1;
            // A 429 wait is enforced by the limiter on the next acquire; other failures sleep here.
            if err.kind != ErrorKind::RateLimited {
                tokio::select! {
                    _ = cancel.cancelled() => return Err(CoreError::cancelled()),
                    _ = tokio::time::sleep(wait) => {}
                }
            }
        }
    }

    /// One `application/x-www-form-urlencoded` POST (OAuth token and revocation endpoints).
    ///
    /// Never retried (an authorization code is single-use) and never redirected (the form may
    /// carry secrets). Shares the host's rate limiter; a 429 blocks the host for its
    /// `Retry-After` and is returned as a response for the caller to map. Form values never
    /// reach logs or errors.
    pub async fn post_form(
        &self,
        url: &url::Url,
        form: &[(&str, &Redacted<String>)],
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        let limiter = self.limiter_for(&host_key(url));
        limiter.acquire_or_fail_fast(cancel).await?;
        let body = url::form_urlencoded::Serializer::new(String::new())
            .extend_pairs(form.iter().map(|(k, v)| (*k, v.expose().as_str())))
            .finish();
        let work = async {
            let mut resp = self
                .api_client
                .post(url.clone())
                .header(
                    reqwest::header::CONTENT_TYPE,
                    "application/x-www-form-urlencoded",
                )
                .header(reqwest::header::ACCEPT, "application/json")
                .body(body)
                .timeout(self.retry.request_timeout)
                .send()
                .await
                .map_err(map_reqwest_error)?;
            let status = resp.status();
            if status.is_redirection() {
                return Err(CoreError::new(
                    ErrorKind::InvalidResponse,
                    "redirect refused on a form post",
                ));
            }
            let retry_after = retry_after_ms(resp.headers());
            let headers = quota_headers(resp.headers());
            let mut bytes = Vec::new();
            while let Some(chunk) = resp.chunk().await.map_err(map_reqwest_error)? {
                if bytes.len() + chunk.len() > MAX_API_BODY {
                    return Err(CoreError::new(ErrorKind::InvalidResponse, "body too large"));
                }
                bytes.extend_from_slice(&chunk);
            }
            Ok((status.as_u16(), retry_after, bytes, headers))
        };
        let (status, retry_after, body, headers) = tokio::select! {
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            r = work => r?,
        };
        if status == 429
            && let Some(ms) = retry_after
        {
            limiter.block_for(Duration::from_millis(ms));
        }
        Ok(ApiResponse {
            status,
            body,
            headers,
        })
    }

    async fn attempt(
        &self,
        url: &url::Url,
        auth: Option<ApiAuth<'_>>,
        cancel: &CancellationToken,
    ) -> CoreResult<RawResponse> {
        let work = async {
            let mut current = url.clone();
            let mut hops = 0u8;
            loop {
                // `current` never carries the credential: it is added to a per-attempt copy only, so
                // redirect targets are resolved against the credential-free URL.
                let mut target = current.clone();
                let mut header = None;
                match auth {
                    Some(ApiAuth::Header { name, value }) => {
                        let mut v = reqwest::header::HeaderValue::from_str(value.expose())
                            .map_err(|_| {
                                CoreError::new(ErrorKind::InvalidApiKey, "malformed api key")
                            })?;
                        v.set_sensitive(true);
                        header = Some((name, v));
                    }
                    Some(ApiAuth::Query { param, value }) => {
                        if value.expose().is_empty()
                            || !value.expose().bytes().all(|b| b.is_ascii_graphic())
                        {
                            return Err(CoreError::new(
                                ErrorKind::InvalidApiKey,
                                "malformed api key",
                            ));
                        }
                        target.query_pairs_mut().append_pair(param, value.expose());
                    }
                    None => {}
                }
                let mut req = self
                    .api_client
                    .get(target)
                    .timeout(self.retry.request_timeout);
                if let Some((name, value)) = header {
                    req = req.header(name, value);
                }
                let mut resp = req.send().await.map_err(map_reqwest_error)?;
                let status = resp.status();
                if status.is_redirection() {
                    let next = resp
                        .headers()
                        .get(reqwest::header::LOCATION)
                        .and_then(|v| v.to_str().ok())
                        .and_then(|l| current.join(l).ok());
                    let Some(next) = next else {
                        return Err(CoreError::new(ErrorKind::InvalidResponse, "bad redirect"));
                    };
                    // Same scheme and host only: a downgrade to http would expose the API key.
                    if next.scheme() != url.scheme()
                        || host_key(&next) != host_key(url)
                        || hops >= self.retry.max_redirects
                    {
                        return Err(CoreError::new(
                            ErrorKind::InvalidResponse,
                            "cross-host or excessive redirect refused",
                        ));
                    }
                    hops += 1;
                    current = next;
                    continue;
                }
                let retry_after_ms = retry_after_ms(resp.headers());
                let headers = quota_headers(resp.headers());
                let mut body = Vec::new();
                while let Some(chunk) = resp.chunk().await.map_err(map_reqwest_error)? {
                    if body.len() + chunk.len() > MAX_API_BODY {
                        return Err(CoreError::new(ErrorKind::InvalidResponse, "body too large"));
                    }
                    body.extend_from_slice(&chunk);
                }
                return Ok(RawResponse {
                    status: status.as_u16(),
                    retry_after_ms,
                    body,
                    headers,
                });
            }
        };
        tokio::select! {
            _ = cancel.cancelled() => Err(CoreError::cancelled()),
            r = work => r,
        }
    }

    pub fn inner(&self) -> &reqwest::Client {
        &self.client
    }
}

struct RawResponse {
    status: u16,
    retry_after_ms: Option<u64>,
    body: Vec<u8>,
    headers: Vec<(String, String)>,
}

/// Keeps only quota headers (bounded: names and values are short, at most 16 entries).
fn quota_headers(h: &reqwest::header::HeaderMap) -> Vec<(String, String)> {
    h.iter()
        .filter(|(k, _)| {
            let n = k.as_str();
            n.starts_with("x-ratelimit-") || n == "retry-after" || n == "x-developer-api-plan"
        })
        .filter_map(|(k, v)| {
            let v = v.to_str().ok()?.trim();
            (v.len() <= 64).then(|| (k.as_str().to_ascii_lowercase(), v.to_string()))
        })
        .take(16)
        .collect()
}

/// `host[:port]` identity used as limiter key and for same-host checks.
pub fn host_key(url: &url::Url) -> String {
    match (url.host_str(), url.port()) {
        (Some(h), Some(p)) => format!("{}:{p}", h.to_ascii_lowercase()),
        (Some(h), None) => h.to_ascii_lowercase(),
        _ => String::new(),
    }
}

/// Maps a transport error to a stable kind. The URL is stripped so nothing sensitive is logged.
pub fn map_reqwest_error(e: reqwest::Error) -> CoreError {
    let kind = if e.is_timeout() {
        ErrorKind::Timeout
    } else if e.is_connect() {
        if is_offline(&e) {
            ErrorKind::Offline
        } else {
            ErrorKind::ConnectionFailure
        }
    } else if e.is_decode() || e.is_body() {
        ErrorKind::InvalidResponse
    } else if let Some(status) = e.status() {
        return status_error(status, None);
    } else {
        ErrorKind::ConnectionFailure
    };
    CoreError::new(kind, e.without_url().to_string())
}

fn is_offline(e: &reqwest::Error) -> bool {
    // DNS failure is the usual symptom of having no network at all.
    let mut source: Option<&dyn std::error::Error> = Some(e);
    while let Some(s) = source {
        let text = s.to_string().to_ascii_lowercase();
        if text.contains("dns")
            || text.contains("failed to lookup")
            || text.contains("network is unreachable")
        {
            return true;
        }
        source = s.source();
    }
    false
}

/// Maps a non-success HTTP status. `retry_after_ms` comes from a `Retry-After` header if any.
pub fn status_error(status: StatusCode, retry_after_ms: Option<u64>) -> CoreError {
    let kind = match status.as_u16() {
        401 => ErrorKind::InvalidApiKey,
        403 => ErrorKind::ContentRestricted,
        404 | 410 => ErrorKind::NotFound,
        408 => ErrorKind::Timeout,
        429 => ErrorKind::RateLimited,
        400 | 422 => ErrorKind::InvalidQuery,
        500..=599 => ErrorKind::ConnectionFailure,
        _ => ErrorKind::InvalidResponse,
    };
    CoreError::new(kind, format!("http {}", status.as_u16())).with_retry_after(retry_after_ms)
}

/// Parses `Retry-After` (seconds form only; HTTP-date is ignored) into milliseconds.
pub fn retry_after_ms(headers: &reqwest::header::HeaderMap) -> Option<u64> {
    headers
        .get(reqwest::header::RETRY_AFTER)?
        .to_str()
        .ok()?
        .trim()
        .parse::<u64>()
        .ok()
        .map(|s| s.saturating_mul(1000).min(15 * 60 * 1000))
}

/// Removes the query string and fragment of a URL for logs.
pub fn redact_url(url: &str) -> String {
    match url::Url::parse(url) {
        Ok(mut u) => {
            u.set_query(None);
            u.set_fragment(None);
            let _ = u.set_password(None); // cannot fail for http(s) URLs; irrelevant otherwise
            let _ = u.set_username(""); // same as above
            u.to_string()
        }
        Err(_) => "<invalid url>".to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn statuses_map_to_kinds() {
        assert_eq!(
            status_error(StatusCode::UNAUTHORIZED, None).kind,
            ErrorKind::InvalidApiKey
        );
        assert_eq!(
            status_error(StatusCode::NOT_FOUND, None).kind,
            ErrorKind::NotFound
        );
        let e = status_error(StatusCode::TOO_MANY_REQUESTS, Some(3000));
        assert_eq!(
            (e.kind, e.retry_after_ms),
            (ErrorKind::RateLimited, Some(3000))
        );
        assert_eq!(
            status_error(StatusCode::BAD_GATEWAY, None).kind,
            ErrorKind::ConnectionFailure
        );
    }

    #[test]
    fn retry_after_seconds_parsed_and_capped() {
        let mut h = reqwest::header::HeaderMap::new();
        h.insert(reqwest::header::RETRY_AFTER, "7".parse().unwrap());
        assert_eq!(retry_after_ms(&h), Some(7000));
        h.insert(reqwest::header::RETRY_AFTER, "99999".parse().unwrap());
        assert_eq!(retry_after_ms(&h), Some(900_000));
        h.insert(
            reqwest::header::RETRY_AFTER,
            "Wed, 21 Oct 2015 07:28:00 GMT".parse().unwrap(),
        );
        assert_eq!(retry_after_ms(&h), None);
    }

    #[test]
    fn redact_url_strips_query_and_userinfo() {
        assert_eq!(
            redact_url("https://user:pw@wallhaven.cc/api/v1/search?apikey=SECRET&q=x"),
            "https://wallhaven.cc/api/v1/search"
        );
    }

    #[test]
    fn client_builds_with_bundled_roots() {
        HttpClient::new("0.0.0-test").expect("client");
    }
}
