//! DeviantArt provider (API v1): OAuth 2.1 account connection, tag browse, tag autocomplete,
//! detail and per-item downloads through `/deviation/download`.
//!
//! Registered only when the owner configured a client id AND opened the licence gate
//! (`OAuthClientConfig::is_enabled`, docs/providers/deviantart.md). Every API request carries the
//! user's access token in the `Authorization` header, sent only to the API host (the HTTP client
//! refuses cross-host redirects); image CDN requests never carry it.

mod dto;
mod oauth;
mod pkce;
mod query;

use std::collections::HashMap;
use std::time::Duration;

use tokio_util::sync::CancellationToken;
use url::Url;

pub use dto::{
    PROVIDER_ID, availability, detail, is_image_host_url, parse_browse, parse_deviation,
};
pub use oauth::{
    AccountNotifier, AccountSink, Clock, EXPIRY_SKEW_MS, OAuthClient, OAuthEndpoints,
    PENDING_TTL_MS, system_clock,
};
pub use pkce::{base64url, challenge_s256, constant_time_eq, is_valid_verifier};
pub use query::{FEATURED_TAGS, MAX_PAGE, PAGE_SIZE, default_tag, normalize_tag, offset_of};

use super::{BoxFuture, PageRequest, Provider};
use crate::domain::error::{CoreError, CoreResult, Redacted};
use crate::domain::model::{
    AuthMode, Capabilities, Catalog, ContentRating, DownloadAuthorization, DownloadAvailability,
    ErrorKind, FilterSupport, OAuthClientConfig, OAuthPendingFlow, OAuthStart, OAuthStatus,
    OAuthTokens, PaginationKind, ProviderDescriptor, ProviderId, RatingCapability, SearchPage,
    SearchQuery, SortKey, TagSuggestion, WallpaperDetail, WallpaperSummary,
};
use crate::domain::provider::DownloadSource;
use crate::infrastructure::net::{ApiAuth, ApiResponse, HttpClient, RateLimitConfig, host_key};
use oauth::AuthSession;

pub const PRODUCTION_ORIGIN: &str = "https://www.deviantart.com";
const API_PATH: &str = "/api/v1/oauth2/";
/// `browse` for the endpoints used; `basic` (DeviantArt's default scope) for `/user/whoami`,
/// which names the connected account. No write scope is ever requested.
pub const SCOPE: &str = "basic browse";
/// Remote autocomplete starts at this many characters; shorter terms match curated tags only.
const MIN_SUGGEST_CHARS: usize = 2;
const MAX_SUGGESTIONS: usize = 20;

pub fn descriptor() -> ProviderDescriptor {
    ProviderDescriptor {
        id: PROVIDER_ID.to_string(),
        display_name: "DeviantArt".to_string(),
        website_url: "https://www.deviantart.com".to_string(),
        auth: AuthMode::OAuthAccount,
        capabilities: capabilities(),
        // Adaptive limit without published numbers (docs/errors); the client paces itself.
        quota: None,
        key_help_url: None,
        content_notice: Some(
            "Every deviation remains the copyright of its artist. Saving is offered only where \
             the artist allows downloads."
                .to_string(),
        ),
    }
}

pub fn capabilities() -> Capabilities {
    Capabilities {
        // One tag per query (`browse/tags?tag=`); typed text is normalised into that tag.
        text_search: true,
        tag_filters: false,
        uploader_filter: false,
        tag_id_filter: false,
        similar: false,
        file_types: Vec::new(),
        categories: Vec::new(),
        default_categories: Vec::new(),
        // Mature content is off: mature items are dropped from results.
        ratings: vec![RatingCapability {
            rating: ContentRating::Safe,
            requires_auth: false,
        }],
        // Tag browse has one server order; a single sort hides the control.
        sorts: vec![SortKey::DateAdded],
        default_sort: SortKey::DateAdded,
        sort_order: false,
        time_ranges: Vec::new(),
        default_time_range: None,
        seeded_random: false,
        min_resolution: false,
        exact_resolutions: false,
        ratios: false,
        orientation: FilterSupport::LocalRefinement,
        color_palette: Vec::new(),
        fit_screen: FilterSupport::LocalRefinement,
        pagination: PaginationKind::Offset,
        page_size: PAGE_SIZE,
        color_filter: FilterSupport::Unsupported,
        catalogs: vec![Catalog::Mobile, Catalog::Desktop],
        default_catalog: Some(Catalog::Mobile),
        random_single_batch: false,
        tag_suggestions: true,
        max_page: Some(MAX_PAGE),
        palette_search: FilterSupport::Unsupported,
        download: DownloadAuthorization::PerItem,
        tag_exclusion: FilterSupport::Unsupported,
    }
}

