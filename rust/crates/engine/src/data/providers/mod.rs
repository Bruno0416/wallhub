//! Provider registry and concrete providers (adapters of `domain::provider::Provider`).

pub mod wallhaven;

use std::collections::HashMap;
use std::sync::Arc;

pub use crate::domain::provider::{BoxFuture, CancelToken, PageRequest, Provider};

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ProviderDescriptor, ProviderId};
use crate::infrastructure::net::HttpClient;
use crate::runtime::CredentialStore;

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
            CoreError::new(
                crate::domain::model::ErrorKind::NotFound,
                format!("provider {id}"),
            )
        })
    }
}
