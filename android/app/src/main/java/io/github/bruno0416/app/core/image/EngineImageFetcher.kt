package io.github.bruno0416.app.core.image

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import io.github.bruno0416.app.core.bridge.EngineApi
import okio.FileSystem
import okio.Path.Companion.toPath

/** Memory-cache key of an [EngineImage]. Coil appends the request size and transformations. */
class EngineImageKeyer : Keyer<EngineImage> {
    override fun key(data: EngineImage, options: Options): String = data.cacheKey
}

/**
 * Loads an [EngineImage] through the engine: `image_file` returns the absolute path of the file in
 * the engine's disk cache (downloading it when needed), which Coil then decodes at the requested
 * size. Coil's own disk cache is off, so the engine cache is the only disk cache; the app has one
 * network stack (Rust). A bridge failure surfaces as the request error (the tile shows it).
 *
 * @param engine resolves the opened engine; called per request, so it may start the engine lazily.
 */
class EngineImageFetcher(
    private val data: EngineImage,
    private val engine: suspend () -> EngineApi,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val path = engine().imageFile(data.providerId, data.url, data.kind)
        return SourceFetchResult(
            source = ImageSource(file = path.toPath(), fileSystem = FileSystem.SYSTEM),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val engine: suspend () -> EngineApi) : Fetcher.Factory<EngineImage> {
        override fun create(data: EngineImage, options: Options, imageLoader: ImageLoader): Fetcher =
            EngineImageFetcher(data, engine)
    }
}
