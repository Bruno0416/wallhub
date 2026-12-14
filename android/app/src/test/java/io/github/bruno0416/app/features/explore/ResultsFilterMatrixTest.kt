package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.domain.HiddenTagsApplicability
import io.github.bruno0416.app.features.explore.domain.ResultsMode
import io.github.bruno0416.app.features.explore.domain.compatibleWith
import io.github.bruno0416.app.features.explore.domain.resultsFilters
import io.github.bruno0416.app.features.explore.domain.resultsMode
import io.github.bruno0416.app.features.explore.domain.withoutCriterion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The capability matrix: per provider (declared capabilities) and mode, which filters may combine. */
class ResultsFilterMatrixTest {
    /** Wallhaven as the engine declares it (v0.7.0). */
    private val wallhaven: Capabilities = testCapabilities().copy(
        tagIdFilter = true,
        similar = true,
        sorts = listOf(SortKey.DateAdded, SortKey.Relevance, SortKey.Random, SortKey.Views, SortKey.Favorites, SortKey.Toplist),
        categories = listOf(WallpaperCategory.General, WallpaperCategory.Anime, WallpaperCategory.People),
        colorPalette = listOf(0x660000, 0x0066CC),
        colorFilter = FilterSupport.Native,
        paletteSearch = FilterSupport.LocalRefinement,
        seededRandom = true,
        tagExclusion = FilterSupport.Native,
    )

    /** Alpha Coders as the engine declares it (v0.7.0). */
    private val alphaCoders: Capabilities = testCapabilities().copy(
        tagFilters = false,
        tagIdFilter = true,
        tagSuggestions = true,
        fileTypes = emptyList(),
        categories = emptyList(),
        defaultCategories = emptyList(),
        sorts = listOf(SortKey.DateAdded, SortKey.HighestRated, SortKey.Random),
        timeRanges = emptyList(),
        defaultTimeRange = null,
        exactResolutions = false,
        colorFilter = FilterSupport.LocalRefinement,
        paletteSearch = FilterSupport.LocalRefinement,
        catalogs = listOf(Catalog.Mobile, Catalog.Desktop),
        defaultCatalog = Catalog.Mobile,
        randomSingleBatch = true,
        tagExclusion = FilterSupport.LocalRefinement,
    )

    @Test fun modeFollowsTheCriterionWithSimilarAndExactTagFirst() {
        assertEquals(ResultsMode.Browse, SearchQuery().resultsMode())
        assertEquals(ResultsMode.Text, SearchQuery(text = "forest").resultsMode())
        assertEquals(ResultsMode.Text, SearchQuery(requiredTags = listOf("forest")).resultsMode())
        assertEquals(ResultsMode.TagId, SearchQuery(tagId = "42", color = 0x660000).resultsMode())
        assertEquals(ResultsMode.Similar, SearchQuery(similarTo = "abc", tagId = "42").resultsMode())
        assertEquals(ResultsMode.Colour, SearchQuery(color = 0x660000).resultsMode())
        assertEquals(ResultsMode.Palette, SearchQuery(palette = listOf(1, 2)).resultsMode())
    }

    @Test fun wallhavenExactTagKeepsUrlFiltersButNoOtherTermsAndNoNativeExclusion() {
        val f = resultsFilters(wallhaven, ResultsMode.TagId)
        assertFalse(f.text)
        assertFalse(f.tags)
        assertFalse(f.fileType)
        // Verified live 2026-12-12: category/purity/resolution/ratio/colour params combine with id:N.
        assertTrue(f.categories)
        assertTrue(f.minResolution)
        assertTrue(f.ratios)
        assertTrue(f.orientation)
        assertEquals(FilterSupport.Native, f.colour)
        assertTrue(SortKey.Random in f.sorts)
        assertEquals(HiddenTagsApplicability.NotApplicable, f.hiddenTags)
    }

    @Test fun wallhavenTextAndColourModesKeepEverythingDeclared() {
        val text = resultsFilters(wallhaven, ResultsMode.Text)
        assertTrue(text.text)
        assertTrue(text.tags)
        assertTrue(text.fileType)
        assertEquals(HiddenTagsApplicability.Native, text.hiddenTags)
        val colour = resultsFilters(wallhaven, ResultsMode.Colour)
        assertEquals(wallhaven.sorts, colour.sorts)
        assertTrue(colour.timeRange)
        assertEquals(FilterSupport.LocalRefinement, colour.palette)
    }