pub struct DeviantArtProvider {
    http: HttpClient,
    api_base: Url,
    auth: AuthSession,
    /// Host (and port) of the fixture server when overridden; treated as an image host too.
    override_host: Option<String>,
    descriptor: ProviderDescriptor,
}

impl DeviantArtProvider {
    /// `base_override` is the origin of a fixture server (`http://127.0.0.1:PORT`) serving both the
    /// API and the OAuth endpoints. `config` must be enabled.
    pub fn new(
        http: HttpClient,
        config: &OAuthClientConfig,
        base_override: Option<&str>,
        clock: Clock,
    ) -> CoreResult<Self> {
        if !config.account_enabled() {
            return Err(CoreError::new(
                ErrorKind::UnsupportedCapability,
                "deviantart is not enabled",
            ));
        }
        let (origin, override_host) = match base_override {
            Some(raw) => {
                let url = Url::parse(raw.trim()).map_err(|_| {
                    CoreError::new(ErrorKind::InvalidQuery, "bad base url override")
                })?;
                let host = host_key(&url);
                (url, Some(host))
            }
            None => (
                Url::parse(PRODUCTION_ORIGIN)
                    .map_err(|e| CoreError::unexpected(format!("origin: {e}")))?,
                None,
            ),
        };
        let join = |path: &str| {
            origin
                .join(path)
                .map_err(|e| CoreError::unexpected(format!("endpoint: {e}")))
        };
        let api_base = join(API_PATH)?;
        let endpoints = OAuthEndpoints {
            authorize: join("/oauth2/authorize")?,
            token: join("/oauth2/token")?,
            revoke: join("/oauth2/revoke")?,
        };
        // No published limit: stay well below bursts that trigger the adaptive 429.
        http.configure_host(
            &host_key(&api_base),
            RateLimitConfig {
                max_requests: 30,
                window: Duration::from_secs(60),
            },
        );
        let auth = AuthSession::new(
            PROVIDER_ID,
            http.clone(),
            OAuthClient {
                client_id: config.client_id.trim().to_string(),
                redirect_uri: config.redirect_uri.trim().to_string(),
                scope: SCOPE,
            },
            endpoints,
            clock,
        )?;
        Ok(Self {
            http,
            api_base,
            auth,
            override_host,
            descriptor: descriptor(),
        })
    }

    /// Routes grant changes (refresh, revocation, connect, disconnect) to `notifier`.
    pub fn set_account_notifier(&mut self, notifier: AccountNotifier) {
        self.auth.set_notifier(notifier);
    }

    /// One authenticated GET. A rejected token is refreshed once and the request repeated once;
    /// a second rejection forgets the grant (`AuthenticationRequired`, reconnect needed).
    /// Non-2xx answers other than token rejection are returned for the caller to map.
    async fn api_get(
        &self,
        path: &str,
        params: &[(&str, String)],
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        let mut url = self
            .api_base
            .join(path)
            .map_err(|e| CoreError::unexpected(format!("endpoint: {e}")))?;
        if !params.is_empty() {
            url.query_pairs_mut()
                .extend_pairs(params.iter().map(|(k, v)| (*k, v.as_str())));
        }
        tracing::debug!(endpoint = path, "deviantart request");
        let token = self.auth.access_token(cancel).await?;
        let resp = self.send(&url, &token, cancel).await?;
        if !token_rejected(&resp) {
            return Ok(resp);
        }
        let token = self.auth.token_rejected(&token, cancel).await?;
        let resp = self.send(&url, &token, cancel).await?;
        if token_rejected(&resp) {
            self.auth.grant_unusable();
            return Err(CoreError::new(
                ErrorKind::AuthenticationRequired,
                "access token rejected after refresh",
            ));
        }
        Ok(resp)
    }

