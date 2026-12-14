//! Local library use-cases over storage: preferences, provider settings, favourites, folders,
//! search history, wallpaper metadata snapshots. Owner: storage/library team (B2).

use crate::data::storage::{
    self, Storage, duplicates, favorites, folders, hidden_tags, history, now_ms, preferences,
    saved_palettes, saved_searches, sessions, wallpapers,
};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    DuplicateHint, ErrorKind, Folder, HiddenTag, HiddenTagDraft, LibraryItem, LibrarySort,
    Preferences, ProviderSession, ProviderSettings, SavedPalette, SavedSearch, SearchHistoryEntry,
    SearchQuery, WallpaperDetail, WallpaperKey, WallpaperSummary,
};
use crate::domain::tags::TagExclusions;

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

    /// Detail of a saved wallpaper from its library snapshot (no tags, no uploader), for
    /// providers that are no longer offered. `NotFound` when the library does not hold it.
    pub async fn saved_detail(&self, key: WallpaperKey) -> CoreResult<WallpaperDetail> {
        self.storage
            .call(move |c| wallpapers::get_by_key(c, &key))
            .await?
            .map(|(_, summary)| WallpaperDetail {
                summary,
                tags: Vec::new(),
                uploader: None,
            })
            .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "wallpaper not in the library"))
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

    /// Saved searches of one provider, newest first.
    pub async fn saved_searches(&self, provider_id: String) -> CoreResult<Vec<SavedSearch>> {
        self.storage
            .call(move |c| saved_searches::list(c, &provider_id))
            .await
    }

    /// Errors: `InvalidInput` (name not 1-80 chars), `AlreadyExists` (same provider and name).
    /// The random seed is dropped from the stored query.
    pub async fn save_search(
        &self,
        provider_id: String,
        name: String,
        query: SearchQuery,
    ) -> CoreResult<SavedSearch> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let id = saved_searches::create(&tx, &provider_id, &name, &query, now_ms())?;
                let saved = saved_searches::get(&tx, id)?
                    .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "saved search not found"))?;
                tx.commit()?;
                Ok(saved)
            })
            .await
    }

    /// Errors: `NotFound` when the id does not exist.
    pub async fn delete_saved_search(&self, id: i64) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                saved_searches::delete(&tx, id)?;
                Ok(tx.commit()?)
            })
            .await
    }

    /// Saved palettes, newest first.
    pub async fn saved_palettes(&self) -> CoreResult<Vec<SavedPalette>> {
        self.storage.call(|c| saved_palettes::list(c)).await
    }

    /// Creates (`id: None`) or replaces a saved palette.
    ///
    /// Errors: `InvalidInput` (name not 1-80 characters after trimming, or not 1-5 colours),
    /// `AlreadyExists` (another palette has the name, case-insensitively), `NotFound` (unknown
    /// id).
    pub async fn save_palette(
        &self,
        id: Option<i64>,
        name: String,
        colors: Vec<u32>,
    ) -> CoreResult<SavedPalette> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let id = match id {
                    Some(id) => {
                        saved_palettes::update(&tx, id, &name, &colors, now_ms())?;
                        id
                    }
                    None => saved_palettes::create(&tx, &name, &colors, now_ms())?,
                };
                let saved = saved_palettes::get(&tx, id)?
                    .ok_or_else(|| CoreError::new(ErrorKind::NotFound, "palette not found"))?;
                tx.commit()?;
                Ok(saved)
            })
            .await
    }

    /// Errors: `NotFound` when the id does not exist.
    pub async fn delete_palette(&self, id: i64) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                saved_palettes::delete(&tx, id)?;
                Ok(tx.commit()?)
            })
            .await
    }

    /// Hidden tags, oldest first.
    pub async fn hidden_tags(&self) -> CoreResult<Vec<HiddenTag>> {
        self.storage.call(|c| hidden_tags::list(c)).await
    }

    /// Hides a tag. Errors: `InvalidInput`, `AlreadyExists` (same tag in the same scope).
    pub async fn add_hidden_tag(&self, draft: HiddenTagDraft) -> CoreResult<HiddenTag> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let t = hidden_tags::create(&tx, &draft, now_ms())?;
                tx.commit()?;
                Ok(t)
            })
            .await
    }

    /// Edits a hidden tag. Errors: `InvalidInput`, `AlreadyExists`, `NotFound`.
    pub async fn update_hidden_tag(&self, id: i64, draft: HiddenTagDraft) -> CoreResult<HiddenTag> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let t = hidden_tags::update(&tx, id, &draft, now_ms())?;
                tx.commit()?;
                Ok(t)
            })
            .await
    }

    /// Removes a hidden tag and returns it (for undo). Errors: `NotFound`.
    pub async fn delete_hidden_tag(&self, id: i64) -> CoreResult<HiddenTag> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                let t = hidden_tags::delete(&tx, id)?;
                tx.commit()?;
                Ok(t)
            })
            .await
    }

    /// Removes every hidden tag; returns how many there were.
    pub async fn clear_hidden_tags(&self) -> CoreResult<u32> {
        self.storage
            .call(|c| {
                let tx = storage::write_tx(c)?;
                let n = hidden_tags::clear(&tx)?;
                tx.commit()?;
                Ok(n)
            })
            .await
    }

    /// The hidden tags a feed of `provider_id` must honour: none while the master switch is off.
    pub async fn exclusions_for(&self, provider_id: String) -> CoreResult<TagExclusions> {
        self.storage
            .call(move |c| {
                if !preferences::load(c)?.hidden_tags_enabled {
                    return Ok(TagExclusions::default());
                }
                Ok(TagExclusions::for_provider(
                    &hidden_tags::list(c)?,
                    &provider_id,
                ))
            })
            .await
    }

    /// Last explore state of a provider; `None` when absent or unreadable.
    pub async fn provider_session(
        &self,
        provider_id: String,
    ) -> CoreResult<Option<ProviderSession>> {
        self.storage
            .call(move |c| sessions::get(c, &provider_id))
            .await
    }

    /// Upserts the explore state; `updated_at` is set by the engine clock.
    pub async fn set_provider_session(&self, session: ProviderSession) -> CoreResult<()> {
        self.storage
            .call(move |c| {
                let tx = storage::write_tx(c)?;
                sessions::put(&tx, &session, now_ms())?;
                Ok(tx.commit()?)
            })
            .await
    }

    /// Other library entries (favourites, folders, completed downloads) with the same file
    /// checksum, at most 10. Empty when the checksum is unknown.
    pub async fn duplicates(&self, summary: WallpaperSummary) -> CoreResult<Vec<DuplicateHint>> {
        self.storage
            .call(move |c| duplicates::find(c, &summary))
            .await
    }
}

fn folder_or_missing(conn: &rusqlite::Connection, id: i64) -> CoreResult<Folder> {
    folders::get(conn, id)?.ok_or_else(|| CoreError::new(ErrorKind::NotFound, "folder not found"))
}
