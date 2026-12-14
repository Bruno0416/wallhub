package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.CacheStats
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.model.DuplicateHint
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.core.model.ColorMatch
import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FeedHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.FitResult
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.ImageKind
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.AccountProviderInfo
import io.github.bruno0416.app.core.model.OAuthPendingFlow
import io.github.bruno0416.app.core.model.OAuthStart
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.OAuthTokens
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

/**
 * Typed facade over [EngineClient]: one suspend function per bridge method, so feature data
 * layers never build JSON by hand. Method names and payload keys are the snake_case names of the
 * Rust API (see `docs/architecture/rust-integration.md`). Every function throws
 * [BridgeException] on an engine error.
 */
class EngineApi(private val client: EngineClient) {
    private suspend inline fun <reified T> request(
        method: String,
        vararg args: Pair<String, JsonElement>,
    ): T = client.call(method, JsonObject(mapOf(*args)), serializer<T>())

    private suspend fun requestUnit(method: String, vararg args: Pair<String, JsonElement>) {
        client.call(method, JsonObject(mapOf(*args)), JsonElement.serializer())
    }

    private inline fun <reified T> T.json(): JsonElement = BridgeJson.encodeToJsonElement(serializer<T>(), this)

    // Credentials and preferences -----------------------------------------------------------

    /** Sets or clears (null) a provider credential in engine memory. The secret is never stored. */
    suspend fun setCredential(providerId: ProviderId, secret: String?) =
        requestUnit("set_credential", "provider_id" to providerId.json(), "secret" to secret.json())

    /** Checks a key with the provider without storing it; false when the provider rejects it. */
    suspend fun validateCredential(providerId: ProviderId, secret: String): Boolean =
        request("validate_credential", "provider_id" to providerId.json(), "secret" to secret.json())

    // Provider accounts (OAuth, ADR-0027) ------------------------------------------------------

    /** Starts an authorization (replacing any pending one) and returns the URL to open. */
    suspend fun oauthStart(providerId: ProviderId): OAuthStart =
        request("oauth_start", "provider_id" to providerId.json())

    /** Finishes the pending authorization with the redirect the browser delivered. */
    suspend fun oauthComplete(providerId: ProviderId, callbackUri: String): OAuthStatus =
        request("oauth_complete", "provider_id" to providerId.json(), "callback_uri" to callbackUri.json())

    suspend fun oauthStatus(providerId: ProviderId): OAuthStatus =
        request("oauth_status", "provider_id" to providerId.json())

    /** Abandons the pending authorization, if any. */
    suspend fun oauthCancel(providerId: ProviderId): OAuthStatus =
        request("oauth_cancel", "provider_id" to providerId.json())

    /** Revokes the grant (best effort) and forgets it. */
    suspend fun oauthDisconnect(providerId: ProviderId): OAuthStatus =
        request("oauth_disconnect", "provider_id" to providerId.json())

    /** The current grant, for Keystore-backed storage only; null when not connected. */
    suspend fun oauthTokens(providerId: ProviderId): OAuthTokens? =
        request("oauth_tokens", "provider_id" to providerId.json())

    /** Hands a stored grant (or null: none) to the engine. */
    suspend fun oauthRestore(providerId: ProviderId, tokens: OAuthTokens?): OAuthStatus =
        request("oauth_restore", "provider_id" to providerId.json(), "tokens" to tokens.json())

    /** The pending browser flow, for secure storage (null when none). Secret. */
    suspend fun oauthPending(providerId: ProviderId): OAuthPendingFlow? =
        request("oauth_pending", "provider_id" to providerId.json())

    /** Reloads a stored pending flow after a restart; false when expired, malformed or ended. */
    suspend fun oauthRestorePending(providerId: ProviderId, flow: OAuthPendingFlow): Boolean =
        request("oauth_restore_pending", "provider_id" to providerId.json(), "flow" to flow.json())

    /** Providers with an account sign-in, including account-only ones (content not offered). */
    suspend fun listAccountProviders(): List<AccountProviderInfo> = request("list_account_providers")

    suspend fun getPreferences(): Preferences = request("get_preferences")

    suspend fun setPreferences(preferences: Preferences) =
        requestUnit("set_preferences", "preferences" to preferences.json())

    suspend fun getProviderSettings(providerId: ProviderId): ProviderSettings =
        request("get_provider_settings", "provider_id" to providerId.json())

    suspend fun setProviderSettings(settings: ProviderSettings) =
        requestUnit("set_provider_settings", "settings" to settings.json())

    // Feeds -----------------------------------------------------------------------------------

    /** Opens or replaces the feed of `(providerId, context)`. */
    suspend fun feedOpen(providerId: ProviderId, context: String, query: SearchQuery): FeedHandle =
        request(
            "feed_open",
            "provider_id" to providerId.json(),
            "context" to context.json(),
            "query" to query.json(),
        )

