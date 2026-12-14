//! Wallhaven provider: client, query builder, normalisation. Owner: provider team (B1).
//!
//! API facts: docs/providers/wallhaven.md. The API key lives only in the `CredentialStore`, is
//! sent only as `X-API-Key` to the API host and never appears in URLs, logs or errors.

mod dto;
mod query;

use std::collections::HashMap;

use tokio_util::sync::CancellationToken;
use url::Url;

pub use dto::{PROVIDER_ID, parse_detail, parse_search, parse_timestamp_ms};
pub use query::{PALETTE, build_search_params, is_valid_seed};

use super::{BoxFuture, PageRequest, Provider};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    AuthMode, Capabilities, ContentRating, DownloadAuthorization, ErrorKind, FileType,
    FilterSupport, PaginationKind, ProviderDescriptor, ProviderId, QuotaPolicy, RatingCapability,
    SearchPage, SearchQuery, SortKey, TimeRange, WallpaperCategory, WallpaperDetail,
};
use crate::infrastructure::net::{HttpClient, host_key};
use crate::runtime::CredentialStore;

pub const PRODUCTION_BASE: &str = "https://wallhaven.cc/api/v1/";
const IMAGE_HOSTS: [&str; 2] = ["th.wallhaven.cc", "w.wallhaven.cc"];
pub const PAGE_SIZE: u32 = 24;

pub fn descriptor() -> ProviderDescriptor {
    ProviderDescriptor {
        id: PROVIDER_ID.to_string(),
        display_name: "Wallhaven".to_string(),
        website_url: "https://wallhaven.cc".to_string(),
        auth: AuthMode::OptionalApiKey,
        capabilities: capabilities(),
        // 45 requests/minute documented; the client limiter stays below it.
        quota: Some(QuotaPolicy {
            per_minute: 45,
            per_day: None,
        }),
        key_help_url: Some("https://wallhaven.cc/settings/account".to_string()),
        content_notice: None,
    }
}

pub fn capabilities() -> Capabilities {
    let all_categories = vec![
        WallpaperCategory::General,
        WallpaperCategory::Anime,
        WallpaperCategory::People,
    ];
    Capabilities {
        text_search: true,
        tag_filters: true,
        uploader_filter: true,
        tag_id_filter: true,
        similar: true,
        file_types: vec![FileType::Png, FileType::Jpeg],
        categories: all_categories.clone(),
        default_categories: all_categories,
        ratings: vec![
            RatingCapability {
                rating: ContentRating::Safe,
                requires_auth: false,
            },
            RatingCapability {
                rating: ContentRating::Sketchy,
                requires_auth: false,
            },
            RatingCapability {
                rating: ContentRating::Restricted,
                requires_auth: true,
            },
        ],
        sorts: vec![
            SortKey::DateAdded,
            SortKey::Relevance,
            SortKey::Random,
            SortKey::Views,
            SortKey::Favorites,
            SortKey::Toplist,
        ],
        default_sort: SortKey::DateAdded,
        sort_order: true,
        time_ranges: vec![
            TimeRange::Day,
            TimeRange::ThreeDays,
            TimeRange::Week,
            TimeRange::Month,
            TimeRange::ThreeMonths,
            TimeRange::SixMonths,
            TimeRange::Year,
        ],
        default_time_range: Some(TimeRange::Month),
        seeded_random: true,
        min_resolution: true,
        exact_resolutions: true,
        ratios: true,
        // `ratios=portrait|landscape|1x1` verified live on 2026-12-10 (see query.rs).
        orientation: FilterSupport::Native,
        color_palette: PALETTE.to_vec(),
        fit_screen: FilterSupport::LocalRefinement,
        pagination: PaginationKind::Page,
        page_size: PAGE_SIZE,
        color_filter: FilterSupport::Native,
        catalogs: Vec::new(),
        default_catalog: None,
        random_single_batch: false,
        tag_suggestions: false,
        max_page: None,
        // Multi-colour search refines loaded pages (provider palette or extracted colours).
        palette_search: FilterSupport::LocalRefinement,
        download: DownloadAuthorization::Authorized,
        tag_exclusion: FilterSupport::Native,
    }
}

