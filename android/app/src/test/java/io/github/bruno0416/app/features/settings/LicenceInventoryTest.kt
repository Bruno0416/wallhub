package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.features.settings.domain.APP_NAME_TOKEN
import io.github.bruno0416.app.features.settings.domain.LicenceComponent
import io.github.bruno0416.app.features.settings.domain.LicenceGroup
import io.github.bruno0416.app.features.settings.domain.LicenceInventory
import org.junit.Assert.assertEquals
import org.junit.Test

class LicenceInventoryTest {
    private fun component(name: String) =
        LicenceComponent(name = name, version = "1", licence = "MIT", url = "")

    @Test
    fun theAppEntryTakesTheProductNameAndOtherEntriesKeepTheirs() {
        val inventory = LicenceInventory(
            groups = listOf(
                LicenceGroup("own", listOf(component(APP_NAME_TOKEN), component("motion"))),
                LicenceGroup("android", listOf(component("core"))),
            ),
        )

        val named = inventory.withAppName("Product")

        assertEquals(listOf("Product", "motion", "core"), named.groups.flatMap { it.components }.map { it.name })
        assertEquals(named.groups[0].components[0], named.find("Product", "1"))
    }
}
