//! Provider port: what the engine needs from any wallpaper source. Implementations live in
//! `data::providers`.

use std::future::Future;
use std::pin::Pin;

pub use tokio_util::sync::CancellationToken as CancelToken;

use crate::domain::error::CoreResult;
use crate::domain::model::{ProviderDescriptor, SearchPage, SearchQuery, WallpaperDetail};

pub type BoxFuture<'a, T> = Pin<Box<dyn Future<Output = T> + Send + 'a>>;

/// Where the next page comes from.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum PageRequest {
    Page(u32),
    Seeded { seed: String, page: u32 },
    Offset(u64),
    Cursor(String),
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
}
