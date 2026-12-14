package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.model.AspectRatioSpec
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.search.domain.RatingAvailability
import io.github.bruno0416.app.features.search.domain.ResolutionMode
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.advancedCount
import io.github.bruno0416.app.features.search.domain.canSubmit
import io.github.bruno0416.app.features.search.domain.fromQuery
import io.github.bruno0416.app.features.search.domain.parseTags
import io.github.bruno0416.app.features.search.domain.ratingAvailability
import io.github.bruno0416.app.features.search.domain.toQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryMapperTest {
    private val caps = fullCaps()
    private val safeOnly = setOf(ContentRating.Safe, ContentRating.Sketchy)

    private fun SearchDraft.query(c: io.github.bruno0416.app.core.model.Capabilities = caps) = toQuery(c, safeOnly, Screen)

    @Test fun `default draft maps to a plain query with provider defaults`() {
        val q = SearchDraft.initial(caps).query()
        assertEquals("", q.text)
        assertEquals(listOf(WallpaperCategory.General), q.categories)
        assertEquals(SortKey.DateAdded, q.sort)
        assertEquals(OrientationFilter.Portrait, q.orientation)
        assertEquals(listOf(ContentRating.Safe), q.ratings)
        assertNull(q.timeRange)
        assertNull(q.color)
        assertNull(q.fit)
    }

    @Test fun `words choose relevance unless the user picked a sort`() {
        assertEquals(SortKey.Relevance, SearchDraft(text = "sea").query().sort)
        assertEquals(SortKey.Views, SearchDraft(text = "sea", sort = SortKey.Views).query().sort)
        assertEquals(SortKey.DateAdded, SearchDraft(text = "  ").query().sort)
    }

    @Test fun `toplist range is only sent with toplist`() {
        assertNull(SearchDraft(sort = SortKey.Views, timeRange = TimeRange.Week).query().timeRange)
        assertEquals(TimeRange.Week, SearchDraft(sort = SortKey.Toplist, timeRange = TimeRange.Week).query().timeRange)
        assertEquals(TimeRange.Month, SearchDraft(sort = SortKey.Toplist).query().timeRange)
        // A range the provider does not offer falls back to its default.
        assertEquals(TimeRange.Month, SearchDraft(sort = SortKey.Toplist, timeRange = TimeRange.Year).query().timeRange)
    }

    @Test fun `unsupported controls are never sent`() {
        val draft = SearchDraft(
            text = "x",
            orientation = OrientationFilter.Landscape,
            fitMyScreen = true,
            resolutionMode = ResolutionMode.AtLeast,
            resolutionWidth = "1920",
            resolutionHeight = "1080",
            ratio = AspectRatioSpec(16, 9),
            fileType = FileType.Png,
            tags = "cat, -dog",
            ratings = listOf(ContentRating.Safe, ContentRating.Sketchy),
            sort = SortKey.Toplist,
            requestedColor = Blue,
            providerColor = Blue,
        )
        val q = draft.query(bareCaps())
        assertEquals(OrientationFilter.Any, q.orientation)
        assertNull(q.fit)
        assertNull(q.minResolution)
        assertTrue(q.ratios.isEmpty())
        assertNull(q.fileType)
        assertTrue(q.requiredTags.isEmpty() && q.excludedTags.isEmpty())
        assertEquals(listOf(ContentRating.Safe), q.ratings)
        assertEquals(SortKey.DateAdded, q.sort)
        assertNull(q.timeRange)
        assertNull(q.color)
    }

    @Test fun `supported controls are sent`() {
        val q = SearchDraft(
            orientation = OrientationFilter.Landscape,
            fitMyScreen = true,
            resolutionMode = ResolutionMode.Exactly,
            resolutionWidth = "1920",
            resolutionHeight = "1080",
            ratio = AspectRatioSpec(16, 9),
            fileType = FileType.Png,
            tags = "cat, -dog",
            ratings = listOf(ContentRating.Safe, ContentRating.Sketchy),
        ).query()
        assertEquals(OrientationFilter.Landscape, q.orientation)
        assertEquals(Screen, q.fit?.screen)
        assertEquals(listOf(Resolution(1920, 1080)), q.exactResolutions)
        assertNull(q.minResolution)
        assertEquals(listOf(AspectRatioSpec(16, 9)), q.ratios)
        assertEquals(FileType.Png, q.fileType)
        assertEquals(listOf("cat"), q.requiredTags)
        assertEquals(listOf("dog"), q.excludedTags)
        assertEquals(listOf(ContentRating.Safe, ContentRating.Sketchy), q.ratings)
    }

    @Test fun `query uses the provider colour, not the requested one`() {
        val q = SearchDraft(requestedColor = 0x0A98CD, providerColor = Blue).query()
        assertEquals(Blue, q.color)
        // A provider colour outside the palette is dropped rather than sent.
        assertNull(SearchDraft(requestedColor = 0x123456, providerColor = 0x123456).query().color)
    }

    @Test fun `ratings the user cannot use are removed`() {
        val q = SearchDraft(ratings = listOf(ContentRating.Safe, ContentRating.Restricted)).query()
        assertEquals(listOf(ContentRating.Safe), q.ratings)
    }

    @Test fun `rating availability explains why a rating is locked`() {
        assertEquals(RatingAvailability.NeedsKey, ratingAvailability(true, ContentRating.Restricted, false, null))
        assertEquals(RatingAvailability.Available, ratingAvailability(true, ContentRating.Restricted, true, null))
        assertEquals(RatingAvailability.Available, ratingAvailability(false, ContentRating.Safe, false, null))
    }

    // Enablement ---------------------------------------------------------------------------------

    @Test fun `search is disabled with no words, colour or filter`() {
        assertFalse(SearchDraft.initial(caps).canSubmit(caps, safeOnly))
        assertFalse(SearchDraft(text = "   ").canSubmit(caps, safeOnly))
    }

    @Test fun `search is enabled by words, a colour or any filter`() {
        assertTrue(SearchDraft(text = "sea").canSubmit(caps, safeOnly))
        assertTrue(SearchDraft(requestedColor = Blue, providerColor = Blue).canSubmit(caps, safeOnly))
        assertTrue(SearchDraft(fileType = FileType.Png).canSubmit(caps, safeOnly))
        assertTrue(SearchDraft(orientation = OrientationFilter.Any).canSubmit(caps, safeOnly))
        assertTrue(SearchDraft(ratings = listOf(ContentRating.Sketchy)).canSubmit(caps, safeOnly))
    }

    @Test fun `default orientation and categories do not count as filters`() {
        val d = SearchDraft(categories = listOf(WallpaperCategory.Anime), sort = SortKey.Views)
        assertEquals(0, d.advancedCount(caps, safeOnly))
        assertFalse(d.canSubmit(caps, safeOnly))
    }

    @Test fun `an invalid resolution blocks search even with words`() {
        val d = SearchDraft(text = "sea", resolutionMode = ResolutionMode.AtLeast, resolutionWidth = "19x0", resolutionHeight = "")
        assertFalse(d.canSubmit(caps, safeOnly))
        assertTrue(d.copy(resolutionWidth = "1920", resolutionHeight = "1080").canSubmit(caps, safeOnly))
    }

    @Test fun `filter count only counts controls the provider offers`() {
        val d = SearchDraft(orientation = OrientationFilter.Landscape, fileType = FileType.Png, ratio = AspectRatioSpec(1, 1))
        assertEquals(3, d.advancedCount(caps, safeOnly))
        assertEquals(0, d.advancedCount(bareCaps(), safeOnly))
    }

    @Test fun `local refinement orientation is still offered`() {
        val local = caps.copy(orientation = FilterSupport.LocalRefinement)
        assertEquals(OrientationFilter.Landscape, SearchDraft(orientation = OrientationFilter.Landscape).query(local).orientation)
    }

    // Parsing and restore ---------------------------------------------------------------------------

    @Test fun `tags split on commas and a leading minus excludes`() {
        assertEquals(listOf("a", "b") to listOf("c"), parseTags(" a, b ,-c, , -,a"))
    }

    @Test fun `a browse query restores categories and sort but keeps form defaults`() {
        val d = SearchDraft.fromQuery(
            SearchQuery(categories = listOf(WallpaperCategory.Anime), sort = SortKey.Views),
            caps,
        )
        assertEquals(listOf(WallpaperCategory.Anime), d.categories)
        assertEquals(SortKey.Views, d.sort)
        assertEquals(OrientationFilter.Portrait, d.orientation)
    }

    @Test fun `a search query restores every choice`() {
        val query = SearchQuery(
            text = "sea",
            requiredTags = listOf("a"),
            excludedTags = listOf("b"),
            color = Blue,
            minResolution = Resolution(1080, 1920),
            orientation = OrientationFilter.Landscape,
            fileType = FileType.Jpeg,
            sort = SortKey.Toplist,
            timeRange = TimeRange.Week,
        )
        val d = SearchDraft.fromQuery(query, caps)
        assertEquals("sea", d.text)
        assertEquals("a, -b", d.tags)
        assertEquals(Blue, d.requestedColor)
        assertEquals(Blue, d.providerColor)
        assertEquals(ResolutionMode.AtLeast, d.resolutionMode)
        assertEquals("1080", d.resolutionWidth)
        assertEquals(SortKey.Toplist, d.sort)
        assertEquals(TimeRange.Week, d.timeRange)
        // The mapping round-trips.
        val back = d.toQuery(caps, safeOnly, Screen)
        assertEquals(query.copy(categories = caps.defaultCategories, ratings = listOf(ContentRating.Safe)), back)
    }
}
