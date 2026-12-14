package io.github.bruno0416.app.shared.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderAvatarLogicTest {
    @Test
    fun initialsUseTheFirstLettersOfUpToTwoWords() {
        assertEquals("W", providerInitials("Wallhaven"))
        assertEquals("AC", providerInitials("Alpha Coders"))
        assertEquals("AB", providerInitials("  alpha   beta gamma "))
        assertEquals("?", providerInitials("   "))
    }

    @Test
    fun tonalIndexIsStableAndInRange() {
        listOf("wallhaven", "alpha_coders", "", "x".repeat(500)).forEach { id ->
            val index = providerTonalIndex(id)
            assertTrue(index in 0..2)
            assertEquals(index, providerTonalIndex(id))
        }
    }

    @Test
    fun curatedProvidersGetInitialsNotLogos() {
        assertEquals("NS", providerInitials("NASA SVS"))
    }

    @Test
    fun domainAndCamelCaseNamesGetTwoInitials() {
        assertEquals("WC", providerInitials("Wallpapers.com"))
        assertEquals("AP", providerInitials("ArtPexels"))
        assertEquals("NW", providerInitials("NexWall"))
        // Retired providers still show their origin in the library.
        assertEquals("CW", providerInitials("CalyxOS Wallpapers"))
    }

    @Test
    fun sixProvidersInRegistryOrderAreAllDistinguishable() {
        val names = listOf("Wallhaven", "Alpha Coders", "NASA SVS", "Wallpapers.com", "ArtPexels", "NexWall")
        val looks = names.mapIndexed { index, name -> providerInitials(name) to providerTonalIndexAt(index) }
        assertEquals(names.size, looks.toSet().size)
    }

    @Test
    fun neighbouringRowsNeverShareAPaletteSlot() {
        val slots = (0 until 4).map(::providerTonalIndexAt)
        assertEquals(listOf(0, 1, 2, 0), slots)
        slots.zipWithNext().forEach { (a, b) -> assertTrue(a != b) }
    }
}
