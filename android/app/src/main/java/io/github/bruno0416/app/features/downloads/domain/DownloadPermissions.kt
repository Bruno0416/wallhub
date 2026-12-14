package io.github.bruno0416.app.features.downloads.domain

import io.github.bruno0416.app.core.model.ProviderId

/**
 * Which providers may save a wallpaper again (retry, download again). Only active providers whose
 * terms authorise downloads do; a retired provider or one that allows viewing only does not. Throws
 * `BridgeException` on an engine error.
 */
fun interface DownloadPermissions {
    suspend fun savableProviders(): Set<ProviderId>
}
