package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.features.search.domain.ColourControls
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.SearchDraftStore
import io.github.bruno0416.app.features.search.domain.addedColour
import io.github.bruno0416.app.features.search.domain.canSubmit
import io.github.bruno0416.app.features.search.domain.fromQuery
import io.github.bruno0416.app.features.search.domain.toQuery
import io.github.bruno0416.app.features.search.domain.toggledColour
import io.github.bruno0416.app.features.search.domain.withPalette
import io.github.bruno0416.app.features.search.domain.withoutColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colour and palette mapping (v0.3.0), always gated by the provider's capabilities. */
class SearchPaletteMapperTest {
    private val available = setOf(ContentRating.Safe)

    private fun SearchDraft.query(caps: Capabilities) = toQuery(caps, available, Screen)

    // Colour vs palette ---------------------------------------------------------------------------

    @Test fun `two or more colours become a palette and the single colour stays null`() {
        val q = SearchDraft(palette = listOf(Red, Blue), paletteMatch = PaletteMatch.All).query(refinementCaps())
        assertEquals(listOf(Red, Blue), q.palette)
        assertEquals(PaletteMatch.All, q.paletteMatch)
        assertNull(q.color)
    }

    @Test fun `one colour goes to color, never to palette`() {
        val q = SearchDraft(requestedColor = 0x123456, providerColor = 0x123456).query(refinementCaps())
        assertEquals(0x123456, q.color)
        assertTrue(q.palette.isEmpty())
        assertEquals(PaletteMatch.Any, q.paletteMatch)
    }

    @Test fun `a refining colour filter accepts any colour as requested`() {
        val q = SearchDraft(requestedColor = 0x123456, providerColor = null).query(refinementCaps())
        assertEquals(0x123456, q.color)
    }

    @Test fun `a native colour filter uses only the provider palette match`() {
        assertEquals(Blue, SearchDraft(requestedColor = 0x123456, providerColor = Blue).query(fullCaps()).color)
        assertNull(SearchDraft(requestedColor = 0x123456, providerColor = 0x123456).query(fullCaps()).color)
    }

    @Test fun `a palette is dropped for a provider without palette search`() {
        val q = SearchDraft(palette = listOf(Red, Blue), paletteMatch = PaletteMatch.All).query(fullCaps())
        assertTrue(q.palette.isEmpty())
        assertNull(q.color)
        assertEquals(PaletteMatch.Any, q.paletteMatch)
    }

    @Test fun `a palette is capped at five distinct colours`() {
        val q = SearchDraft(palette = listOf(1, 2, 2, 3, 4, 5, 6)).query(paletteRefinementCaps())
        assertEquals(listOf(1, 2, 3, 4, 5), q.palette)
    }

    @Test fun `palette refinement providers still send one colour as a native colour`() {
        val caps = paletteRefinementCaps()
        assertEquals(Red, SearchDraft(requestedColor = 0xCC0011, providerColor = Red).query(caps).color)
        assertEquals(listOf(0xCC0011, 0x0011CC), SearchDraft(palette = listOf(0xCC0011, 0x0011CC)).query(caps).palette)
    }

    @Test fun `a palette alone enables search`() {
        val caps = refinementCaps()
        val base = SearchDraft.initial(caps)
        assertFalse(base.canSubmit(caps, available))
        assertTrue(base.copy(palette = listOf(Red, Blue)).canSubmit(caps, available))
    }

    // Restore from Explore -----------------------------------------------------------------------------

    @Test fun `a query with a palette is restored into the draft`() {
        val query = SearchQuery(palette = listOf(Red, Blue), paletteMatch = PaletteMatch.All)
        val draft = SearchDraft.fromQuery(query, refinementCaps())
        assertEquals(listOf(Red, Blue), draft.palette)
        assertEquals(PaletteMatch.All, draft.paletteMatch)
        assertNull(draft.requestedColor)
        assertEquals(query.palette, draft.query(refinementCaps()).palette)
    }

    // Colour list rules ----------------------------------------------------------------------------------

    @Test fun `colour selection helpers keep the palette invariant`() {
        assertEquals(listOf(Red, Blue), toggledColour(listOf(Red), Blue))
        assertEquals(listOf(Red), toggledColour(listOf(Red, Blue), Blue))
        assertEquals(listOf(1, 2, 3, 4, 5), addedColour(listOf(1, 2, 3, 4, 5), 6))
        assertEquals(listOf(Red), addedColour(listOf(Red), Red))

        val palette = SearchDraft(requestedColor = Red, providerColor = Red).withPalette(listOf(Red, Blue))
        assertEquals(listOf(Red, Blue), palette.palette)
        assertNull(palette.requestedColor)
        assertEquals(listOf(Red, Blue), palette.selectedColours)

        val cleared = palette.copy(paletteMatch = PaletteMatch.All).withoutColour()
        assertTrue(cleared.selectedColours.isEmpty())
        assertEquals(PaletteMatch.Any, cleared.paletteMatch)
        assertFalse(cleared.hasColour)
    }

    @Test fun `colour controls follow the declared support`() {
        val refining = ColourControls.of(refinementCaps())
        assertTrue(refining.any && refining.multiColour && refining.acceptsAnyColour)
        assertEquals(FilterSupport.LocalRefinement, refining.scopeFor(1))

        val wallhaven = ColourControls.of(paletteRefinementCaps())
        assertEquals(FilterSupport.Native, wallhaven.scopeFor(1))
        assertEquals(FilterSupport.LocalRefinement, wallhaven.scopeFor(2))
        assertFalse(wallhaven.acceptsAnyColour)

        assertFalse(ColourControls.of(bareCaps()).any)
    }

    // Drafts per provider ----------------------------------------------------------------------------------

    @Test fun `drafts are kept per provider`() {
        val store = SearchDraftStore()
        store.save("wallhaven", SearchDraft(text = "sea"))
        store.save("alpha-coders", SearchDraft(palette = listOf(Red, Blue)))
        assertEquals("sea", store.draftFor("wallhaven")?.text)
        assertEquals(listOf(Red, Blue), store.draftFor("alpha-coders")?.palette)
        assertEquals(listOf(Red, Blue), store.draftFor(null)?.palette)
        store.clear("alpha-coders")
        assertNull(store.draftFor("alpha-coders"))
        assertEquals("sea", store.draftFor("wallhaven")?.text)
    }
}
