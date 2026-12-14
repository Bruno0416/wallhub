package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.features.search.domain.TagSuggestionCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TagSuggestionCacheTest {
    private val forest = listOf(TagSuggestion("1", "forest", 10))

    @Test fun anAnsweredTermIsFoundTrimmedAndCaseInsensitive() {
        val cache = TagSuggestionCache()
        cache.put("alpha-coders", " Fo ", Catalog.Mobile, forest)
        assertEquals(forest, cache.get("alpha-coders", "fo", Catalog.Mobile))
        assertEquals(forest, cache.get("alpha-coders", "FO ", Catalog.Mobile))
    }

    @Test fun termsAreKeptPerProviderAndPerCatalogue() {
        val cache = TagSuggestionCache()
        cache.put("alpha-coders", "fo", Catalog.Mobile, forest)
        assertNull(cache.get("alpha-coders", "fo", Catalog.Desktop))
        assertNull(cache.get("wallhaven", "fo", Catalog.Mobile))
    }

    @Test fun theLeastRecentlyUsedTermIsEvictedBeyondTheBound() {
        val cache = TagSuggestionCache(perProvider = 3)
        cache.put("p", "aa", null, forest)
        cache.put("p", "bb", null, forest)
        cache.put("p", "cc", null, forest)
        // Reading "aa" makes "bb" the least recently used.
        assertNotNull(cache.get("p", "aa", null))
        cache.put("p", "dd", null, forest)
        assertEquals(3, cache.size("p"))
        assertNull(cache.get("p", "bb", null))
        assertNotNull(cache.get("p", "aa", null))
        assertNotNull(cache.get("p", "dd", null))
    }

    @Test fun theBoundIsPerProvider() {
        val cache = TagSuggestionCache(perProvider = 1)
        cache.put("a", "aa", null, forest)
        cache.put("b", "aa", null, forest)
        assertEquals(1, cache.size("a"))
        assertEquals(1, cache.size("b"))
    }

    @Test fun theDefaultBoundIs32TermsPerProvider() {
        val cache = TagSuggestionCache()
        repeat(40) { cache.put("p", "term$it", null, emptyList()) }
        assertEquals(TagSuggestionCache.DEFAULT_TERMS_PER_PROVIDER, cache.size("p"))
        assertEquals(32, TagSuggestionCache.DEFAULT_TERMS_PER_PROVIDER)
    }
}
