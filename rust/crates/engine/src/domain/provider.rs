//! Provider port: what the engine needs from any wallpaper source. Implementations live in
//! `data::providers`.

use std::future::Future;
use std::pin::Pin;

pub use tokio_util::sync::CancellationToken as CancelToken;

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    Catalog, ErrorKind, OAuthPendingFlow, OAuthStart, OAuthStatus, OAuthTokens, ProviderDescriptor,
    QuotaStatus, SearchPage, SearchQuery, TagSuggestion, WallpaperDetail, WallpaperSummary,
};

pub type BoxFuture<'a, T> = Pin<Box<dyn Future<Output = T> + Send + 'a>>;

/// Where the next page comes from.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum PageRequest {
    Page(u32),
    Seeded { seed: String, page: u32 },
}

pub trait Provider: Send + Sync {
    fn descriptor(&self) -> &ProviderDescriptor;

    fn search<'a>(
        &'a self,
        query: &'a SearchQuery,
        page: PageRequest,
        cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<SearchPage>>;

    fn detail<'a>(
        &'a self,
        external_id: &'a str,
        cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<WallpaperDetail>>;

    /// Checks a candidate key against the provider without storing it.
    /// `Ok(false)` means the provider rejected the key.
    fn validate_credential<'a>(&'a self, secret: &'a str) -> BoxFuture<'a, CoreResult<bool>>;

    /// True when `url` points to an image host of this provider (thumbnails, previews,
    /// originals). Credentials are never sent to these hosts.
    fn is_image_url(&self, url: &str) -> bool;

    /// Tag autocomplete (`Capabilities::tag_suggestions`). Default: unsupported.
    fn tag_suggestions<'a>(
        &'a self,
        _term: &'a str,
        _catalog: Option<Catalog>,
        _cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<Vec<TagSuggestion>>> {
        Box::pin(async {
            Err(CoreError::new(
                ErrorKind::UnsupportedCapability,
                "tag suggestions",
            ))
        })
    }

    /// Last request budget observed from responses, without network. Default: not tracked.
    fn quota_status(&self) -> Option<QuotaStatus> {
        None
    }

    /// The stored credential of this provider was set, replaced or cleared: drop state derived
    /// from the old one (e.g. quota counters). Default: nothing to drop.
    fn credential_changed(&self) {}

    /// Asks the provider for its current budget (this call itself may count against it).
    /// Default: not tracked (`None`).
    fn refresh_quota<'a>(
        &'a self,
        _cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<Option<QuotaStatus>>> {
        Box::pin(async { Ok(None) })
    }

    /// Where the original of `summary` is fetched from when saving it. Called only after the
    /// download was authorised. Default: the summary's `original_url` and declared size.
    fn download_source<'a>(
        &'a self,
        summary: &'a WallpaperSummary,
        _cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<DownloadSource>> {
        Box::pin(async move {
            Ok(DownloadSource {
                url: summary.original_url.clone(),
                file_size: summary.file_size,
            })
        })
    }

    // --- Account connection (`AuthMode::OAuthAccount` providers; unsupported elsewhere) ---

    /// Starts a browser authorization; returns the URL to open.
    fn oauth_start(&self) -> CoreResult<OAuthStart> {
        Err(no_account())
    }

    /// Finishes the authorization with the redirect URI the browser delivered.
    fn oauth_complete<'a>(
        &'a self,
        _callback_uri: &'a str,
        _cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<OAuthStatus>> {
        Box::pin(async { Err(no_account()) })
    }

    fn oauth_status(&self) -> CoreResult<OAuthStatus> {
        Err(no_account())
    }

    /// Abandons the pending browser flow (the user closed the browser).
    fn oauth_cancel(&self) -> CoreResult<OAuthStatus> {
        Err(no_account())
    }

    /// Revokes the grant (best effort) and forgets the tokens.
    fn oauth_disconnect<'a>(
        &'a self,
        _cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<OAuthStatus>> {
        Box::pin(async { Err(no_account()) })
    }

    /// Current token pair, for the app's secure storage.
    fn oauth_tokens(&self) -> CoreResult<Option<OAuthTokens>> {
        Err(no_account())
    }

    /// Loads (or clears) the token pair kept by the app's secure storage.
    fn oauth_restore(&self, _tokens: Option<OAuthTokens>) -> CoreResult<OAuthStatus> {
        Err(no_account())
    }

    /// The pending browser flow, for the app's secure storage (survives process death).
    fn oauth_pending(&self) -> CoreResult<Option<OAuthPendingFlow>> {
        Err(no_account())
    }

    /// Reloads a pending flow after a process restart; false when refused (expired, malformed,
    /// or a newer flow is already pending).
    fn oauth_restore_pending(&self, _flow: OAuthPendingFlow) -> CoreResult<bool> {
        Err(no_account())
    }

    /// True when an account is connected (drives `ProviderInfo::has_credential`).
    fn has_account(&self) -> bool {
        false
    }
}

/// Resolved source of an original file.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DownloadSource {
    pub url: String,
    /// Size declared by the provider for this file, when known.
    pub file_size: Option<u64>,
}

fn no_account() -> CoreError {
    CoreError::new(ErrorKind::UnsupportedCapability, "account connection")
}
