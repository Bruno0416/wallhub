package io.github.bruno0416.app.shared.sequence

import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WallpaperSequenceTest {
    private fun summary(id: String) = WallpaperSummary(
        key = WallpaperKey("wallhaven", id),
        width = 1080,
        height = 1920,
        rating = ContentRating.Safe,
        thumbUrl = "https://example.test/t/$id.jpg",
        previewUrl = "https://example.test/p/$id.jpg",
        originalUrl = "https://example.test/o/$id.jpg",
        pageUrl = "https://example.test/w/$id",
    )

    @Test
    fun registryHandsOutUniqueIdsAndForgetsUnregisteredSequences() {
        val registry = WallpaperSequenceRegistry()
        val first = singleWallpaperSequence(summary("a"))
        val second = singleWallpaperSequence(summary("b"))

        val firstId = registry.register(first)
        val secondId = registry.register(second)

        assertNotEquals(firstId, secondId)
        assertSame(first, registry.get(firstId))
        assertSame(second, registry.get(secondId))
        registry.unregister(firstId)
        assertNull(registry.get(firstId))
        assertSame(second, registry.get(secondId))
        assertNull(registry.get("missing"))
    }

    @Test
    fun singleSequenceHoldsOneWallpaperAtTheEnd() {
        val sequence = singleWallpaperSequence(summary("a"))

        assertEquals(SequenceSnapshot(listOf(summary("a")), SequencePaging.End), sequence.snapshot.value)
        sequence.loadMore()
        sequence.retry()
        sequence.reveal(WallpaperKey("wallhaven", "a"))
        assertEquals(SequencePaging.End, sequence.snapshot.value.paging)
    }

    @Test
    fun distinctByKeyKeepsTheFirstOccurrence() {
        val items = listOf(summary("a"), summary("b"), summary("a"))
        assertEquals(listOf("a", "b"), items.distinctByKey().map { it.key.externalId })
    }
}
