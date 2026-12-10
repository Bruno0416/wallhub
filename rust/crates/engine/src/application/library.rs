//! Local library use-cases over storage: preferences, provider settings, favourites, folders,
//! search history, wallpaper metadata snapshots. Owner: storage/library team (B2).

use crate::data::storage::{
    self, Storage, favorites, folders, history, now_ms, preferences, wallpapers,
};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    ErrorKind, Folder, LibraryItem, LibrarySort, Preferences, ProviderSettings, SearchHistoryEntry,
    WallpaperKey, WallpaperSummary,
};

#[derive(Clone)]
pub struct LibraryService {
    storage: Storage,
}

impl LibraryService {
    pub fn new(storage: Storage) -> Self {
        Self { storage }
    }

    pub async fn preferences(&self) -> CoreResult<Preferences> {
        self.storage.call(|c| preferences::load(c)).await
    }

    pub async fn set_preferences(&self, prefs: Preferences) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                preferences::save(&tx, &prefs, now_ms())?;
                Ok(tx.commit()?)
            })
            .await
    }

    pub async fn provider_settings(&self, provider_id: String) -> CoreResult<ProviderSettings> {
        self.storage
            .call(move |c| preferences::load_provider(c, &provider_id))
            .await
    }

    pub async fn set_provider_settings(&self, settings: ProviderSettings) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                preferences::save_provider(&tx, &settings, now_ms())?;
                Ok(tx.commit()?)
            })
            .await
    }

    /// Adds or removes a favourite; stores the metadata snapshot for offline use.
    pub async fn set_favorite(
        &self,
        summary: WallpaperSummary,
        favorite: bool,
    ) -> CoreResult<bool> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let now = now_ms();
                if favorite {
                    let id = wallpapers::upsert(&tx, &summary, now)?;
                    favorites::add(&tx, id, now)?;
                } else {
                    favorites::remove(&tx, &summary.key)?;
                }
                tx.commit()?;
                Ok(favorite)
            })
            .await
    }

    pub async fn favorite_keys(&self) -> CoreResult<Vec<WallpaperKey>> {
        self.storage.call(|c| favorites::keys(c)).await
    }

    pub async fn favorites(
        &self,
        sort: LibrarySort,
        offset: u32,
        limit: u32,
    ) -> CoreResult<Vec<LibraryItem>> {
        self.storage
            .call(move |c| favorites::list(c, sort, offset, limit))
            .await
    }

    pub async fn folders(&self) -> CoreResult<Vec<Folder>> {
        self.storage.call(|c| folders::list(c)).await
    }

    /// Errors: `InvalidInput` (empty/too long), `AlreadyExists` (case-insensitive duplicate).
    pub async fn create_folder(&self, name: String) -> CoreResult<Folder> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let id = folders::create(&tx, &name, now_ms())?;
                let folder = folder_or_missing(&tx, id)?;
                tx.commit()?;
                Ok(folder)
            })
            .await
    }

    pub async fn rename_folder(&self, folder_id: i64, name: String) -> CoreResult<Folder> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                folders::rename(&tx, folder_id, &name, now_ms())?;
                let folder = folder_or_missing(&tx, folder_id)?;
                tx.commit()?;
                Ok(folder)
            })
            .await
    }

    /// Removes the folder and its memberships only.
    pub async fn delete_folder(&self, folder_id: i64) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                folders::delete(&tx, folder_id)?;
                Ok(tx.commit()?)
            })
            .await
    }

    pub async fn folder_items(
        &self,
        folder_id: i64,
        sort: LibrarySort,
        offset: u32,
        limit: u32,
    ) -> CoreResult<Vec<LibraryItem>> {
        self.storage
            .call(move |c| folders::items(c, folder_id, sort, offset, limit))
            .await
    }

    pub async fn add_to_folder(&self, folder_id: i64, summary: WallpaperSummary) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let now = now_ms();
                // Fail early (and roll back) when the folder does not exist.
                if folders::get(&tx, folder_id)?.is_none() {
                    return Err(CoreError::new(ErrorKind::NotFound, "folder not found"));
                }
                let id = wallpapers::upsert(&tx, &summary, now)?;
                folders::add_item(&tx, folder_id, id, now)?;
                Ok(tx.commit()?)
            })
            .await
    }

    pub async fn remove_from_folder(&self, folder_id: i64, key: WallpaperKey) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                folders::remove_item(&tx, folder_id, &key, now_ms())?;
                Ok(tx.commit()?)
            })
            .await
    }

    pub async fn folders_containing(&self, key: WallpaperKey) -> CoreResult<Vec<i64>> {
        self.storage
            .call(move |c| folders::containing(c, &key))
            .await
    }

    /// Records a search (no-op when history is disabled in preferences).
    pub async fn add_history(&self, provider_id: String, text: String) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                if !preferences::history_enabled(c)? {
                    return Ok(());
                }
                let tx = storage::write_tx(c)?;
                history::add(&tx, &provider_id, &text, now_ms())?;
                Ok(tx.commit()?)
            })
            .await
    }

    pub async fn history(
        &self,
        provider_id: String,
        limit: u32,
    ) -> CoreResult<Vec<SearchHistoryEntry>> {
        self.storage
            .call(move |c| history::list(c, &provider_id, limit))
            .await
    }

    pub async fn delete_history(&self, id: i64) -> CoreResult<()> {
        self.storage.call(move |c| history::delete(c, id)).await
    }

    pub async fn clear_history(&self) -> CoreResult<()> {
        self.storage.call(|c| history::clear(c)).await
    }
}

fn folder_or_missing(conn: &rusqlite::Connection, id: i64) -> CoreResult<Folder> {
    folders::get(conn, id)?.ok_or_else(|| CoreError::new(ErrorKind::NotFound, "folder not found"))
}
