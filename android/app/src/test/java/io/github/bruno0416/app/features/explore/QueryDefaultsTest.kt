package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitFilter
import io.github.bruno0416.app.core.query.DEFAULT_FIT_CLASS
import io.github.bruno0416.app.core.query.DEFAULT_FIT_MAX_UPSCALE_PERCENT
import io.github.bruno0416.app.core.query.fitFilterFor
import io.github.bruno0416.app.core.query.withCurrentFitPolicy
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.colourSupport
import io.github.bruno0416.app.features.explore.domain.defaultExploreQuery
import io.github.bruno0416.app.core.query.minResolutionOptions
import io.github.bruno0416.app.core.query.orientationChoice
import io.github.bruno0416.app.core.query.orientationChoices
import io.github.bruno0416.app.core.query.withOrientationChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryDefaultsTest {
    private val caps = testCapabilities()
    private val screen = ScreenSpec(1080, 2400)

    @Test
    fun portraitIsTheDefaultOrientation() {
        val query = defaultExploreQuery(caps)
        assertEquals(OrientationFilter.Portrait, query.orientation)
        assertNull(query.fit)
    }

    @Test
    fun preferenceDecidesTheFreshQuery() {
        fun query(pref: DefaultOrientation) = defaultExploreQuery(caps, QueryDefaults(pref, screen))
        assertEquals(OrientationFilter.Landscape, query(DefaultOrientation.Landscape).orientation)
        assertEquals(OrientationFilter.Square, query(DefaultOrientation.Square).orientation)
        assertEquals(OrientationFilter.Any, query(DefaultOrientation.Any).orientation)
        assertNull(query(DefaultOrientation.Any).fit)
    }

    @Test
    fun fitScreenBuildsTheFitQueryFromTheScreen() {
        val query = defaultExploreQuery(caps, QueryDefaults(DefaultOrientation.FitScreen, screen))
        assertEquals(OrientationFilter.Any, query.orientation)
        val fit = query.fit
        assertNotNull(fit)
        assertEquals(screen, fit?.screen)
        assertEquals(DEFAULT_FIT_CLASS, fit?.maxClass)
        assertEquals(FitClass.Flexible, fit?.maxClass)
        assertTrue(fit?.allowUpscaling == true)
        assertEquals(DEFAULT_FIT_MAX_UPSCALE_PERCENT, fit?.maxUpscalePercent)
        assertEquals(50, fit?.maxUpscalePercent)
    }

    @Test
    fun restoredFitQueriesMoveToTheCurrentRule() {
        // A session saved by 0.5.0 carries the old, stricter rule (25 % crop, no upscaling).
        val legacy = SearchQuery(fit = FitFilter(ScreenSpec(1080, 2400), FitClass.Compatible, allowUpscaling = false))
        val upgraded = legacy.withCurrentFitPolicy(screen)
        assertEquals(fitFilterFor(screen), upgraded.fit)
        // The current screen wins (a display size change since the session was saved).
        val bigger = ScreenSpec(1264, 2780)
        assertEquals(bigger, legacy.withCurrentFitPolicy(bigger).fit?.screen)
        // Without a known screen the saved one is kept.
        assertEquals(ScreenSpec(1080, 2400), legacy.withCurrentFitPolicy(null).fit?.screen)
        // Queries without "Fit my screen" are untouched, and a current query is returned as is.
        val plain = SearchQuery(orientation = OrientationFilter.Portrait)
        assertTrue(plain.withCurrentFitPolicy(screen) === plain)
        assertTrue(upgraded.withCurrentFitPolicy(screen) === upgraded)
    }

    @Test
    fun fitScreenFallsBackToPortraitWithoutScreenOrSupport() {
        assertEquals(OrientationFilter.Portrait, defaultExploreQuery(caps, QueryDefaults(DefaultOrientation.FitScreen, null)).orientation)
        val noFit = caps.copy(fitScreen = FilterSupport.Unsupported)
        val query = defaultExploreQuery(noFit, QueryDefaults(DefaultOrientation.FitScreen, screen))
        assertNull(query.fit)
        assertEquals(OrientationFilter.Portrait, query.orientation)
    }

    @Test
    fun noOrientationFilterWhereTheProviderCannotHonourIt() {
        val bare = caps.copy(orientation = FilterSupport.Unsupported, fitScreen = FilterSupport.Unsupported)
        val query = defaultExploreQuery(bare)
        assertEquals(OrientationFilter.Any, query.orientation)
        assertTrue(orientationChoices(bare, hasScreen = true).isEmpty())
    }

    @Test
    fun orientationChoicesFollowCapabilities() {
        val all = orientationChoices(caps, hasScreen = true)
        assertEquals(
            listOf(
                DefaultOrientation.Portrait, DefaultOrientation.Landscape, DefaultOrientation.Square,
                DefaultOrientation.Any, DefaultOrientation.FitScreen,
            ),
            all,
        )
        assertFalse(DefaultOrientation.FitScreen in orientationChoices(caps, hasScreen = false))
        val fitOnly = caps.copy(orientation = FilterSupport.Unsupported)
        assertEquals(listOf(DefaultOrientation.Any, DefaultOrientation.FitScreen), orientationChoices(fitOnly, hasScreen = true))
    }

    @Test
    fun choiceRoundTripsThroughTheQuery() {
        val base = SearchQuery()
        DefaultOrientation.entries.forEach { choice ->
            assertEquals(choice, base.withOrientationChoice(choice, caps, screen).orientationChoice())
        }
    }

    @Test
    fun minimumSizeFollowsTheOrientation() {
        val landscape = SearchQuery(minResolution = Resolution(1920, 1080), orientation = OrientationFilter.Landscape)
        assertEquals(Resolution(1080, 1920), landscape.withOrientationChoice(DefaultOrientation.Portrait, caps, screen).minResolution)
        val portrait = SearchQuery(minResolution = Resolution(1080, 1920), orientation = OrientationFilter.Portrait)
        assertEquals(Resolution(1920, 1080), portrait.withOrientationChoice(DefaultOrientation.Landscape, caps, screen).minResolution)
        assertEquals(Resolution(1080, 1920), portrait.withOrientationChoice(DefaultOrientation.Any, caps, screen).minResolution)
    }

    @Test
    fun resolutionOptionsAreOrientedLikeTheFilter() {
        assertEquals(Resolution(1920, 1080), minResolutionOptions(OrientationFilter.Landscape)[1])
        assertEquals(Resolution(1080, 1920), minResolutionOptions(OrientationFilter.Portrait)[1])
        assertEquals(4, minResolutionOptions(OrientationFilter.Any).size)
    }

    @Test
    fun colourSupportFallsBackToThePalette() {
        assertEquals(FilterSupport.Unsupported, caps.colourSupport())
        assertEquals(FilterSupport.Native, caps.copy(colorPalette = listOf(0x0099CC)).colourSupport())
        assertEquals(FilterSupport.LocalRefinement, caps.copy(colorFilter = FilterSupport.LocalRefinement).colourSupport())
    }
}