    async fn send(
        &self,
        url: &Url,
        token: &Redacted<String>,
        cancel: &CancellationToken,
    ) -> CoreResult<ApiResponse> {
        let bearer = Redacted::new(format!("Bearer {}", token.expose()));
        let auth = ApiAuth::Header {
            name: "Authorization",
            value: &bearer,
        };
        self.http.get_api_with(url, Some(auth), cancel).await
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
                "deviantart pages by offset",
            ));
        };
        let page_no = page_no.max(1);
        let tag = query::tag_for(query, &self.descriptor.capabilities)?;
        let Some(offset) = offset_of(page_no) else {
            return Ok(SearchPage {
                items: Vec::new(),
                page: page_no,
                last_page: Some(page_no.saturating_sub(1).max(1)),
                total: None,
                seed: None,
            });
        };
        let params = [
            ("tag", tag),
            ("offset", offset.to_string()),
            ("limit", PAGE_SIZE.to_string()),
        ];
        let resp = self.api_get("browse/tags", &params, cancel).await?;
        dto::parse_browse(&ok_body(resp)?, page_no)
    }

    async fn do_detail(
        &self,
        external_id: &str,
        cancel: &CancellationToken,
    ) -> CoreResult<WallpaperDetail> {
        if !dto::is_valid_id(external_id) {
            return Err(CoreError::new(ErrorKind::InvalidQuery, "bad deviation id"));
        }
        let resp = self
            .api_get(&format!("deviation/{external_id}"), &[], cancel)
            .await?;
        let deviation = dto::parse_deviation(&ok_body(resp)?)?;
        // Tags, description and licence come from the metadata endpoint; a failure there keeps
        // the detail without them (only cancellation and lost authorisation propagate).
        let params = [("deviationids[]", external_id.to_string())];
        let metadata = match self.api_get("deviation/metadata", &params, cancel).await {
            Ok(r) if (200..300).contains(&r.status) => Some(r.body),
            Ok(r) => {
                tracing::debug!(status = r.status, "deviantart metadata unavailable");
                None
            }
            Err(e) if e.is_cancelled() || e.kind == ErrorKind::AuthenticationRequired => {
                return Err(e);
            }
            Err(e) => {
                tracing::debug!(kind = ?e.kind, "deviantart metadata failed");
                None
            }
        };
        dto::detail(&deviation, metadata.as_deref())
    }

    async fn do_tag_suggestions(
        &self,
        term: &str,
        cancel: &CancellationToken,
    ) -> CoreResult<Vec<TagSuggestion>> {
        let prefix = if term.trim().is_empty() {
            String::new()
        } else {
            normalize_tag(term)?
        };
        let mut names: Vec<String> = query::featured_matching(&prefix)
            .into_iter()
            .map(str::to_string)
            .collect();
        if prefix.chars().count() >= MIN_SUGGEST_CHARS {
            let resp = self
                .api_get("browse/tags/search", &[("tag_name", prefix)], cancel)
                .await?;
            for name in dto::parse_tag_search(&ok_body(resp)?)? {
                if !names.iter().any(|n| n.eq_ignore_ascii_case(&name)) {
                    names.push(name);
                }
            }
        }
        names.truncate(MAX_SUGGESTIONS);
        Ok(names.iter().map(|n| dto::suggestion(n)).collect())
    }

    async fn do_download_source(
        &self,
        summary: &WallpaperSummary,
        cancel: &CancellationToken,
    ) -> CoreResult<DownloadSource> {
        let id = &summary.key.external_id;
        // A known refusal never reaches the API; an unknown availability (storage snapshot) is
        // decided by `/deviation/download` itself.
        if summary
            .download_availability
            .is_some_and(|a| a != DownloadAvailability::Available)
        {
            return Err(not_authorised("item not downloadable"));
        }
        if !dto::is_valid_id(id) {
            return Err(CoreError::new(ErrorKind::InvalidQuery, "bad deviation id"));
        }
        let resp = self
            .api_get(&format!("deviation/download/{id}"), &[], cancel)
            .await?;
        if !(200..300).contains(&resp.status) {
            // Documented codes: 1 not found, 2 not downloadable, 3 file not found.
            return Err(
                match dto::parse_error(&resp.body).and_then(|e| e.error_code) {
                    Some(2) => not_authorised("artist disabled downloads"),
                    Some(1 | 3) => CoreError::new(ErrorKind::NotFound, "download file not found"),
                    _ => failure(&resp),
                },
            );
        }
        match dto::parse_download(&resp.body) {
            // An original hosted outside DeviantArt's image CDN is never fetched.
            Ok(d) if !self.is_image_url(&d.src) => Err(not_authorised(&format!(
                "download refused: {:?}",
                DownloadAvailability::ExternalSource
            ))),
            Ok(d) => Ok(DownloadSource {
                url: d.src,
                file_size: d.filesize,
            }),
            Err(state) => Err(not_authorised(&format!("download refused: {state:?}"))),
        }
    }

    async fn do_complete(
        &self,
        callback: &str,
        cancel: &CancellationToken,
    ) -> CoreResult<OAuthStatus> {
        self.auth.complete(callback, cancel).await?;
        // The account name is cosmetic: a failure keeps the connection.
        match self.api_get("user/whoami", &[], cancel).await {
            Ok(r) if (200..300).contains(&r.status) => match dto::parse_whoami(&r.body) {
                Ok(name) => self.auth.set_username(name),
                Err(e) => tracing::debug!(kind = ?e.kind, "deviantart whoami unreadable"),
            },
            Ok(r) => tracing::debug!(status = r.status, "deviantart whoami refused"),
            Err(e) if e.is_cancelled() => return Err(e),
            Err(e) => tracing::debug!(kind = ?e.kind, "deviantart whoami failed"),
        }
        Ok(self.auth.status())
    }

    async fn do_disconnect(&self, cancel: &CancellationToken) -> CoreResult<OAuthStatus> {
        self.auth.disconnect(cancel).await;
        Ok(self.auth.status())
    }
}

