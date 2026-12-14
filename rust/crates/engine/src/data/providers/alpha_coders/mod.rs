//! Alpha Coders provider (API 4.0): client, query builder, normalisation, quota tracking.
//!
//! API facts: docs/providers/alpha-coders.md. The personal API key lives only in the
//! `CredentialStore` and travels only as the `auth` query parameter attached by
//! `HttpClient::get_api_with` to the exact API host; it is never part of a URL built here, nor of
//! a log line, error, cache key or image request. Without a key no request is sent.

mod dto;
mod query;
mod quota;

use std::collections::HashMap;
use std::sync::Mutex;
use std::time::{Duration, Instant};

use tokio_util::sync::CancellationToken;
use url::Url;

pub use dto::{PROVIDER_ID, parse_detail, parse_search};
pub use query::{BuiltRequest, Endpoint, build_request};

use super::{BoxFuture, PageRequest, Provider};
use crate::domain::error::{CoreError, CoreResult, Redacted};
use crate::domain::model::{
    AuthMode, Capabilities, Catalog, ContentRating, DownloadAuthorization, ErrorKind,
    FilterSupport, PaginationKind, ProviderDescriptor, ProviderId, QuotaPolicy, QuotaStatus,
    RatingCapability, SearchPage, SearchQuery, SortKey, TagSuggestion, WallpaperDetail,
};
use crate::infrastructure::net::{ApiAuth, ApiResponse, HttpClient, RateLimitConfig, host_key};
use crate::runtime::CredentialStore;
use quota::QuotaTracker;

pub const PRODUCTION_BASE: &str = "https://api.alphacoders.com/4.0/";
const API_HOST: &str = "api.alphacoders.com";
const IMAGE_HOST_SUFFIX: &str = ".alphacoders.com";
pub const PAGE_SIZE: u32 = 30;
/// Personal plan page cap (docs/providers/alpha-coders.md).
pub const MAX_PAGE: u32 = 200;
/// Wait suggested to the caller for a per-minute rate limit without a `Retry-After`.
const DEFAULT_MINUTE_RETRY_MS: u64 = 60_000;

pub fn descriptor() -> ProviderDescriptor {
    ProviderDescriptor {
        id: PROVIDER_ID.to_string(),
        display_name: "Alpha Coders".to_string(),
        website_url: "https://alphacoders.com".to_string(),
        auth: AuthMode::RequiredApiKey,
        capabilities: capabilities(),
        // Personal plan: 30/min and 500/day (documented); the client limiter stays at 28/min.
        quota: Some(QuotaPolicy {
            per_minute: 30,
            per_day: Some(500),
        }),
        key_help_url: Some("https://api.alphacoders.com/api/instructions".to_string()),
        content_notice: Some(
            "Images are for private personal, non commercial use. All content remains copyright \
             its original holder."
                .to_string(),
        ),
    }
}

pub fn capabilities() -> Capabilities {
    Capabilities {
        text_search: true,
        tag_filters: false,
        uploader_filter: false,
        tag_id_filter: true,
        similar: false,
        file_types: Vec::new(),
        categories: Vec::new(),
        default_categories: Vec::new(),
        ratings: vec![RatingCapability {
            rating: ContentRating::Safe,
            requires_auth: false,
        }],
        sorts: vec![SortKey::DateAdded, SortKey::HighestRated, SortKey::Random],
        default_sort: SortKey::DateAdded,
        sort_order: false,
        time_ranges: Vec::new(),
        default_time_range: None,
        seeded_random: false,
        min_resolution: true,
        exact_resolutions: false,
        ratios: true,
        // `min_ratio` / `max_ratio` ranges express any orientation natively.
        orientation: FilterSupport::Native,
        color_palette: Vec::new(),
        fit_screen: FilterSupport::LocalRefinement,
        pagination: PaginationKind::Page,
        page_size: PAGE_SIZE,
        color_filter: FilterSupport::LocalRefinement,
        catalogs: vec![Catalog::Mobile, Catalog::Desktop],
        default_catalog: Some(Catalog::Mobile),
        random_single_batch: true,
        tag_suggestions: true,
        max_page: Some(MAX_PAGE),
        // Multi-colour search refines loaded pages (provider palette or extracted colours).
        palette_search: FilterSupport::LocalRefinement,
        download: DownloadAuthorization::Authorized,
        tag_exclusion: FilterSupport::LocalRefinement,
    }
}

