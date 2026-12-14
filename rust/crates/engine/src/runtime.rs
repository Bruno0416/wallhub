//! Core object: owns the tokio runtime and every service. Created once by [`Core::init`].

use std::collections::HashMap;
use std::future::Future;
use std::path::PathBuf;
use std::sync::{Arc, RwLock};

use crate::application::downloads::DownloadManager;
use crate::application::library::LibraryService;
use crate::application::pagination::FeedManager;
use crate::application::palette::PaletteService;
use crate::data::providers::deviantart::{AccountNotifier, AccountSink};
use crate::data::providers::{ProviderGates, ProviderRegistry};
use crate::data::storage::Storage;
use crate::domain::error::{CoreError, CoreResult, Redacted};
use crate::domain::model::{CoreInfo, OAuthClientConfig, ProviderId};
use crate::infrastructure::cache::ImageCache;
use crate::infrastructure::net::HttpClient;

/// Directories and options supplied by the app at start-up.
#[derive(Debug, Clone)]
pub struct CoreConfig {
    /// Private app data dir (SQLite lives here).
    pub data_dir: PathBuf,
    /// Private cache dir (thumbnails, previews, download temp files).
    pub cache_dir: PathBuf,
    /// HTTP User-Agent, built by the app from its product configuration.
    pub user_agent: String,
    /// Provider base URL overrides (fixture server). The bridge only honours them in debug builds.
    pub base_url_overrides: HashMap<ProviderId, String>,
    /// DeviantArt registration and licence gate; registered only when enabled.
    pub deviantart: OAuthClientConfig,
}

/// Deletes the curated catalogue indexes stored by earlier versions (`data_dir/catalogs`: CalyxOS
/// and NASA SVS, both retired). They are regenerable data, never personal data: library snapshots
/// keep every saved item. A failure is logged and retried on the next start.
fn remove_catalog_indexes(data_dir: &std::path::Path) {
    match std::fs::remove_dir_all(data_dir.join("catalogs")) {
        Ok(()) => tracing::info!("retired catalogue indexes removed"),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
        Err(e) => tracing::warn!(error = %e.kind(), "retired catalogue indexes kept"),
    }
}

/// In-memory credential store. Secrets come from Android secure storage at start-up and never
/// touch SQLite, logs or DTOs.
#[derive(Default, Clone)]
pub struct CredentialStore {
    inner: Arc<RwLock<HashMap<ProviderId, Redacted<String>>>>,
}

impl CredentialStore {
    pub fn set(&self, provider: &str, secret: Option<String>) {
        let mut map = self.inner.write().unwrap_or_else(|p| p.into_inner());
        match secret.filter(|s| !s.trim().is_empty()) {
            Some(s) => {
                map.insert(provider.to_string(), Redacted::new(s.trim().to_string()));
            }
            None => {
                map.remove(provider);
            }
        }
    }

    pub fn get(&self, provider: &str) -> Option<Redacted<String>> {
        let map = self.inner.read().unwrap_or_else(|p| p.into_inner());
        map.get(provider).cloned()
    }

    pub fn has(&self, provider: &str) -> bool {
        self.get(provider).is_some()
    }
}

pub struct Core {
    runtime: tokio::runtime::Runtime,
    pub config: CoreConfig,
    pub storage: Storage,
    pub http: HttpClient,
    pub credentials: CredentialStore,
    pub providers: Arc<ProviderRegistry>,
    pub feeds: FeedManager,
    pub images: Arc<ImageCache>,
    /// Dominant colours (provider palette or extracted from cached thumbnails).
    pub palette: Arc<PaletteService>,
    pub library: LibraryService,
    pub downloads: DownloadManager,
    pub info: CoreInfo,
    /// Grant changes of account providers, for the host's secure storage.
    accounts: AccountNotifier,
}