pub struct WallhavenProvider {
    http: HttpClient,
    credentials: CredentialStore,
    base: Url,
    /// Host (and port) of the fixture server when overridden; treated as an image host too.
    override_host: Option<String>,
    descriptor: ProviderDescriptor,
}

impl WallhavenProvider {
    /// `base_override` is the origin of a fixture server (`http://127.0.0.1:PORT`); `/api/v1/` is
    /// appended unless already present.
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
                if !url.path().ends_with("/api/v1/") {
                    let path = format!("{}/api/v1/", url.path().trim_end_matches('/'));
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
        Ok(Self {
            http,
            credentials,
            base,
            override_host,
            descriptor: descriptor(),
        })
    }

    fn endpoint(&self, path: &str) -> CoreResult<Url> {
        self.base
            .join(path)
            .map_err(|e| CoreError::unexpected(format!("endpoint: {e}")))
    }

    fn map_status(&self, status: u16, had_key: bool) -> CoreError {
        if status == 401 && !had_key {
            return CoreError::new(ErrorKind::AuthenticationRequired, "http 401 without a key");
        }
        crate::infrastructure::net::status_error(
            reqwest::StatusCode::from_u16(status).unwrap_or(reqwest::StatusCode::BAD_GATEWAY),
            None,
        )
    }

    async fn do_search(
        &self,
        query: &SearchQuery,
        page: PageRequest,
        cancel: &CancellationToken,
    ) -> CoreResult<SearchPage> {
        let (page_no, seed) = match page {
            PageRequest::Page(n) => (n, None),
            PageRequest::Seeded { seed, page } => (page, Some(seed)),
        };
        let key = self.credentials.get(PROVIDER_ID);
        let params = build_search_params(
            query,
            &self.descriptor.capabilities,
            key.is_some(),
            page_no,
            seed.as_deref(),
        )?;
        let mut url = self.endpoint("search")?;
        url.query_pairs_mut()
            .extend_pairs(params.iter().map(|(k, v)| (*k, v.as_str())));
        let resp = self.http.get_api(&url, key.as_ref(), cancel).await?;
        if !(200..300).contains(&resp.status) {
            return Err(self.map_status(resp.status, key.is_some()));
        }
        parse_search(&resp.body)
    }

    async fn do_detail(
        &self,
        external_id: &str,
        cancel: &CancellationToken,
    ) -> CoreResult<WallpaperDetail> {
        if external_id.is_empty() || !external_id.bytes().all(|b| b.is_ascii_alphanumeric()) {
            return Err(CoreError::new(ErrorKind::InvalidQuery, "bad wallpaper id"));
        }
        let key = self.credentials.get(PROVIDER_ID);
        let url = self.endpoint(&format!("w/{external_id}"))?;
        let resp = self.http.get_api(&url, key.as_ref(), cancel).await?;
        if !(200..300).contains(&resp.status) {
            return Err(self.map_status(resp.status, key.is_some()));
        }
        parse_detail(&resp.body)
    }

    async fn do_validate(&self, secret: &str) -> CoreResult<bool> {
        let secret = crate::domain::error::Redacted::new(secret.trim().to_string());
        let url = self.endpoint("settings")?;
        let cancel = CancellationToken::new();
        let resp = self.http.get_api(&url, Some(&secret), &cancel).await?;
        match resp.status {
            200..=299 => Ok(true),
            // 404 observed live (2026-12-10) for a rejected key on /settings.
            401 | 404 => Ok(false),
            s => Err(self.map_status(s, true)),
        }
    }
}

impl Provider for WallhavenProvider {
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
            && u.host_str()
                .is_some_and(|h| IMAGE_HOSTS.contains(&h.to_ascii_lowercase().as_str()))
    }
}

/// Registry helper: builds the provider honouring `base_url_overrides["wallhaven"]`.
pub fn build(
    http: HttpClient,
    credentials: CredentialStore,
    overrides: &HashMap<ProviderId, String>,
) -> CoreResult<WallhavenProvider> {
    WallhavenProvider::new(
        http,
        credentials,
        overrides.get(PROVIDER_ID).map(String::as_str),
    )
}