/// A Retry-After beyond this means the day window, not the minute one.
const DAY_WINDOW_RETRY_SECS: u64 = 3600;
const TAG_CACHE_ENTRIES: usize = 64;
const TAG_CACHE_TTL: Duration = Duration::from_secs(300);
/// Shortest term worth a suggestion request.
const MIN_SUGGEST_CHARS: usize = 2;

type TagKey = (Catalog, String);

/// Small LRU of tag suggestions so typing does not spend one request per keystroke.
#[derive(Default)]
struct TagCache(Mutex<Vec<(TagKey, Instant, Vec<TagSuggestion>)>>);

impl TagCache {
    fn get(&self, key: &TagKey) -> Option<Vec<TagSuggestion>> {
        let mut v = self.0.lock().unwrap_or_else(|p| p.into_inner());
        let pos = v.iter().position(|(k, ..)| k == key)?;
        let entry = v.remove(pos);
        if entry.1.elapsed() > TAG_CACHE_TTL {
            return None;
        }
        let hit = entry.2.clone();
        v.push(entry); // most recently used last
        Some(hit)
    }

    fn put(&self, key: TagKey, value: Vec<TagSuggestion>) {
        let mut v = self.0.lock().unwrap_or_else(|p| p.into_inner());
        v.retain(|(k, ..)| *k != key);
        if v.len() >= TAG_CACHE_ENTRIES {
            v.remove(0);
        }
        v.push((key, Instant::now(), value));
    }
}

/// What a successful provider call yields.
enum Outcome {
    Body(Vec<u8>),
    /// `invalid_page`: the requested page is beyond the end or the plan cap.
    InvalidPage,
}

pub struct AlphaCodersProvider {
    http: HttpClient,
    credentials: CredentialStore,
    base: Url,
    /// Host (and port) of the fixture server when overridden; treated as an image host too.
    override_host: Option<String>,
    descriptor: ProviderDescriptor,
    quota: QuotaTracker,
    tag_cache: TagCache,
}

impl AlphaCodersProvider {
    /// `base_override` is the origin of a fixture server (`http://127.0.0.1:PORT`); `/4.0/` is
    /// appended unless already present. Registers the per-host rate limit on `http`.
    pub fn new(
        http: HttpClient,
        credentials: CredentialStore,
        base_override: Option<&str>,
    ) -> CoreResult<Self> {
        let (base, override_host) = match base_override {
            Some(raw) => {
                let mut url = Url::parse(raw.trim()).map_err(|_| {
                    CoreError::new(ErrorKind::InvalidQuery, "bad base url override")
                })?;
                if !url.path().ends_with("/4.0/") {
                    let path = format!("{}/4.0/", url.path().trim_end_matches('/'));
                    url.set_path(&path);
                }
                let host = host_key(&url);
                (url, Some(host))
            }
            None => (
                Url::parse(PRODUCTION_BASE)
                    .map_err(|e| CoreError::unexpected(format!("base url: {e}")))?,
                None,
            ),
        };
        // 30/min documented for the Personal plan; stay below it.
        http.configure_host(
            &host_key(&base),
            RateLimitConfig {
                max_requests: 28,
                window: Duration::from_secs(60),
            },
        );
        Ok(Self {
            http,
            credentials,
            base,
            override_host,
            descriptor: descriptor(),
            quota: QuotaTracker::default(),
            tag_cache: TagCache::default(),
        })
    }

    fn endpoint(&self, path: &str) -> CoreResult<Url> {
        self.base
            .join(path)
            .map_err(|e| CoreError::unexpected(format!("endpoint: {e}")))
    }

    /// The stored key, or `AuthenticationRequired` (no request is made without one).
    fn require_key(&self) -> CoreResult<Redacted<String>> {
        self.credentials.get(PROVIDER_ID).ok_or_else(|| {
            CoreError::new(
                ErrorKind::AuthenticationRequired,
                "alpha coders needs a personal api key",
            )
        })
    }