    /** Next page of a feed; fails with `Cancelled` when [generation] is no longer current. */
    suspend fun feedNextPage(feedId: Long, generation: Long): FeedPage =
        request("feed_next_page", "feed_id" to feedId.json(), "generation" to generation.json())

    suspend fun feedClose(feedId: Long) = requestUnit("feed_close", "feed_id" to feedId.json())

    // Favourites, folders, history ------------------------------------------------------------

    /** Adds or removes a favourite; returns the resulting favourite state. */
    suspend fun favoriteSet(summary: WallpaperSummary, favorite: Boolean): Boolean =
        request("favorite_set", "summary" to summary.json(), "favorite" to favorite.json())

    suspend fun favoriteKeys(): List<WallpaperKey> = request("favorite_keys")

    suspend fun favoritesList(sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
        request(
            "favorites_list",
            "sort" to sort.json(),
            "offset" to offset.json(),
            "limit" to limit.json(),
        )

    suspend fun foldersList(): List<Folder> = request("folders_list")

    suspend fun folderCreate(name: String): Folder = request("folder_create", "name" to name.json())

    suspend fun folderRename(folderId: Long, name: String): Folder =
        request("folder_rename", "folder_id" to folderId.json(), "name" to name.json())

    suspend fun folderDelete(folderId: Long) = requestUnit("folder_delete", "folder_id" to folderId.json())

    suspend fun folderItems(folderId: Long, sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
        request(
            "folder_items",
            "folder_id" to folderId.json(),
            "sort" to sort.json(),
            "offset" to offset.json(),
            "limit" to limit.json(),
        )

    suspend fun folderAdd(folderId: Long, summary: WallpaperSummary) =
        requestUnit("folder_add", "folder_id" to folderId.json(), "summary" to summary.json())

    suspend fun folderRemove(folderId: Long, key: WallpaperKey) =
        requestUnit("folder_remove", "folder_id" to folderId.json(), "key" to key.json())

    suspend fun foldersContaining(key: WallpaperKey): List<Long> =
        request("folders_containing", "key" to key.json())

    suspend fun historyAdd(providerId: ProviderId, text: String) =
        requestUnit("history_add", "provider_id" to providerId.json(), "text" to text.json())

    suspend fun historyList(providerId: ProviderId, limit: Int): List<SearchHistoryEntry> =
        request("history_list", "provider_id" to providerId.json(), "limit" to limit.json())

    suspend fun historyDelete(id: Long) = requestUnit("history_delete", "id" to id.json())

    suspend fun historyClear() = requestUnit("history_clear")

    // Downloads (events arrive through EngineClient.events) -----------------------------------

    suspend fun downloadStart(summary: WallpaperSummary): DownloadRecord =
        request("download_start", "summary" to summary.json())

    suspend fun downloadCancel(downloadId: Long) =
        requestUnit("download_cancel", "download_id" to downloadId.json())

    suspend fun downloadRetry(downloadId: Long): DownloadRecord =
        request("download_retry", "download_id" to downloadId.json())

    suspend fun downloadsList(): List<DownloadRecord> = request("downloads_list")

    suspend fun downloadFind(key: WallpaperKey): DownloadRecord? =
        request("download_find", "key" to key.json())

    suspend fun downloadsPendingCommits(): List<CommitRequest> = request("downloads_pending_commits")

    suspend fun downloadCommitDone(downloadId: Long, contentUri: String): DownloadRecord =
        request(
            "download_commit_done",
            "download_id" to downloadId.json(),
            "content_uri" to contentUri.json(),
        )

    suspend fun downloadCommitFailed(downloadId: Long, kind: ErrorKind): DownloadRecord =
        request("download_commit_failed", "download_id" to downloadId.json(), "kind" to kind.json())

    suspend fun downloadMarkMissing(downloadId: Long): DownloadRecord =
        request("download_mark_missing", "download_id" to downloadId.json())

    /** Removes the history row only; never deletes the published file. */
    suspend fun downloadRemoveRecord(downloadId: Long) =
        requestUnit("download_remove_record", "download_id" to downloadId.json())

    // Providers and images --------------------------------------------------------------------

    suspend fun listProviders(): List<ProviderInfo> = request("list_providers")

    /** Display names of every active and retired provider, by id (origin of library items). */
    suspend fun providerNames(): Map<ProviderId, String> = request("provider_names")

    suspend fun wallpaperDetail(providerId: ProviderId, externalId: String): WallpaperDetail =
        request(
            "wallpaper_detail",
            "provider_id" to providerId.json(),
            "external_id" to externalId.json(),
        )

    /** Absolute path of a cached image, downloading it when needed. */
    suspend fun imageFile(providerId: ProviderId, url: String, kind: ImageKind): String =
        request(
            "image_file",
            "provider_id" to providerId.json(),
            "url" to url.json(),
            "kind" to kind.json(),
        )

    /** Tag autocomplete of a provider that declares `Capabilities.tagSuggestions`. */
    suspend fun tagSuggestions(providerId: ProviderId, term: String, catalog: Catalog?): List<TagSuggestion> =
        request(
            "tag_suggestions",
            "provider_id" to providerId.json(),
            "term" to term.json(),
            "catalog" to catalog.json(),
        )

    /** Last observed request budget (no network); null when the provider does not track one. */
    suspend fun providerQuota(providerId: ProviderId): QuotaStatus? =
        request("provider_quota", "provider_id" to providerId.json())

    /** Asks the provider for its budget (one request that also counts against it). */
    suspend fun providerQuotaRefresh(providerId: ProviderId): QuotaStatus? =
        request("provider_quota_refresh", "provider_id" to providerId.json())

    /** Dominant colours: the provider palette, or extracted from the cached thumbnail. */
    suspend fun wallpaperPalette(summary: WallpaperSummary): List<Int> =
        request("wallpaper_palette", "summary" to summary.json())

    /** Other library entries with a byte-identical file. Hints only; never merged. */
    suspend fun libraryDuplicates(summary: WallpaperSummary): List<DuplicateHint> =
        request("library_duplicates", "summary" to summary.json())

    // Saved searches and provider sessions ------------------------------------------------------

    suspend fun savedSearchesList(providerId: ProviderId): List<SavedSearch> =
        request("saved_searches_list", "provider_id" to providerId.json())

    suspend fun savedSearchSave(providerId: ProviderId, name: String, query: SearchQuery): SavedSearch =
        request(
            "saved_search_save",
            "provider_id" to providerId.json(),
            "name" to name.json(),
            "query" to query.json(),
        )

    suspend fun savedSearchDelete(id: Long) = requestUnit("saved_search_delete", "id" to id.json())

    suspend fun providerSessionGet(providerId: ProviderId): ProviderSession? =
        request("provider_session_get", "provider_id" to providerId.json())

    suspend fun providerSessionSet(session: ProviderSession) =
        requestUnit("provider_session_set", "session" to session.json())

    // Saved palettes (v0.3.0) ------------------------------------------------------------------

    suspend fun savedPalettesList(): List<SavedPalette> = request("saved_palettes_list")

    /** Creates (`id` null) or replaces a saved palette. */
    suspend fun savedPaletteSave(id: Long?, name: String, colors: List<Int>): SavedPalette =
        request(
            "saved_palette_save",
            "id" to id.json(),
            "name" to name.json(),
            "colors" to colors.json(),
        )

    suspend fun savedPaletteDelete(id: Long) = requestUnit("saved_palette_delete", "id" to id.json())

    // Hidden tags (v0.7.0) ---------------------------------------------------------------------

    /** Hidden tags, oldest first. */
    suspend fun hiddenTagsList(): List<HiddenTag> = request("hidden_tags_list")

    /** Hides a tag. Fails with `AlreadyExists` for the same tag in the same scope. */
    suspend fun hiddenTagAdd(draft: HiddenTagDraft): HiddenTag = request("hidden_tag_add", "draft" to draft.json())

    suspend fun hiddenTagUpdate(id: Long, draft: HiddenTagDraft): HiddenTag =
        request("hidden_tag_update", "id" to id.json(), "draft" to draft.json())

    /** Removes a hidden tag and returns it, so the removal can be undone. */
    suspend fun hiddenTagDelete(id: Long): HiddenTag = request("hidden_tag_delete", "id" to id.json())

    /** Removes every hidden tag; returns how many there were. */
    suspend fun hiddenTagsClear(): Int = request("hidden_tags_clear")

    suspend fun cacheStats(): CacheStats = request("cache_stats")

    /** Clears cached images only. */
    suspend fun cacheClear() = requestUnit("cache_clear")

    // Pure tools ------------------------------------------------------------------------------

    /** Parses `#RGB`, `RGB`, `#RRGGBB` or `RRGGBB` into `0xRRGGBB`; null when malformed. */
    suspend fun colorParseHex(input: String): Int? = request("color_parse_hex", "input" to input.json())

    /** `#RRGGBB` upper-case. */
    suspend fun colorFormatHex(rgb: Int): String = request("color_format_hex", "rgb" to rgb.json())

    /** Nearest palette colour in OKLab; null when the palette is empty. */
    suspend fun colorNearest(palette: List<Int>, rgb: Int): ColorMatch? =
        request("color_nearest", "palette" to palette.json(), "rgb" to rgb.json())

    /** Crop/upscale evaluation of an image for a screen; null for degenerate sizes. */
    suspend fun fitEvaluate(imageWidth: Int, imageHeight: Int, screen: ScreenSpec): FitResult? =
        request(
            "fit_evaluate",
            "image_width" to imageWidth.json(),
            "image_height" to imageHeight.json(),
            "screen" to screen.json(),
        )
}
