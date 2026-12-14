package io.github.bruno0416.app.shared.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ComponentLogicTest {
    @Test
    fun tileAspectRatioIsClamped() {
        assertEquals(0.5625f, wallpaperTileAspectRatio(1080, 1920), 0.0001f)
        assertEquals(TILE_MIN_ASPECT_RATIO, wallpaperTileAspectRatio(1080, 5000), 0f)
        assertEquals(TILE_MAX_ASPECT_RATIO, wallpaperTileAspectRatio(5000, 1000), 0f)
        assertEquals(1f, wallpaperTileAspectRatio(1000, 1000), 0f)
    }

    @Test
    fun tileAspectRatioFallsBackWhenSizeUnknown() {
        assertEquals(0.75f, wallpaperTileAspectRatio(0, 0), 0f)
        assertEquals(0.75f, wallpaperTileAspectRatio(100, -1), 0f)
    }

    @Test
    fun badgeCapsLargeCounts() {
        assertEquals("7", formatBadgeCount(7, 99))
        assertEquals("99", formatBadgeCount(99, 99))
        assertEquals("99+", formatBadgeCount(100, 99))
    }
}