    @Test fun similarCannotTakeWords() {
        val f = resultsFilters(wallhaven, ResultsMode.Similar)
        assertFalse(f.text)
        assertTrue(f.categories)
        assertEquals(HiddenTagsApplicability.Native, f.hiddenTags)
    }

    @Test fun alphaCodersExactTagDropsTheSingleBatchRandomSortAndRefinesHiddenTagsLocally() {
        val f = resultsFilters(alphaCoders, ResultsMode.TagId)
        assertEquals(listOf(SortKey.DateAdded, SortKey.HighestRated), f.sorts)
        assertFalse(f.timeRange)
        assertFalse(f.categories)
        assertTrue(f.catalog)
        assertTrue(f.minResolution)
        assertTrue(f.orientation)
        assertEquals(FilterSupport.LocalRefinement, f.colour)
        assertEquals(HiddenTagsApplicability.LocalRefinement, f.hiddenTags)
        // Browsing (no words, no tag) keeps the random batch.
        assertTrue(SortKey.Random in resultsFilters(alphaCoders, ResultsMode.Browse).sorts)
        assertTrue(SortKey.Random in resultsFilters(alphaCoders, ResultsMode.Colour).sorts)
        assertFalse(SortKey.Random in resultsFilters(alphaCoders, ResultsMode.Text).sorts)
    }

    @Test fun aProviderWithoutExclusionReportsNotApplicable() {
        val f = resultsFilters(testCapabilities(), ResultsMode.Text)
        assertEquals(HiddenTagsApplicability.NotApplicable, f.hiddenTags)
    }

    @Test fun anExactTagQueryNeverCarriesOtherTerms() {
        val q = SearchQuery(
            text = "forest",
            requiredTags = listOf("sea"),
            excludedTags = listOf("city"),
            uploader = "someone",
            fileType = FileType.Png,
            tagId = "42",
            categories = listOf(WallpaperCategory.General),
            color = 0x660000,
        ).compatibleWith(wallhaven)
        assertEquals("", q.text)
        assertTrue(q.requiredTags.isEmpty())
        assertTrue(q.excludedTags.isEmpty())
        assertNull(q.uploader)
        assertNull(q.fileType)
        assertEquals("42", q.tagId)
        assertEquals(listOf(WallpaperCategory.General), q.categories)
        assertEquals(0x660000, q.color)
    }

    @Test fun similarDropsWordsAndAnExactTag() {
        val q = SearchQuery(similarTo = "abc", text = "forest", tagId = "42").compatibleWith(wallhaven)
        assertEquals("abc", q.similarTo)
        assertEquals("", q.text)
        assertNull(q.tagId)
    }

    @Test fun aSortTheModeCannotCarryFallsBackToTheDefault() {
        val q = SearchQuery(tagId = "7", sort = SortKey.Random, seed = "abc123").compatibleWith(alphaCoders)
        assertEquals(SortKey.DateAdded, q.sort)
        assertNull(q.seed)
    }

    @Test fun compatibleQueriesAreUnchangedSoPagingKeepsTheSeed() {
        val q = SearchQuery(sort = SortKey.Random, seed = "abc123", color = 0x660000)
        assertEquals(q, q.compatibleWith(wallhaven))
        val browse = SearchQuery(sort = SortKey.Random)
        assertEquals(browse, browse.compatibleWith(alphaCoders))
    }

    @Test fun aSingleSortProviderKeepsItsOnlySort() {
        val only = alphaCoders.copy(sorts = listOf(SortKey.Random), defaultSort = SortKey.Random)
        val q = SearchQuery(tagId = "7", sort = SortKey.Random, seed = "s")
        assertEquals(q, q.compatibleWith(only))
    }

    @Test fun removingTheCriterionKeepsTheFilters() {
        val q = SearchQuery(tagId = "42", minResolution = null, categories = listOf(WallpaperCategory.Anime), paletteMatch = PaletteMatch.Any)
        val browse = q.withoutCriterion(wallhaven)
        assertNull(browse.tagId)
        assertEquals(listOf(WallpaperCategory.Anime), browse.categories)
        assertEquals(ResultsMode.Browse, browse.resultsMode())
    }
}
