//! Provider catalogue, wallpaper detail and cached images.

use engine::domain::model::{CacheStats, ImageKind, ProviderInfo, WallpaperDetail};

use super::core::{core, with_core};
use super::error::BridgeResult;

/// Providers available in this build, in drawer order.
pub fn list_providers() -> BridgeResult<Vec<ProviderInfo>> {
    let core = core()?;
    Ok(core
        .providers
        .descriptors()
        .into_iter()
        .map(|d| ProviderInfo {
            has_credential: core.credentials.has(&d.id),
            descriptor: d,
        })
        .collect())
}

pub async fn wallpaper_detail(
    provider_id: String,
    external_id: String,
) -> BridgeResult<WallpaperDetail> {
    with_core(|c| async move {
        let provider = c.providers.get(&provider_id)?;
        let token = engine::data::providers::CancelToken::new();
        provider.detail(&external_id, &token).await
    })
    .await
}

/// Absolute path of a cached thumbnail/preview, downloading it when needed.
pub async fn image_file(provider_id: String, url: String, kind: ImageKind) -> BridgeResult<String> {
    with_core(|c| async move { c.images.fetch(&provider_id, &url, kind).await }).await
}

pub async fn cache_stats() -> BridgeResult<CacheStats> {
    with_core(|c| async move { c.images.stats().await }).await
}

/// Clears cached images only.
pub async fn cache_clear() -> BridgeResult<()> {
    with_core(|c| async move { c.images.clear().await }).await
}
