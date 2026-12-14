package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.ScreenSpec

/**
 * Sizes offered as shortcuts for the resolution value: this device first (when its aspect fits the
 * orientation), then common sizes. Portrait lists tall sizes, other orientations wide ones.
 */
fun resolutionPresets(screen: ScreenSpec?, orientation: OrientationFilter): List<Resolution> {
    val tall = orientation != OrientationFilter.Landscape
    val common = listOf(Resolution(1920, 1080), Resolution(2560, 1440), Resolution(3840, 2160))
        .map { if (tall) Resolution(it.height, it.width) else it }
    val device = screen?.let {
        val short = minOf(it.widthPx, it.heightPx)
        val long = maxOf(it.widthPx, it.heightPx)
        if (tall) Resolution(short, long) else Resolution(long, short)
    }
    return (listOfNotNull(device) + common).distinct()
}

/**
 * Hues of the six quick colour swatches (red, orange, yellow, green, blue, indigo). Each is
 * resolved to the nearest colour of the active provider's palette, so no swatch ever asks for a
 * colour the provider cannot filter.
 */
val QUICK_COLOUR_ANCHORS: List<Int> = listOf(0xCC0000, 0xFF9900, 0xFFFF00, 0x77CC33, 0x0099CC, 0x333399)
