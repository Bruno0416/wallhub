//! Provider registry and concrete providers (adapters of `domain::provider::Provider`).

pub mod alpha_coders;
pub mod deviantart;
pub mod retired;
pub mod wallhaven;

use std::collections::HashMap;
use std::sync::Arc;

pub use crate::domain::provider::{BoxFuture, CancelToken, PageRequest, Provider};

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{OAuthClientConfig, ProviderDescriptor, ProviderId};
use crate::infrastructure::net::HttpClient;
use crate::runtime::CredentialStore;

/// App configuration of providers that stay closed until the owner opens their gate.
#[derive(Clone, Default)]
pub struct ProviderGates {
    pub deviantart: OAuthClientConfig,
    /// Where account providers report grant changes.
    pub accounts: deviantart::AccountNotifier,
}

pub struct ProviderRegistry {
    providers: HashMap<ProviderId, Arc<dyn Provider>>,
    order: Vec<ProviderId>,
    /// Providers whose account sign-in exists but whose content is not offered (licence gate
    /// closed, account testing on). Reachable only through [`account`](Self::account): never
    /// listed, browsed, searched or downloaded from.
    account_only: HashMap<ProviderId, Arc<dyn Provider>>,
}

impl ProviderRegistry {
    /// Every active provider, in drawer order (retired ones live in [`retired`]). Gated
    /// providers stay closed.
    pub fn new(
        http: HttpClient,
        credentials: CredentialStore,
        base_url_overrides: &HashMap<ProviderId, String>,
    ) -> Self {
        Self::with_gates(
            http,
            credentials,
            base_url_overrides,
            &ProviderGates::default(),
        )
    }

    /// [`new`](Self::new) plus the providers whose gate the app configuration opens.
    pub fn with_gates(
        http: HttpClient,
        credentials: CredentialStore,
        base_url_overrides: &HashMap<ProviderId, String>,
        gates: &ProviderGates,
    ) -> Self {
        let mut registry = Self::empty();
        match wallhaven::build(http.clone(), credentials.clone(), base_url_overrides) {
            Ok(p) => registry.register(Arc::new(p)),
            // Only a malformed override can fail; the provider is then absent and `get` reports
            // NotFound instead of silently talking to a different host.
            Err(e) => tracing::error!(error = %e, "wallhaven provider not registered"),
        }
        match alpha_coders::build(http.clone(), credentials, base_url_overrides) {
            Ok(p) => registry.register(Arc::new(p)),
            Err(e) => tracing::error!(error = %e, "alpha-coders provider not registered"),
        }
        // DeviantArt content needs the owner's registered client id and the licence gate. With
        // the gate closed, account testing (non-release builds only) exposes the sign-in alone;
        // otherwise the provider is absent everywhere (drawer, Explore, Search, Settings).
        if gates.deviantart.account_enabled() {
            match deviantart::build(
                http,
                &gates.deviantart,
                base_url_overrides,
                gates.accounts.clone(),
            ) {
                Ok(p) if gates.deviantart.is_enabled() => registry.register(Arc::new(p)),
                Ok(p) => {
                    tracing::info!("deviantart licence gate closed; account sign-in only");
                    registry.register_account_only(Arc::new(p));
                }
                Err(e) => tracing::error!(error = %e, "deviantart provider not registered"),
            }
        } else {
            tracing::info!("deviantart gate closed; provider not registered");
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

    /// Registers a provider for its account sign-in only (content not offered).
    pub fn register_account_only(&mut self, provider: Arc<dyn Provider>) {
        let id = provider.descriptor().id.clone();
        if !self.providers.contains_key(&id) {
            self.account_only.insert(id, provider);
        }
    }

    /// Empty registry for tests.
    pub fn empty() -> Self {
        Self {
            providers: HashMap::new(),
            order: Vec::new(),
            account_only: HashMap::new(),
        }
    }

    /// A provider whose account sign-in exists: an active provider or an account-only one.
    /// Use only for account operations (`oauth_*`), never for content.
    pub fn account(&self, id: &str) -> CoreResult<Arc<dyn Provider>> {
        self.get(id)
            .or_else(|e| self.account_only.get(id).cloned().ok_or(e))
    }

    /// Descriptors of every provider with an account sign-in (active first, in drawer order,
    /// then account-only ones by id), with whether its content is offered.
    pub fn account_descriptors(&self) -> Vec<(ProviderDescriptor, bool)> {
        use crate::domain::model::AuthMode;
        let mut extra: Vec<_> = self
            .account_only
            .values()
            .map(|p| p.descriptor().clone())
            .collect();
        extra.sort_by(|a, b| a.id.cmp(&b.id));
        self.descriptors()
            .into_iter()
            .filter(|d| d.auth == AuthMode::OAuthAccount)
            .map(|d| (d, true))
            .chain(extra.into_iter().map(|d| (d, false)))
            .collect()
    }

    pub fn descriptors(&self) -> Vec<ProviderDescriptor> {
        self.order
            .iter()
            .filter_map(|id| self.providers.get(id))
            .map(|p| p.descriptor().clone())
            .collect()
    }

    /// Display name of an active or retired provider (origin of library items).
    pub fn display_name(&self, id: &str) -> Option<String> {
        self.providers
            .get(id)
            .map(|p| p.descriptor().display_name.clone())
            .or_else(|| retired::retired(id).map(|r| r.display_name.to_string()))
    }

    /// Display names of every active and retired provider, keyed by id.
    pub fn display_names(&self) -> std::collections::BTreeMap<ProviderId, String> {
        self.providers
            .iter()
            .map(|(id, p)| (id.clone(), p.descriptor().display_name.clone()))
            .chain(
                retired::RETIRED
                    .iter()
                    .map(|r| (r.id.to_string(), r.display_name.to_string())),
            )
            .collect()
    }

    /// True when `url` is an image URL of `provider_id`, active or retired (saved library items of
    /// a retired provider keep loading, unless it declares no image host). `NotFound` for an id
    /// that never existed.
    pub fn is_image_url(&self, provider_id: &str, url: &str) -> CoreResult<bool> {
        if let Some(p) = self.providers.get(provider_id) {
            return Ok(p.is_image_url(url));
        }
        match retired::retired(provider_id) {
            Some(r) => Ok(r.is_image_url(url)),
            None => Err(CoreError::new(
                crate::domain::model::ErrorKind::NotFound,
                format!("provider {provider_id}"),
            )),
        }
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
