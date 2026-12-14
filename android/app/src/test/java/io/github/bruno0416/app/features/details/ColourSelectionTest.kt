package io.github.bruno0416.app.features.details

import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.features.details.domain.colourSelectionLimit
import io.github.bruno0416.app.features.details.domain.toggleColour
import io.github.bruno0416.app.features.explore.testCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class ColourSelectionTest {
    private val caps = testCapabilities()

    @Test
    fun theLimitFollowsTheDeclaredColourSearch() {
        assertEquals(0, colourSelectionLimit(null))
        assertEquals(0, colourSelectionLimit(caps))
        assertEquals(1, colourSelectionLimit(caps.copy(colorPalette = listOf(0x112233))))
        assertEquals(1, colourSelectionLimit(caps.copy(colorFilter = FilterSupport.LocalRefinement)))
        assertEquals(MAX_PALETTE_COLORS, colourSelectionLimit(caps.copy(paletteSearch = FilterSupport.LocalRefinement)))
        assertEquals(MAX_PALETTE_COLORS, colourSelectionLimit(caps.copy(paletteSearch = FilterSupport.Native)))
    }

    @Test
    fun togglingAddsRemovesAndRespectsTheLimit() {
        assertEquals(emptyList<Int>(), toggleColour(emptyList(), 1, limit = 0))
        assertEquals(listOf(2), toggleColour(listOf(1), 2, limit = 1))
        assertEquals(emptyList<Int>(), toggleColour(listOf(1), 1, limit = 1))
        assertEquals(listOf(1, 2), toggleColour(listOf(1), 2, limit = 5))
        assertEquals(listOf(1, 2), toggleColour(listOf(1, 2), 3, limit = 2))
        assertEquals(listOf(2), toggleColour(listOf(1, 2), 1, limit = 2))
    }
}
