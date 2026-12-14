package io.github.bruno0416.app.shared

import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.shared.components.HeroKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HeroKeysTest {
    private val key = WallpaperKey("wallhaven", "abc123")

    @Test
    fun sameWallpaperHasDifferentKeysPerOrigin() {
        assertNotEquals(
            HeroKeys.wallpaper(key, HeroKeys.ORIGIN_EXPLORE),
            HeroKeys.wallpaper(key, HeroKeys.ORIGIN_LIBRARY),
        )
        assertNotEquals(
            HeroKeys.wallpaper(key, HeroKeys.originOfCollection(1)),
            HeroKeys.wallpaper(key, HeroKeys.originOfCollection(2)),
        )
    }

    @Test
    fun tileAndDetailAgreeForTheSameOrigin() {
        assertEquals(HeroKeys.wallpaper(key, "explore"), HeroKeys.wallpaper(key, HeroKeys.ORIGIN_EXPLORE))
    }
}
