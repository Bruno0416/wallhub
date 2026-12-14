package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.features.explore.domain.ResultsRequest
import io.github.bruno0416.app.features.explore.domain.colourIsRefinement
import io.github.bruno0416.app.features.explore.domain.resultsQueryFor
import io.github.bruno0416.app.features.explore.domain.colourResultsQuery
import io.github.bruno0416.app.features.explore.domain.similarResultsQuery
import io.github.bruno0416.app.features.explore.domain.tagResultsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultsQueriesTest {
    private val caps = testCapabilities()
    private val defaults = QueryDefaults()

    @Test
    fun tagQueryPrefersTheTagIdWhenTheProviderFiltersOnIt() {
        val withId = caps.copy(tagIdFilter = true)
        val query = tagResultsQuery(withId, defaults, tagId = "42", tagName = "forest")
        assertEquals("42", query?.tagId)
        assertEquals("", query?.text)
        assertTrue(query?.requiredTags.orEmpty().isEmpty())
        // Based on the provider default query: categories, sort and orientation.
        assertEquals(caps.defaultCategories, query?.categories)
        assertEquals(OrientationFilter.Portrait, query?.orientation)
    }

    @Test
    fun tagQueryFallsBackToRequiredTagsThenText() {
        val byTag = tagResultsQuery(caps, defaults, tagId = "42", tagName = " forest ")
        assertNull(byTag?.tagId)
        assertEquals(listOf("forest"), byTag?.requiredTags)

        val textOnly = caps.copy(tagFilters = false)
        val byText = tagResultsQuery(textOnly, defaults, tagId = null, tagName = "forest")
        assertEquals("forest", byText?.text)
        assertEquals(SortKey.Relevance, byText?.sort)
        assertNull(byText?.timeRange)
    }

    @Test
    fun tagQueryIsNullWhenNothingCanFilterOnTags() {
        val none = caps.copy(tagFilters = false, textSearch = false, tagIdFilter = false)
        assertNull(tagResultsQuery(none, defaults, "1", "forest"))
        assertNull(tagResultsQuery(caps, defaults, "1", "  "))
    }

    @Test
    fun colourQueryNeedsAPaletteColourOnANativeFilter() {
        val native = caps.copy(colorFilter = FilterSupport.Native, colorPalette = listOf(0x0099CC, 0xCC0000))
        assertEquals(0x0099CC, colourResultsQuery(native, defaults, 0x0099CC)?.color)
        assertNull(colourResultsQuery(native, defaults, 0x123456))
        assertFalse(colourIsRefinement(native))
    }

    @Test
    fun colourOnALocalRefinementProviderIsAllowedAndLabelledAsRefinement() {
        val local = caps.copy(colorFilter = FilterSupport.LocalRefinement)
        assertEquals(0x123456, colourResultsQuery(local, defaults, 0x123456)?.color)
        assertTrue(colourIsRefinement(local))
    }

    @Test
    fun colourQueryIsNullWithoutAColourFilter() {
        assertNull(colourResultsQuery(caps, defaults, 0x0099CC))
    }

    @Test
    fun similarQueryNeedsSimilarSupport() {
        assertNull(similarResultsQuery(caps, defaults, "abc"))
        val similar = caps.copy(similar = true)
        assertEquals("abc", similarResultsQuery(similar, defaults, "abc")?.similarTo)
        assertNull(similarResultsQuery(similar, defaults, " "))
    }

    @Test
    fun aRequestDelegatesToTheMatchingBuilder() {
        assertEquals(
            tagResultsQuery(caps, defaults, null, "forest"),
            resultsQueryFor(caps, defaults, ResultsRequest.Tag("forest")),
        )
        assertEquals(
            similarResultsQuery(caps, defaults, "abc"),
            resultsQueryFor(caps, defaults, ResultsRequest.Similar("abc")),
        )
        val noColour = caps.copy(colorFilter = FilterSupport.Unsupported, colorPalette = emptyList())
        assertNull(resultsQueryFor(noColour, defaults, ResultsRequest.Colour(0x336699)))
    }
}
