package io.github.bruno0416.app.features.library

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.platform.ScreenSpecProvider
import io.github.bruno0416.app.features.details.data.EngineDetailRepository
import io.github.bruno0416.app.features.downloads.data.EngineDownloadPermissions
import io.github.bruno0416.app.features.explore.testCapabilities
import io.github.bruno0416.app.features.explore.testProvider
import io.github.bruno0416.app.features.library.data.EngineProviderNames
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Origin names and download permissions read by the data layers (v0.4.0): retired providers keep
 * their name (`provider_names`), and only active providers that authorise downloads may save.
 */
class ProviderOriginTest {
    private val fake = FakeEngineClient().apply {
        // CalyxOS Wallpapers was retired: it is no longer listed but still named.
        respondProviderNames(mapOf("wallhaven" to "Wallhaven", "nasa-svs" to "NASA SVS", "calyxos" to "CalyxOS Wallpapers"))
        respondProviders(
            listOf(
                testProvider("wallhaven"),
                testProvider("nasa-svs"),
                testProvider("artpexels", caps = testCapabilities().copy(download = DownloadAuthorization.PendingPermission)),
                testProvider("nexwall", caps = testCapabilities().copy(download = DownloadAuthorization.DisplayOnly)),
            ),
        )
    }
    private val engine: suspend () -> EngineApi = { EngineApi(fake) }

    @Test
    fun `library names include retired providers`() = runTest {
        val names = EngineProviderNames(engine).names()

        assertEquals("CalyxOS Wallpapers", names["calyxos"])
        assertEquals("NASA SVS", names["nasa-svs"])
        assertTrue(fake.calls.none { it.method == "list_providers" })
    }

    @Test
    fun `the detail falls back to the retired provider's name`() = runTest {
        val repository = EngineDetailRepository(engine, object : ScreenSpecProvider {
            override fun screenSpec() = ScreenSpec(1080, 2400)
            override fun density() = 1f
        })

        assertNull(repository.provider("calyxos"))
        assertEquals("CalyxOS Wallpapers", repository.providerName("calyxos"))
        assertNull(repository.providerName("unknown"))
    }

    @Test
    fun `only active providers that authorise downloads may save again`() = runTest {
        val savable = EngineDownloadPermissions(engine).savableProviders()

        assertEquals(setOf("wallhaven", "nasa-svs"), savable)
    }
}
