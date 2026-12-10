//! Favourites, folders and search history.

use engine::domain::model::{
    Folder, LibraryItem, LibrarySort, SearchHistoryEntry, WallpaperKey, WallpaperSummary,
};

use super::core::with_core;
use super::error::BridgeResult;

pub async fn favorite_set(summary: WallpaperSummary, favorite: bool) -> BridgeResult<bool> {
    with_core(|c| async move { c.library.set_favorite(summary, favorite).await }).await
}

pub async fn favorite_keys() -> BridgeResult<Vec<WallpaperKey>> {
    with_core(|c| async move { c.library.favorite_keys().await }).await
}

pub async fn favorites_list(
    sort: LibrarySort,
    offset: u32,
    limit: u32,
) -> BridgeResult<Vec<LibraryItem>> {
    with_core(|c| async move { c.library.favorites(sort, offset, limit).await }).await
}

pub async fn folders_list() -> BridgeResult<Vec<Folder>> {
    with_core(|c| async move { c.library.folders().await }).await
}

pub async fn folder_create(name: String) -> BridgeResult<Folder> {
    with_core(|c| async move { c.library.create_folder(name).await }).await
}

pub async fn folder_rename(folder_id: i64, name: String) -> BridgeResult<Folder> {
    with_core(|c| async move { c.library.rename_folder(folder_id, name).await }).await
}

pub async fn folder_delete(folder_id: i64) -> BridgeResult<()> {
    with_core(|c| async move { c.library.delete_folder(folder_id).await }).await
}

pub async fn folder_items(
    folder_id: i64,
    sort: LibrarySort,
    offset: u32,
    limit: u32,
) -> BridgeResult<Vec<LibraryItem>> {
    with_core(|c| async move { c.library.folder_items(folder_id, sort, offset, limit).await }).await
}

pub async fn folder_add(folder_id: i64, summary: WallpaperSummary) -> BridgeResult<()> {
    with_core(|c| async move { c.library.add_to_folder(folder_id, summary).await }).await
}

pub async fn folder_remove(folder_id: i64, key: WallpaperKey) -> BridgeResult<()> {
    with_core(|c| async move { c.library.remove_from_folder(folder_id, key).await }).await
}

pub async fn folders_containing(key: WallpaperKey) -> BridgeResult<Vec<i64>> {
    with_core(|c| async move { c.library.folders_containing(key).await }).await
}

pub async fn history_add(provider_id: String, text: String) -> BridgeResult<()> {
    with_core(|c| async move { c.library.add_history(provider_id, text).await }).await
}

pub async fn history_list(
    provider_id: String,
    limit: u32,
) -> BridgeResult<Vec<SearchHistoryEntry>> {
    with_core(|c| async move { c.library.history(provider_id, limit).await }).await
}

pub async fn history_delete(id: i64) -> BridgeResult<()> {
    with_core(|c| async move { c.library.delete_history(id).await }).await
}

pub async fn history_clear() -> BridgeResult<()> {
    with_core(|c| async move { c.library.clear_history().await }).await
}
