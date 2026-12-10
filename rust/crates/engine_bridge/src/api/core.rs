//! Initialisation, credentials and preferences.

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex, OnceLock};

use engine::domain::model::{CoreInfo, ErrorKind, Preferences, ProviderSettings};
use engine::{Core, CoreConfig};
use flutter_rust_bridge::frb;

use super::error::{BridgeError, BridgeResult};

/// The single core instance of this process. Kept in the bridge so a Dart hot restart reuses it.
static CORE: OnceLock<Arc<Core>> = OnceLock::new();
static INIT_LOCK: Mutex<()> = Mutex::new(());

pub(crate) fn core() -> BridgeResult<Arc<Core>> {
    CORE.get().cloned().ok_or(BridgeError {
        kind: ErrorKind::Unexpected,
        retry_after_ms: None,
    })
}

/// Runs `f(core)` on the core runtime.
pub(crate) async fn with_core<T, F, Fut>(f: F) -> BridgeResult<T>
where
    F: FnOnce(Arc<Core>) -> Fut,
    Fut: std::future::Future<Output = engine::CoreResult<T>> + Send + 'static,
    T: Send + 'static,
{
    let core = core()?;
    let fut = f(core.clone());
    Ok(core.run(fut).await?)
}

pub struct CoreConfigDto {
    pub data_dir: String,
    pub cache_dir: String,
    /// HTTP User-Agent, built by the app from its product configuration.
    pub user_agent: String,
    /// Fixture server base URLs by provider id. Ignored in release builds.
    pub debug_base_urls: Vec<BaseUrlOverride>,
}

pub struct BaseUrlOverride {
    pub provider_id: String,
    pub base_url: String,
}

#[frb(init)]
pub fn init_app() {
    flutter_rust_bridge::setup_default_user_utils();
}

/// Opens storage, runs migrations, builds services. Idempotent: a second call returns the
/// existing core's info.
pub fn init_core(config: CoreConfigDto) -> BridgeResult<CoreInfo> {
    let _guard = INIT_LOCK.lock().unwrap_or_else(|p| p.into_inner());
    if let Some(core) = CORE.get() {
        return Ok(core.info.clone());
    }
    let overrides: HashMap<String, String> = if cfg!(debug_assertions) {
        config
            .debug_base_urls
            .into_iter()
            .map(|o| (o.provider_id, o.base_url))
            .collect()
    } else {
        HashMap::new()
    };
    let core = Core::init(CoreConfig {
        data_dir: PathBuf::from(config.data_dir),
        cache_dir: PathBuf::from(config.cache_dir),
        user_agent: config.user_agent,
        base_url_overrides: overrides,
    })?;
    let info = core.info.clone();
    let _ = CORE.set(core); // cannot fail: guarded by INIT_LOCK and checked above
    Ok(info)
}

/// Sets (or clears with `None`) a provider credential in memory and invalidates derived state.
pub fn set_credential(provider_id: String, secret: Option<String>) -> BridgeResult<()> {
    core()?.set_credential(&provider_id, secret);
    Ok(())
}

/// Checks a key with the provider without storing it. `false` = rejected by the provider.
pub async fn validate_credential(provider_id: String, secret: String) -> BridgeResult<bool> {
    with_core(|c| async move {
        let provider = c.providers.get(&provider_id)?;
        provider.validate_credential(&secret).await
    })
    .await
}

pub async fn get_preferences() -> BridgeResult<Preferences> {
    with_core(|c| async move { c.library.preferences().await }).await
}

pub async fn set_preferences(preferences: Preferences) -> BridgeResult<()> {
    with_core(|c| async move { c.library.set_preferences(preferences).await }).await
}

pub async fn get_provider_settings(provider_id: String) -> BridgeResult<ProviderSettings> {
    with_core(|c| async move { c.library.provider_settings(provider_id).await }).await
}

pub async fn set_provider_settings(settings: ProviderSettings) -> BridgeResult<()> {
    with_core(|c| async move { c.library.set_provider_settings(settings).await }).await
}
