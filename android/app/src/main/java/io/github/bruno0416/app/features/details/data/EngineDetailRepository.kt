package io.github.bruno0416.app.features.details.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.DuplicateHint
import io.github.bruno0416.app.core.model.FitResult
import io.github.bruno0416.app.core.model.ImageKind
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ScreenSpecProvider
import io.github.bruno0416.app.features.details.domain.DetailRepository

/** [DetailRepository] over the engine bridge. [engine] opens the engine on first use. */
class EngineDetailRepository(
    private val engine: suspend () -> EngineApi,
    private val screen: ScreenSpecProvider,
) : DetailRepository {
    override suspend fun detail(key: WallpaperKey): WallpaperDetail =
        engine().wallpaperDetail(key.providerId, key.externalId)

    override suspend fun fit(summary: WallpaperSummary): FitResult? =
        engine().fitEvaluate(summary.width, summary.height, screen.screenSpec())

    override suspend fun isFavourite(key: WallpaperKey): Boolean = key in engine().favoriteKeys()

    override suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean =
        engine().favoriteSet(summary, favourite)

    override suspend fun originalFile(summary: WallpaperSummary): String =
        engine().imageFile(summary.key.providerId, summary.originalUrl, ImageKind.Original)

    override suspend fun palette(summary: WallpaperSummary): List<Int> = engine().wallpaperPalette(summary)

    override suspend fun duplicates(summary: WallpaperSummary): List<DuplicateHint> =
        engine().libraryDuplicates(summary)

    override suspend fun provider(providerId: ProviderId): ProviderInfo? =
        engine().listProviders().firstOrNull { it.descriptor.id == providerId }

    override suspend fun providerName(providerId: ProviderId): String? = engine().providerNames()[providerId]
}
