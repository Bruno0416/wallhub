package io.github.bruno0416.app.features.details.domain

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.query.colourSupport

/**
 * Pure rules of the wallpaper palette in the detail info sheet: how many of its colours can be
 * selected for "Find similar colours" on the wallpaper's own provider.
 */

/**
 * Most colours selectable on a provider with [caps]: up to [MAX_PALETTE_COLORS] when it declares a
 * multi-colour search, one when it only has a colour filter, zero (swatches are not selectable)
 * when it has neither or is unknown yet.
 */
fun colourSelectionLimit(caps: Capabilities?): Int = when {
    caps == null -> 0
    caps.paletteSearch != FilterSupport.Unsupported -> MAX_PALETTE_COLORS
    caps.colourSupport() != FilterSupport.Unsupported -> 1
    else -> 0
}

/**
 * [selection] after a tap on [rgb]: a selected colour is removed; otherwise it is added while the
 * [limit] allows. With a limit of one the new colour replaces the previous one; at a larger limit
 * a full selection stays as it is. Order is the order of selection.
 */
fun toggleColour(selection: List<Int>, rgb: Int, limit: Int): List<Int> = when {
    rgb in selection -> selection - rgb
    limit <= 0 -> selection
    limit == 1 -> listOf(rgb)
    selection.size >= limit -> selection
    else -> selection + rgb
}
