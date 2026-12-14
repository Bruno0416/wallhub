package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.query.colourSupport

/**
 * What the colour part of the Search form offers, derived only from [Capabilities].
 *
 * - [colour]: how one colour is honoured. `Native` accepts only provider palette colours (the form
 *   shows the nearest one); `LocalRefinement` refines loaded results only and accepts any colour.
 * - [palette]: how two to five colours searched together are honoured, or `Unsupported`.
 */
data class ColourControls(val colour: FilterSupport, val palette: FilterSupport) {
    /** The form shows a colour section at all. */
    val any: Boolean get() = colour != FilterSupport.Unsupported || palette != FilterSupport.Unsupported

    /** Several colours can be picked (palette search). */
    val multiColour: Boolean get() = palette != FilterSupport.Unsupported

    /** Any colour is accepted as is (no nearest provider colour is needed). */
    val acceptsAnyColour: Boolean get() = colour == FilterSupport.LocalRefinement

    /**
     * Coverage the form explains for the current selection of [count] colours: the palette's
     * support for two or more, the single colour's support otherwise.
     */
    fun scopeFor(count: Int): FilterSupport =
        if (count >= SearchDraft.MIN_PALETTE_COLORS && multiColour) palette else colour

    companion object {
        fun of(caps: Capabilities): ColourControls = ColourControls(caps.colourSupport(), caps.paletteSearch)
    }
}

/**
 * The draft with [colours] as its colour choice: none clears it, two or more become the palette
 * (capped at [MAX_PALETTE_COLORS], duplicates dropped). One colour is not handled here: it needs
 * the provider match (see `SearchViewModel.applyColour`), so it is returned unchanged.
 */
fun SearchDraft.withPalette(colours: List<Int>): SearchDraft {
    val distinct = colours.distinct().take(MAX_PALETTE_COLORS)
    return when {
        distinct.isEmpty() -> withoutColour()
        distinct.size >= SearchDraft.MIN_PALETTE_COLORS ->
            copy(palette = distinct, requestedColor = null, providerColor = null)
        else -> this
    }
}

/** The draft without any colour, palette or palette mode. */
fun SearchDraft.withoutColour(): SearchDraft =
    copy(requestedColor = null, providerColor = null, palette = emptyList(), paletteMatch = PaletteMatch.Any)

/** [selected] with [rgb] added at the end; unchanged when it is already there or the palette is full. */
fun addedColour(selected: List<Int>, rgb: Int): List<Int> =
    if (rgb in selected || selected.size >= MAX_PALETTE_COLORS) selected else selected + rgb

/** [selected] with [rgb] removed when present, else added (see [addedColour]). */
fun toggledColour(selected: List<Int>, rgb: Int): List<Int> =
    if (rgb in selected) selected - rgb else addedColour(selected, rgb)