    /// Short-circuits when the daily budget was seen empty on the current UTC day.
    fn check_budget(&self) -> CoreResult<()> {
        if self.quota.day_exhausted() {
            return Err(CoreError::new(
                ErrorKind::QuotaExhausted,
                "daily request budget spent",
            ));
        }
        Ok(())
    }

    /// One authenticated GET. `track` feeds the quota tracker (false for a candidate key that is
    /// not the stored one). Updates the quota from headers, maps HTTP statuses and the
    /// `success:false` envelope (HTTP 200 with `invalid_auth` was verified live) to typed errors.
    async fn call(
        &self,
        path: &str,
        params: &[(&'static str, String)],
        key: &Redacted<String>,
        track: bool,
        cancel: &CancellationToken,
    ) -> CoreResult<Outcome> {
        let mut url = self.endpoint(path)?;
        if !params.is_empty() {
            url.query_pairs_mut()
                .extend_pairs(params.iter().map(|(k, v)| (*k, v.as_str())));
        }
        tracing::debug!(endpoint = path, "alpha-coders request");
        let auth = ApiAuth::Query {
            param: "auth",
            value: key,
        };
        let resp = self.http.get_api_with_429(&url, Some(auth), cancel).await?;
        if track {
            self.quota.observe(&resp);
        }
        let retry_after = retry_after_ms(&resp);
        if resp.status == 429 {
            return Err(self.rate_limited(&resp, retry_after, track));
        }
        if !(200..300).contains(&resp.status) {
            return Err(crate::infrastructure::net::status_error(
                reqwest::StatusCode::from_u16(resp.status)
                    .unwrap_or(reqwest::StatusCode::BAD_GATEWAY),
                retry_after,
            ));
        }
        let envelope = dto::parse_envelope(&resp.body)?;
        if envelope.success {
            return Ok(Outcome::Body(resp.body));
        }
        let code = sanitize(envelope.error.as_deref().unwrap_or(""));
        match code.as_str() {
            "invalid_auth" => Err(CoreError::new(
                ErrorKind::InvalidApiKey,
                "alpha coders rejected the api key",
            )),
            "rate_limit" if envelope.window.as_deref() == Some("day") => {
                if track {
                    self.quota.mark_day_spent();
                }
                Err(CoreError::new(
                    ErrorKind::QuotaExhausted,
                    "daily request budget spent",
                ))
            }
            "rate_limit" => {
                if track {
                    self.quota.update(|s| s.minute_remaining = Some(0));
                }
                Err(CoreError::new(ErrorKind::RateLimited, "per-minute limit")
                    .with_retry_after(Some(retry_after.unwrap_or(DEFAULT_MINUTE_RETRY_MS))))
            }
            "invalid_page" => Ok(Outcome::InvalidPage),
            _ => Err(CoreError::new(
                ErrorKind::InvalidResponse,
                format!("provider error {code:?}"),
            )),
        }
    }

    /// HTTP 429: the day window (body `window=day`, an empty day-remaining header or a
    /// Retry-After beyond an hour) is `QuotaExhausted` and marks the day spent; anything else is
    /// the per-minute limit. Never retried.
    fn rate_limited(&self, resp: &ApiResponse, retry_after: Option<u64>, track: bool) -> CoreError {
        let window_day = dto::parse_envelope(&resp.body)
            .ok()
            .is_some_and(|e| e.window.as_deref() == Some("day"));
        let day_header_empty = quota::from_headers(resp)[3] == Some(0);
        let long_wait = resp
            .header("retry-after")
            .and_then(|v| v.trim().parse::<u64>().ok())
            .is_some_and(|s| s > DAY_WINDOW_RETRY_SECS);
        if window_day || day_header_empty || long_wait {
            if track {
                self.quota.mark_day_spent();
            }
            return CoreError::new(ErrorKind::QuotaExhausted, "daily request budget spent");
        }
        if track {
            self.quota.update(|s| s.minute_remaining = Some(0));
        }
        CoreError::new(ErrorKind::RateLimited, "http 429")
            .with_retry_after(Some(retry_after.unwrap_or(DEFAULT_MINUTE_RETRY_MS)))
    }

    async fn do_search(
        &self,
        query: &SearchQuery,
        page: PageRequest,
        cancel: &CancellationToken,
    ) -> CoreResult<SearchPage> {
        let PageRequest::Page(page_no) = page else {
            return Err(CoreError::new(
                ErrorKind::InvalidQuery,
                "alpha coders uses page numbers",
            ));
        };
        let page_no = page_no.max(1);
        let built = build_request(query, &self.descriptor.capabilities, page_no)?;
        let key = self.require_key()?;
        if built.endpoint == Endpoint::Random && page_no > 1 {
            // `random` is one unpaged batch: later pages are empty without a request.
            return Ok(empty_page(page_no, Some(1)));
        }
        self.check_budget()?;
        match self
            .call(&built.path, &built.params, &key, true, cancel)
            .await?
        {
            Outcome::Body(body) => parse_search(&body, page_no),
            Outcome::InvalidPage => {
                tracing::debug!(page = page_no, "alpha-coders invalid_page: end of results");
                Ok(empty_page(page_no, Some(page_no.saturating_sub(1).max(1))))
            }
        }
    }

    async fn do_detail(
        &self,
        external_id: &str,
        cancel: &CancellationToken,
    ) -> CoreResult<WallpaperDetail> {
        if !query::is_numeric_id(external_id) {
            return Err(CoreError::new(ErrorKind::InvalidQuery, "bad wallpaper id"));
        }
        let key = self.require_key()?;
        self.check_budget()?;
        match self
            .call(&format!("contents/{external_id}"), &[], &key, true, cancel)
            .await?
        {
            Outcome::Body(body) => parse_detail(&body),
            Outcome::InvalidPage => Err(CoreError::new(
                ErrorKind::InvalidResponse,
                "unexpected invalid_page on detail",
            )),
        }
    }

    async fn do_tag_suggestions(
        &self,
        term: &str,
        catalog: Option<Catalog>,
        cancel: &CancellationToken,
    ) -> CoreResult<Vec<TagSuggestion>> {
        let term = query::suggestion_term(term)?;
        let catalog = catalog.unwrap_or(Catalog::Mobile);
        let key = self.require_key()?;
        if term.chars().count() < MIN_SUGGEST_CHARS {
            return Ok(Vec::new());
        }
        let cache_key = (catalog, term.to_lowercase());
        if let Some(hit) = self.tag_cache.get(&cache_key) {
            return Ok(hit);
        }
        self.check_budget()?;
        let found = match self
            .call("tags", &[("term", term)], &key, true, cancel)
            .await?
        {
            Outcome::Body(body) => dto::parse_tag_suggestions(&body, catalog)?,
            Outcome::InvalidPage => Vec::new(),
        };
        self.tag_cache.put(cache_key, found.clone());
        Ok(found)
    }

    /// `query-count` with `key`; stores the snapshot on success when `track` (the key is the
    /// stored one).
    async fn query_count(
        &self,
        key: &Redacted<String>,
        track: bool,
        cancel: &CancellationToken,
    ) -> CoreResult<QuotaStatus> {
        match self.call("query-count", &[], key, track, cancel).await? {
            Outcome::Body(body) => {
                let status = dto::parse_query_count(&body, quota::now_ms())?;
                if track {
                    self.quota.set(status.clone());
                }
                Ok(status)
            }
            Outcome::InvalidPage => Err(CoreError::new(
                ErrorKind::InvalidResponse,
                "unexpected invalid_page on query-count",
            )),
        }
    }

    async fn do_refresh_quota(
        &self,
        cancel: &CancellationToken,
    ) -> CoreResult<Option<QuotaStatus>> {
        let key = self.require_key()?;
        // Every method counts against the budget, `query-count` included.
        if self.quota.day_exhausted() {
            return Ok(self.quota.snapshot());
        }
        self.query_count(&key, true, cancel).await.map(Some)
    }

    async fn do_validate(&self, secret: &str) -> CoreResult<bool> {
        let key = Redacted::new(secret.trim().to_string());
        // A candidate key never feeds the stored key's tracker; the stored key itself may.
        let track = self
            .credentials
            .get(PROVIDER_ID)
            .is_some_and(|stored| stored.expose() == key.expose());
        match self
            .query_count(&key, track, &CancellationToken::new())
            .await
        {
            Ok(_) => Ok(true),
            Err(e) if e.kind == ErrorKind::InvalidApiKey => Ok(false),
            Err(e) => Err(e),
        }
    }
}

fn empty_page(page: u32, last_page: Option<u32>) -> SearchPage {
    SearchPage {
        items: Vec::new(),
        page,
        last_page,
        total: None,
        seed: None,
    }
}

fn retry_after_ms(resp: &ApiResponse) -> Option<u64> {
    resp.header("retry-after")?
        .trim()
        .parse::<u64>()
        .ok()
        .map(|s| s.saturating_mul(1000).min(15 * 60 * 1000))
}

/// Provider-controlled text kept in errors: short, `[a-z0-9_]` only.
fn sanitize(code: &str) -> String {
    code.chars()
        .filter(|c| c.is_ascii_alphanumeric() || *c == '_')
        .take(40)
        .collect()
}

impl Provider for AlphaCodersProvider {
    fn descriptor(&self) -> &ProviderDescriptor {
        &self.descriptor
    }

    fn search<'a>(
        &'a self,
        query: &'a SearchQuery,
        page: PageRequest,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<SearchPage>> {
        Box::pin(self.do_search(query, page, cancel))
    }

    fn detail<'a>(
        &'a self,
        external_id: &'a str,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<WallpaperDetail>> {
        Box::pin(self.do_detail(external_id, cancel))
    }

    fn validate_credential<'a>(&'a self, secret: &'a str) -> BoxFuture<'a, CoreResult<bool>> {
        Box::pin(self.do_validate(secret))
    }

    fn is_image_url(&self, url: &str) -> bool {
        let Ok(u) = Url::parse(url) else {
            return false;
        };
        if let Some(h) = &self.override_host
            && host_key(&u) == *h
        {
            return true;
        }
        u.scheme() == "https"
            && u.port().is_none()
            && u.host_str().is_some_and(|h| {
                let h = h.to_ascii_lowercase();
                h.ends_with(IMAGE_HOST_SUFFIX) && h != API_HOST
            })
    }

    fn tag_suggestions<'a>(
        &'a self,
        term: &'a str,
        catalog: Option<Catalog>,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<Vec<TagSuggestion>>> {
        Box::pin(self.do_tag_suggestions(term, catalog, cancel))
    }

    fn credential_changed(&self) {
        self.quota.reset();
    }

    fn quota_status(&self) -> Option<QuotaStatus> {
        self.quota.snapshot()
    }

    fn refresh_quota<'a>(
        &'a self,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<Option<QuotaStatus>>> {
        Box::pin(self.do_refresh_quota(cancel))
    }
}

/// Registry helper: builds the provider honouring `base_url_overrides["alpha-coders"]`.
pub fn build(
    http: HttpClient,
    credentials: CredentialStore,
    overrides: &HashMap<ProviderId, String>,
) -> CoreResult<AlphaCodersProvider> {
    AlphaCodersProvider::new(
        http,
        credentials,
        overrides.get(PROVIDER_ID).map(String::as_str),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tag_cache_is_a_bounded_lru() {
        let cache = TagCache::default();
        let key = |i: usize| (Catalog::Mobile, format!("t{i}"));
        for i in 0..TAG_CACHE_ENTRIES {
            cache.put(key(i), Vec::new());
        }
        // Touch the oldest so the next one is evicted instead.
        assert!(cache.get(&key(0)).is_some());
        cache.put(key(TAG_CACHE_ENTRIES), Vec::new());
        assert!(cache.get(&key(0)).is_some());
        assert!(
            cache.get(&key(1)).is_none(),
            "least recently used is evicted"
        );
        assert!(cache.get(&key(TAG_CACHE_ENTRIES)).is_some());
        assert_eq!(cache.0.lock().unwrap().len(), TAG_CACHE_ENTRIES);
    }
}
