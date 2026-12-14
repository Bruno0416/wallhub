package io.github.bruno0416.app.shared.components

import io.github.bruno0416.app.core.model.WallpaperKey

/**
 * Shared-element keys. Both ends of a hero transition build the key with the same function, so a
 * thumbnail and the screen it opens agree without knowing each other. Keys are plain strings
 * (stable, saveable, comparable).
 */
object HeroKeys {
    /** The search surface of Explore and the search field of the Search screen (container transform). */
    const val searchBar: String = "hero:search-bar"

    /** Origins of wallpaper tiles; the detail viewer opens with the origin of the tile it came from. */
    const val ORIGIN_EXPLORE: String = "explore"
    const val ORIGIN_LIBRARY: String = "library"
    const val ORIGIN_DOWNLOADS: String = "downloads"
    fun originOfCollection(folderId: Long): String = "collection:$folderId"

    /**
     * The wallpaper picture: grid tile and detail viewer (shared element). The same wallpaper can
     * be on screen in two tabs, so the key is scoped by [origin] (one of the `ORIGIN_*` values).
     */
    fun wallpaper(key: WallpaperKey, origin: String): String =
        "hero:wallpaper:$origin:${key.providerId}:${key.externalId}"

    /** The cover of a collection card and the header of its detail screen. */
    fun collection(folderId: Long): String = "hero:collection:$folderId"
}
