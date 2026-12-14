package io.github.bruno0416.app.core.platform

import android.content.Context

/** Release builds never point a provider at a fixture server (see the debug source set). */
object FixtureEndpoints {
    @Suppress("UNUSED_PARAMETER", "RedundantSuspendModifier")
    suspend fun baseUrls(context: Context): Map<String, String> = emptyMap()
}
