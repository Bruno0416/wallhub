package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.orientationChoices
import io.github.bruno0416.app.core.query.withColour
import io.github.bruno0416.app.core.query.withOrientationChoice
import io.github.bruno0416.app.features.explore.domain.ResultsRequest
import io.github.bruno0416.app.features.explore.domain.colourIsRefinement
import io.github.bruno0416.app.features.explore.domain.defaultExploreQuery
import io.github.bruno0416.app.features.explore.domain.emptyNeedsWiderOrientation
import io.github.bruno0416.app.features.explore.domain.paletteIsRefinement
import io.github.bruno0416.app.features.explore.domain.paletteResultsQuery
import io.github.bruno0416.app.features.explore.domain.resolveResultsQuery
import io.github.bruno0416.app.features.explore.domain.searchSummary
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colour and palette results queries, colour snapping and the empty-feed widening. */
class ColourQueriesTest {
    private val defaults = QueryDefaults()

    /** A provider that searches colours and palettes natively and ranks by relevance. */
    private val native = testCapabilities().copy(
        sorts = listOf(SortKey.Relevance, SortKey.Random),
        defaultSort = SortKey.Relevance,
        categories = emptyList(),
        defaultCategories = emptyList(),
        orientation = FilterSupport.Native,
        fitScreen = FilterSupport.Unsupported,
        colorFilter = FilterSupport.Native,
        paletteSearch = FilterSupport.Native,
    )

    @Test
    fun aNativeColourIsNotARefinement() {
        assertFalse(colourIsRefinement(native))
        assertFalse(paletteIsRefinement(native))
    }

    @Test
    fun aPaletteQueryMatchesAllColoursByRelevance() {
        val query = paletteResultsQuery(native, defaults, listOf(0x112233, 0x445566, 0x112233))!!
        assertEquals(listOf(0x112233, 0x445566), query.palette)
        assertEquals(PaletteMatch.All, query.paletteMatch)
        assertNull(query.color)
        assertEquals(SortKey.Relevance, query.sort)
        // Explore's default orientation still applies to a colour search of the whole catalogue.
        assertEquals(OrientationFilter.Portrait, query.orientation)
        assertTrue(query.searchSummary().isActive)
    }

    @Test
    fun aPaletteQueryNeedsPaletteSearchAndTwoToFiveColours() {
        assertNull(paletteResultsQuery(native.copy(paletteSearch = FilterSupport.Unsupported), defaults, listOf(1, 2)))
        assertNull(paletteResultsQuery(native, defaults, listOf(1)))
        assertNull(paletteResultsQuery(native, defaults, listOf(1, 2, 3, 4, 5, 6)))
        assertEquals(5, paletteResultsQuery(native, defaults, listOf(1, 2, 3, 4, 5))?.palette?.size)
    }

    @Test
    fun aRefiningPaletteSearchIsLabelledAndKeepsTheProviderSortWithoutRelevance() {
        val remote = testCapabilities().copy(
            sorts = listOf(SortKey.DateAdded),
            paletteSearch = FilterSupport.LocalRefinement,
        )
        val query = paletteResultsQuery(remote, defaults, listOf(1, 2))!!
        assertEquals(SortKey.DateAdded, query.sort)
        assertTrue(paletteIsRefinement(remote))
    }

    @Test
    fun aSingleColourIsSnappedToANativePalette() = runTest {
        val snapping = testCapabilities().copy(colorFilter = FilterSupport.Native, colorPalette = listOf(0x0099CC, 0xCC0000))
        val asked = mutableListOf<Int>()
        val query = resolveResultsQuery(snapping, defaults, ResultsRequest.Colour(0x0A90C0)) { palette, rgb ->
            assertEquals(snapping.colorPalette, palette)
            asked += rgb
            0x0099CC
        }
        assertEquals(0x0099CC, query?.color)
        assertEquals(listOf(0x0A90C0), asked)

        // A palette colour needs no snapping; no match means no query.
        assertEquals(0xCC0000, resolveResultsQuery(snapping, defaults, ResultsRequest.Colour(0xCC0000)) { _, _ -> error("not called") }?.color)
        assertNull(resolveResultsQuery(snapping, defaults, ResultsRequest.Colour(0x123456)) { _, _ -> null })
    }

    @Test
    fun nativeOrientationIsOfferedAndThePortraitDefaultApplies() {
        assertTrue(DefaultOrientation.Portrait in orientationChoices(native, hasScreen = true))
        assertEquals(OrientationFilter.Portrait, defaultExploreQuery(native, defaults).orientation)
    }

    @Test
    fun anEmptyDefaultFeedOffersAllOrientationsInsteadOfTheSameReset() {
        val default = defaultExploreQuery(native, defaults)
        assertTrue(emptyNeedsWiderOrientation(default, native, defaults))
        // Text alone still widens first; other filters keep "reset filters".
        assertTrue(emptyNeedsWiderOrientation(default.copy(text = "forest"), native, defaults))
        assertFalse(emptyNeedsWiderOrientation(default.copy(palette = listOf(1, 2)), native, defaults))
        // Already every orientation: nothing to widen.
        val any = default.withOrientationChoice(DefaultOrientation.Any, native, null)
        assertFalse(emptyNeedsWiderOrientation(any, native, defaults))
    }

    @Test
    fun aColourChoiceReplacesAPaletteSoTheyNeverCoexist() {
        val palette = defaultExploreQuery(native, defaults).copy(palette = listOf(0xFF9900, 0x333399), paletteMatch = PaletteMatch.All)

        val coloured = palette.withColour(0x112233)
        assertEquals(0x112233, coloured.color)
        assertTrue(coloured.palette.isEmpty())
        assertEquals(PaletteMatch.Any, coloured.paletteMatch)

        val cleared = palette.withColour(null)
        assertEquals(null, cleared.color)
        assertTrue(cleared.palette.isEmpty())
    }
}
