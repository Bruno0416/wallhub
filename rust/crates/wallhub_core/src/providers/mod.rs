//! Provider contract, registry and implementations. Owner: provider team (B1).

pub mod wallhaven;

use std::collections::HashMap;
use std::future::Future;
use std::pin::Pin;
use std::sync::Arc;

pub use tokio_util::sync::CancellationToken as CancelToken;

use crate::error::{CoreError, CoreResult};
use crate::model::{ProviderDescriptor, ProviderId, SearchPage, SearchQuery, WallpaperDetail};
use crate::net::HttpClient;
use crate::runtime::CredentialStore;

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

pub struct ProviderRegistry {
    providers: HashMap<ProviderId, Arc<dyn Provider>>,
    order: Vec<ProviderId>,
}

impl ProviderRegistry {
    pub fn new(
        http: HttpClient,
        credentials: CredentialStore,
        base_url_overrides: &HashMap<ProviderId, String>,
    ) -> Self {
        let mut registry = Self {
            providers: HashMap::new(),
            order: Vec::new(),
        };
        match wallhaven::build(http, credentials, base_url_overrides) {
            Ok(p) => registry.register(Arc::new(p)),
            // Only a malformed override can fail; the provider is then absent and `get` reports
            // NotFound instead of silently talking to a different host.
            Err(e) => tracing::error!(error = %e, "wallhaven provider not registered"),
        }
        registry
    }

    /// Registers a provider (also used by tests with fake providers).
    pub fn register(&mut self, provider: Arc<dyn Provider>) {
        let id = provider.descriptor().id.clone();
        if !self.providers.contains_key(&id) {
            self.order.push(id.clone());
        }
        self.providers.insert(id, provider);
    }

    /// Empty registry for tests.
    pub fn empty() -> Self {
        Self {
            providers: HashMap::new(),
            order: Vec::new(),
        }
    }

    pub fn descriptors(&self) -> Vec<ProviderDescriptor> {
        self.order
            .iter()
            .filter_map(|id| self.providers.get(id))
            .map(|p| p.descriptor().clone())
            .collect()
    }

    pub fn get(&self, id: &str) -> CoreResult<Arc<dyn Provider>> {
        self.providers.get(id).cloned().ok_or_else(|| {
            CoreError::new(crate::model::ErrorKind::NotFound, format!("provider {id}"))
        })
    }
}