impl Core {
    /// Builds every service. Fallible steps return typed errors; nothing is silently skipped.
    pub fn init(config: CoreConfig) -> CoreResult<Arc<Core>> {
        let workers = std::thread::available_parallelism()
            .map(|n| n.get())
            .unwrap_or(2)
            .clamp(2, 4);
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(workers)
            .max_blocking_threads(8)
            .thread_name("engine")
            .enable_all()
            .build()
            .map_err(|e| CoreError::unexpected(format!("runtime: {e}")))?;

        std::fs::create_dir_all(&config.data_dir)?;
        std::fs::create_dir_all(&config.cache_dir)?;

        let storage = Storage::open(&config.data_dir.join("library.db"))?;
        let schema_version = storage.schema_version()?;
        let http = HttpClient::new(&config.user_agent)?;
        let credentials = CredentialStore::default();
        let accounts = AccountNotifier::default();
        let providers = Arc::new(ProviderRegistry::with_gates(
            http.clone(),
            credentials.clone(),
            &config.base_url_overrides,
            &ProviderGates {
                deviantart: config.deviantart.clone(),
                accounts: accounts.clone(),
            },
        ));
        let images = Arc::new(ImageCache::new(
            config.cache_dir.join("images"),
            http.clone(),
            providers.clone(),
        )?);
        let palette = Arc::new(PaletteService::new(images.clone()));
        let feeds = FeedManager::new(providers.clone()).with_palette(palette.clone());
        let library = LibraryService::new(storage.clone());
        let downloads = DownloadManager::new(
            storage.clone(),
            http.clone(),
            providers.clone(),
            config.cache_dir.join("downloads"),
        )?;
        let interrupted = runtime.block_on(downloads.recover_on_start())?;
        remove_catalog_indexes(&config.data_dir);

        Ok(Arc::new(Core {
            runtime,
            config,
            storage,
            http,
            credentials,
            providers,
            feeds,
            images,
            palette,
            library,
            downloads,
            info: CoreInfo {
                schema_version,
                interrupted_downloads: interrupted,
            },
            accounts,
        }))
    }

    /// Runs `fut` on the core runtime and awaits its result from any executor.
    pub async fn run<F, T>(&self, fut: F) -> CoreResult<T>
    where
        F: Future<Output = CoreResult<T>> + Send + 'static,
        T: Send + 'static,
    {
        match self.runtime.spawn(fut).await {
            Ok(r) => r,
            Err(e) if e.is_cancelled() => Err(CoreError::cancelled()),
            Err(e) => Err(CoreError::unexpected(format!("task panicked: {e}"))),
        }
    }

    /// Handle of the core runtime, for bridges that spawn and abort tasks themselves.
    pub fn handle(&self) -> tokio::runtime::Handle {
        self.runtime.handle().clone()
    }

    /// Installs the receiver of [`AccountChanged`](crate::domain::model::AccountChanged) events
    /// (once; later calls are ignored and return false).
    pub fn set_account_sink(&self, sink: AccountSink) -> bool {
        self.accounts.install(sink)
    }

    /// Sets or clears a provider credential and invalidates every state derived from the old one
    /// (feeds of that provider and their cached pages).
    pub fn set_credential(&self, provider: &str, secret: Option<String>) {
        self.credentials.set(provider, secret);
        if let Ok(p) = self.providers.get(provider) {
            p.credential_changed();
        }
        self.feeds.invalidate_provider(provider);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn stored_catalogue_indexes_are_removed_and_absence_is_fine() {
        let dir = tempfile::tempdir().unwrap();
        let catalogs = dir.path().join("catalogs");
        std::fs::create_dir_all(&catalogs).unwrap();
        std::fs::write(catalogs.join("nasa-svs.json"), b"{}").unwrap();
        std::fs::write(catalogs.join("calyxos.json.tmp"), b"{}").unwrap();
        std::fs::write(dir.path().join("library.db"), b"keep").unwrap();
        remove_catalog_indexes(dir.path());
        assert!(!catalogs.exists());
        assert!(
            dir.path().join("library.db").exists(),
            "personal data untouched"
        );
        remove_catalog_indexes(dir.path());
    }
}
