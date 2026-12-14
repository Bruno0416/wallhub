package io.github.bruno0416.app.features.details.presentation.widgets

import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PagerRulesTest {

    private fun summary(id: String, provider: String = "wallhaven") = WallpaperSummary(
        key = WallpaperKey(provider, id),
        width = 1080,
        height = 1920,
        rating = ContentRating.Safe,
        thumbUrl = "t",
        previewUrl = "p",
        originalUrl = "o",
        pageUrl = "u",
    )

    @Test fun asksForMoreOnlyNearTheEndAndWhenIdle() {
        assertFalse(PagerRules.shouldLoadMore(page = 0, itemCount = 24, idle = true))
        assertFalse(PagerRules.shouldLoadMore(page = 19, itemCount = 24, idle = true))
        assertTrue(PagerRules.shouldLoadMore(page = 20, itemCount = 24, idle = true))
        assertTrue(PagerRules.shouldLoadMore(page = 23, itemCount = 24, idle = true))
        assertFalse(PagerRules.shouldLoadMore(page = 23, itemCount = 24, idle = false))
        assertFalse(PagerRules.shouldLoadMore(page = 0, itemCount = 0, idle = true))
    }

    @Test fun findsTheCurrentWallpaperByKeyNotByIndex() {
        val items = listOf(summary("a"), summary("b"), summary("c"))
        assertEquals(1, PagerRules.indexOf(items, WallpaperKey("wallhaven", "b"), fallback = 0))
        // Appended pages never move the current one.
        val grown = items + summary("d")
        assertEquals(1, PagerRules.indexOf(grown, WallpaperKey("wallhaven", "b"), fallback = 0))
    }

    @Test fun missingKeyFallsBackInsideTheList() {
        val items = listOf(summary("a"), summary("b"))
        assertEquals(1, PagerRules.indexOf(items, WallpaperKey("wallhaven", "zz"), fallback = 7))
        assertEquals(0, PagerRules.indexOf(emptyList(), WallpaperKey("wallhaven", "zz"), fallback = 3))
    }

    @Test fun pageKeysIncludeTheProvider() {
        assertNotEquals(PagerRules.pageKey(summary("1", "wallhaven")), PagerRules.pageKey(summary("1", "alpha-coders")))
    }
}
