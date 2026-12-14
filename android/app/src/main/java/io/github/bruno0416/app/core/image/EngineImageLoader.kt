package io.github.bruno0416.app.core.image

import android.content.Context
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import io.github.bruno0416.app.core.bridge.EngineApi

/**
 * The app's single [ImageLoader]: [EngineImage] data only, memory cache on (25 % of the app
 * memory class, Coil's default sizing), Coil disk cache off and no network component.
 */
fun buildEngineImageLoader(context: Context, engine: suspend () -> EngineApi): ImageLoader =
    ImageLoader.Builder(context)
        .components {
            add(EngineImageKeyer())
            add(EngineImageFetcher.Factory(engine))
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache(null)
        .crossfade(false)
        .build()
