package io.github.bruno0416.app.features.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.BuildConfig
import io.github.bruno0416.app.features.settings.data.AssetLicenceRepository
import io.github.bruno0416.app.features.settings.domain.APP_NAME_TOKEN
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The licence inventory and every text it names are packaged in the app. Regression: with AGP 9
 * the legacy `assets.srcDir(FileCollection)` was ignored and the About licence list could not load.
 */
@RunWith(AndroidJUnit4::class)
class LicenceAssetsTest {
    @Test
    fun theInventoryAndAllItsTextsAreReadableFromTheInstalledApp() = runBlocking {
        val repository = AssetLicenceRepository(
            InstrumentationRegistry.getInstrumentation().targetContext.assets,
            BuildConfig.PRODUCT_NAME,
        )
        val inventory = repository.inventory()
        assertTrue(inventory.size > 100)
        val names = inventory.groups.flatMap { it.components }.map { it.name }
        assertTrue("app entry named", BuildConfig.PRODUCT_NAME in names && APP_NAME_TOKEN !in names)
        inventory.groups.flatMap { it.components }.flatMap { it.allTexts }.toSet().forEach { id ->
            assertTrue("empty text $id", repository.text(id).isNotBlank())
        }
    }
}
