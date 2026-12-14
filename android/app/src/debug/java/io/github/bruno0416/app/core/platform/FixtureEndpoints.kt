package io.github.bruno0416.app.core.platform

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Debug builds only: provider base URLs of the local fixture server
 * (`rust/crates/engine/examples/fixture_server.rs`), read from `files/debug-base-urls.json`,
 * a JSON object of provider id to URL written over adb (`run-as <package>`). No file means the
 * live providers. The release source set has a variant that always returns an empty map, and the
 * release engine ignores overrides anyway (ADR-0024).
 */
object FixtureEndpoints {
    private const val FILE_NAME = "debug-base-urls.json"
    private const val TAG = "FixtureEndpoints"

    suspend fun baseUrls(context: Context): Map<String, String> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.isFile) return@withContext emptyMap()
        try {
            Json.decodeFromString<Map<String, String>>(file.readText()).also {
                Log.i(TAG, "fixture endpoints for ${it.keys.sorted()}")
            }
        } catch (e: IOException) {
            Log.w(TAG, "$FILE_NAME unreadable, using the live providers", e)
            emptyMap()
        } catch (e: SerializationException) {
            Log.w(TAG, "$FILE_NAME is not a JSON object of strings, using the live providers", e)
            emptyMap()
        }
    }
}
