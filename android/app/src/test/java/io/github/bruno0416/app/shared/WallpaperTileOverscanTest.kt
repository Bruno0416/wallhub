package io.github.bruno0416.app.shared

import io.github.bruno0416.app.shared.components.tileDescriptionDetail
import io.github.bruno0416.app.shared.components.wallpaperTileAspectRatio
import io.github.bruno0416.app.shared.components.wallpaperTileOverscan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallpaperTileOverscanTest {
    @Test
    fun wallpapersInsideTheClampAreNotZoomed() {
        assertEquals(1f, wallpaperTileOverscan(1920, 1080), 0.0001f)
        assertEquals(1f, wallpaperTileOverscan(1080, 2400), 0.0001f)
        assertEquals(1f, wallpaperTileOverscan(0, 0), 0.0001f)
    }

    @Test
    fun ultraWideIsZoomedByRealOverClampedRatio() {
        assertEquals(3.56f / 1.8f, wallpaperTileOverscan(7680, 2160), 0.01f)
        assertEquals(1.8f, wallpaperTileAspectRatio(7680, 2160), 0.0001f)
    }

    @Test
    fun unknownDescriptionPartsAreOmitted() {
        assertNull(tileDescriptionDetail(null))
        assertNull(tileDescriptionDetail(""))
        assertNull(tileDescriptionDetail("  "))
        assertEquals("1920 × 1080", tileDescriptionDetail("1920 × 1080"))
    }

    @Test
    fun veryTallIsZoomedAndCapped() {
        assertEquals(0.4f / 0.25f, wallpaperTileOverscan(1000, 4000), 0.01f)
        assertEquals(4f, wallpaperTileOverscan(100, 10000), 0.0001f)
    }
}
