package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.settings.domain.LicenceComponent
import io.github.bruno0416.app.features.settings.domain.LicenceGroup
import io.github.bruno0416.app.features.settings.domain.LicenceGroupKind
import io.github.bruno0416.app.features.settings.domain.LicenceInventory
import kotlinx.serialization.json.Json
import io.github.bruno0416.app.features.settings.presentation.screens.nativeTagExclusionProviders
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutContentTest {
    private fun provider(id: String, name: String, exclusion: FilterSupport) = ProviderInfo(
        descriptor = testProvider(id = id).descriptor.let {
            ProviderDescriptor(it.id, name, it.websiteUrl, it.auth, testCapabilities().copy(tagExclusion = exclusion))
        },
        hasCredential = false,
    )

    @Test
    fun onlyProvidersThatExcludeNativelyAreNamedInTheHiddenTagsNote() {
        val providers = listOf(
            provider("native", "Native One", FilterSupport.Native),
            provider("local", "Local One", FilterSupport.LocalRefinement),
            provider("none", "None", FilterSupport.Unsupported),
        )
        assertEquals(listOf("Native One"), nativeTagExclusionProviders(providers))
        assertTrue(nativeTagExclusionProviders(providers.drop(1)).isEmpty())
    }

    @Test
    fun theBundledInventoryParsesAndEveryTextItNamesIsBundled() {
        val dir = File("../licenses")
        val inventory = Json { ignoreUnknownKeys = true }
            .decodeFromString(LicenceInventory.serializer(), File(dir, "inventory.json").readText())
        val kinds = inventory.groups.map { it.kind }
        assertEquals(
            listOf(LicenceGroupKind.Bundled, LicenceGroupKind.Android, LicenceGroupKind.Native, LicenceGroupKind.Own),
            kinds,
        )
        inventory.groups.filter { it.kind != LicenceGroupKind.Own }.flatMap { it.components }.forEach { component ->
            assertTrue("${component.name} has no licence text", component.texts.isNotEmpty())
            component.allTexts.forEach { id -> assertTrue("missing text $id", File(dir, "texts/$id.txt").isFile) }
        }
        // The font and the icon geometry carry their own notices, and a Compose library is listed.
        assertTrue(inventory.groups.first().components.any { it.name == "Google Sans Flex" && it.licence == "OFL-1.1" })
        assertTrue(inventory.groups.first().components.any { it.name == "Fluent UI System Icons" && it.notices.isNotEmpty() })
        assertTrue(inventory.groups[1].components.any { it.name == "androidx.compose.material3" })
        assertTrue(inventory.groups[2].components.any { it.name == "jni" })
    }

    @Test
    fun aComponentIsFoundByNameAndVersionOnly() {
        val inventory = LicenceInventory(
            listOf(
                LicenceGroup("native", listOf(LicenceComponent("serde", "1.0.0", "MIT", "u"), LicenceComponent("serde", "2.0.0", "MIT", "u"))),
            ),
        )
        assertEquals("2.0.0", inventory.find("serde", "2.0.0")?.version)
        assertEquals(null, inventory.find("serde", "3.0.0"))
        assertEquals(2, inventory.size)
    }

    /**
     * The About logo is a faithful conversion of the master `design/brand/logos/symbol.svg`:
     * same path data and the same colours, in the same order (background first).
     */
    @Test
    fun theBrandSymbolDrawableMatchesTheMaster() {
        val svg = File("../../design/brand/logos/symbol.svg").readText()
        val vector = File("src/main/res/drawable/brand_symbol.xml").readText()

        val masterPaths = Regex("""<path[^>]*fill="#([0-9A-Fa-f]{6})"[^>]*\sd="([^"]+)"""").findAll(svg)
            .map { it.groupValues[1].uppercase() to it.groupValues[2] }.toList()
        val masterBackground = Regex("""<rect[^>]*fill="#([0-9A-Fa-f]{6})"""").find(svg)!!.groupValues[1].uppercase()
        val hub = Regex("""<circle[^>]*cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)" fill="#([0-9A-Fa-f]{6})"""").find(svg)!!.groupValues

        val drawn = Regex("""android:fillColor="#FF([0-9A-Fa-f]{6})"\s+android:pathData="([^"]+)"""").findAll(vector)
            .map { it.groupValues[1].uppercase() to it.groupValues[2] }.toList()

        assertEquals(masterPaths.size + 2, drawn.size)
        assertEquals(masterBackground, drawn.first().first)
        assertEquals("M0,0h108v108h-108z", drawn.first().second)
        assertEquals(masterPaths, drawn.subList(1, drawn.size - 1))

        val (cx, cy, r) = hub.subList(1, 4).map { it.toDouble() }
        val hubPath = drawn.last()
        assertEquals(hub[4].uppercase(), hubPath.first)
        val start = "%.2f".format(java.util.Locale.ROOT, cx - r).trimEnd('0').trimEnd('.')
        val diameter = "%.2f".format(java.util.Locale.ROOT, 2 * r).trimEnd('0').trimEnd('.')
        assertEquals("M$start,$cy" + "a$r,$r 0 1 0 $diameter,0a$r,$r 0 1 0 -$diameter,0z", hubPath.second)
        assertTrue("108-unit master canvas cropped to the launcher window", vector.contains("android:translateX=\"-18\""))
    }
}
