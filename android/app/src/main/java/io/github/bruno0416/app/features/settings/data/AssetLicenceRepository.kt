package io.github.bruno0416.app.features.settings.data

import android.content.res.AssetManager
import io.github.bruno0416.app.features.settings.domain.LicenceInventory
import io.github.bruno0416.app.features.settings.domain.LicenceRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Reads the licence inventory and texts the Gradle build copies from `android/licenses` into the
 * assets (`licenses/inventory.json`, `licenses/texts/<id>.txt`). Works offline; the inventory is
 * parsed once per process, with the app's own entry named [appName].
 */
class AssetLicenceRepository(
    private val assets: AssetManager,
    private val appName: String,
) : LicenceRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cached: LicenceInventory? = null

    override suspend fun inventory(): LicenceInventory = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            val raw = assets.open("$DIR/inventory.json").bufferedReader().use { it.readText() }
            try {
                json.decodeFromString(LicenceInventory.serializer(), raw).withAppName(appName)
            } catch (error: SerializationException) {
                throw IOException("Licence inventory unreadable", error)
            }
        }.also { cached = it }
    }

    override suspend fun text(id: String): String {
        require(ID.matches(id)) { "Not a licence text id" }
        return withContext(Dispatchers.IO) {
            assets.open("$DIR/texts/$id.txt").bufferedReader().use { it.readText() }
        }
    }

    private companion object {
        const val DIR = "licenses"
        val ID = Regex("^[a-z0-9-]{1,64}$")
    }
}