/// 401, or an `invalid_token` error body: the access token was not accepted.
fn token_rejected(resp: &ApiResponse) -> bool {
    resp.status == 401
        || (resp.status >= 400
            && dto::parse_error(&resp.body)
                .and_then(|e| e.error)
                .is_some_and(|e| e == "invalid_token"))
}

fn ok_body(resp: ApiResponse) -> CoreResult<Vec<u8>> {
    if (200..300).contains(&resp.status) {
        Ok(resp.body)
    } else {
        Err(failure(&resp))
    }
}

/// Maps a non-2xx API answer (token rejection is handled before).
fn failure(resp: &ApiResponse) -> CoreError {
    let error = dto::parse_error(&resp.body)
        .and_then(|e| e.error)
        .map(|e| oauth::sanitize(&e))
        .unwrap_or_default();
    match (resp.status, error.as_str()) {
        (_, "unauthorized" | "unverified_account") | (403, _) => CoreError::new(
            ErrorKind::ContentRestricted,
            format!("http {} {error}", resp.status),
        ),
        (_, "version_error") => CoreError::new(ErrorKind::InvalidResponse, "api version"),
        (404 | 410, _) => CoreError::new(ErrorKind::NotFound, format!("http {}", resp.status)),
        (400, _) => CoreError::new(ErrorKind::InvalidQuery, format!("http 400 {error}")),
        (status, _) => crate::infrastructure::net::status_error(
            reqwest::StatusCode::from_u16(status).unwrap_or(reqwest::StatusCode::BAD_GATEWAY),
            None,
        ),
    }
}

fn not_authorised(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::DownloadNotAuthorized, detail.to_string())
}

impl Provider for DeviantArtProvider {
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

    /// No API key: the account is connected through OAuth instead.
    fn validate_credential<'a>(&'a self, _secret: &'a str) -> BoxFuture<'a, CoreResult<bool>> {
        Box::pin(async {
            Err(CoreError::new(
                ErrorKind::UnsupportedCapability,
                "deviantart uses account connection",
            ))
        })
    }

    fn is_image_url(&self, url: &str) -> bool {
        if let Some(h) = &self.override_host
            && Url::parse(url).is_ok_and(|u| host_key(&u) == *h)
        {
            return true;
        }
        is_image_host_url(url)
    }

    fn tag_suggestions<'a>(
        &'a self,
        term: &'a str,
        _catalog: Option<Catalog>,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<Vec<TagSuggestion>>> {
        Box::pin(self.do_tag_suggestions(term, cancel))
    }

    fn download_source<'a>(
        &'a self,
        summary: &'a WallpaperSummary,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<DownloadSource>> {
        Box::pin(self.do_download_source(summary, cancel))
    }

    fn oauth_start(&self) -> CoreResult<OAuthStart> {
        self.auth.start()
    }

    fn oauth_complete<'a>(
        &'a self,
        callback_uri: &'a str,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<OAuthStatus>> {
        Box::pin(self.do_complete(callback_uri, cancel))
    }

    fn oauth_status(&self) -> CoreResult<OAuthStatus> {
        Ok(self.auth.status())
    }

    fn oauth_cancel(&self) -> CoreResult<OAuthStatus> {
        self.auth.cancel_pending();
        Ok(self.auth.status())
    }

    fn oauth_disconnect<'a>(
        &'a self,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<OAuthStatus>> {
        Box::pin(self.do_disconnect(cancel))
    }

    fn oauth_tokens(&self) -> CoreResult<Option<OAuthTokens>> {
        Ok(self.auth.export())
    }

    fn oauth_restore(&self, tokens: Option<OAuthTokens>) -> CoreResult<OAuthStatus> {
        self.auth.restore(tokens)?;
        Ok(self.auth.status())
    }

    fn oauth_pending(&self) -> CoreResult<Option<OAuthPendingFlow>> {
        Ok(self.auth.export_pending())
    }

    fn oauth_restore_pending(&self, flow: OAuthPendingFlow) -> CoreResult<bool> {
        Ok(self.auth.restore_pending(flow))
    }

    fn has_account(&self) -> bool {
        self.auth.is_connected()
    }
}

/// Registry helper: builds the provider honouring `base_url_overrides["deviantart"]`.
pub fn build(
    http: HttpClient,
    config: &OAuthClientConfig,
    overrides: &HashMap<ProviderId, String>,
    notifier: AccountNotifier,
) -> CoreResult<DeviantArtProvider> {
    let mut provider = DeviantArtProvider::new(
        http,
        config,
        overrides.get(PROVIDER_ID).map(String::as_str),
        system_clock(),
    )?;
    provider.set_account_notifier(notifier);
    Ok(provider)
}
