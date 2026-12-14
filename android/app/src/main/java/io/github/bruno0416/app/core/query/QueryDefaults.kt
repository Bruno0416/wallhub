package io.github.bruno0416.app.core.query

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitFilter
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery

/**
 * "Fit my screen" tolerance used by every fit query: at most 40 % crop (any portrait ratio from
 * 3:4 to the screen's own) and at most a 1.5× upscale. The rule and its measurements are in
 * docs/architecture/pagination.md#fit-my-screen; the engine applies it.
 */
val DEFAULT_FIT_CLASS: FitClass = FitClass.Flexible

/** Largest upscale "Fit my screen" accepts, in percent above 1:1 (1.5×). */
const val DEFAULT_FIT_MAX_UPSCALE_PERCENT: Int = 50

/** The one "Fit my screen" filter for [screen]. Every fit query is built here. */
fun fitFilterFor(screen: ScreenSpec): FitFilter =
    FitFilter(screen, DEFAULT_FIT_CLASS, allowUpscaling = true, maxUpscalePercent = DEFAULT_FIT_MAX_UPSCALE_PERCENT)

/**
 * A restored query (process death, a session saved by an earlier version, a saved search) with
 * "Fit my screen" uses the current fit rule and the current screen: the fit tolerance is the app's
 * policy, never a user choice, so an older, stricter rule is not kept alive by old data.
 */
fun SearchQuery.withCurrentFitPolicy(screen: ScreenSpec?): SearchQuery {
    val current = fit ?: return this
    val updated = fitFilterFor(screen ?: current.screen)
    return if (updated == current) this else copy(fit = updated)
}

/**
 * What a fresh query starts from: the orientation preference and the device screen (needed only
 * for [DefaultOrientation.FitScreen]).
 */
data class QueryDefaults(
    val orientation: DefaultOrientation = DefaultOrientation.Portrait,
    val screen: ScreenSpec? = null,
)

/** The orientation filter and "fit my screen" flag a [DefaultOrientation] resolves to for a provider. */
data class OrientationSettings(val orientation: OrientationFilter, val fit: Boolean)

/**
 * Resolves [this] against what the provider can honour. Controls the provider lacks resolve to no
 * filter; a fit request on a provider without fit support falls back to portrait (a phone screen).
 */
fun DefaultOrientation.resolve(caps: Capabilities, hasScreen: Boolean): OrientationSettings {
    val orientationOk = caps.orientation != FilterSupport.Unsupported
    val fitOk = caps.fitScreen != FilterSupport.Unsupported && hasScreen
    val effective = if (this == DefaultOrientation.FitScreen && !fitOk) DefaultOrientation.Portrait else this
    return when (effective) {
        DefaultOrientation.FitScreen -> OrientationSettings(OrientationFilter.Any, fit = true)
        DefaultOrientation.Any -> OrientationSettings(OrientationFilter.Any, fit = false)
        DefaultOrientation.Portrait -> OrientationSettings(if (orientationOk) OrientationFilter.Portrait else OrientationFilter.Any, false)
        DefaultOrientation.Landscape -> OrientationSettings(if (orientationOk) OrientationFilter.Landscape else OrientationFilter.Any, false)
        DefaultOrientation.Square -> OrientationSettings(if (orientationOk) OrientationFilter.Square else OrientationFilter.Any, false)
    }
}

/** The orientation options the quick filter offers: only what the provider declares. */
fun orientationChoices(caps: Capabilities, hasScreen: Boolean): List<DefaultOrientation> {
    val orientationOk = caps.orientation != FilterSupport.Unsupported
    val fitOk = caps.fitScreen != FilterSupport.Unsupported && hasScreen
    if (!orientationOk && !fitOk) return emptyList()
    return buildList {
        if (orientationOk) {
            add(DefaultOrientation.Portrait)
            add(DefaultOrientation.Landscape)
            add(DefaultOrientation.Square)
        }
        add(DefaultOrientation.Any)
        if (fitOk) add(DefaultOrientation.FitScreen)
    }
}

/** The choice the query currently expresses (shown by the orientation chip). */
fun SearchQuery.orientationChoice(): DefaultOrientation = when {
    fit != null -> DefaultOrientation.FitScreen
    orientation == OrientationFilter.Portrait -> DefaultOrientation.Portrait
    orientation == OrientationFilter.Landscape -> DefaultOrientation.Landscape
    orientation == OrientationFilter.Square -> DefaultOrientation.Square
    else -> DefaultOrientation.Any
}

/**
 * Applies an orientation choice. The minimum resolution follows the orientation (a portrait
 * wallpaper is "at least 1080x1920"), so it is turned to match.
 */
fun SearchQuery.withOrientationChoice(choice: DefaultOrientation, caps: Capabilities, screen: ScreenSpec?): SearchQuery {
    val settings = choice.resolve(caps, screen != null)
    val fitFilter = if (settings.fit && screen != null) fitFilterFor(screen) else null
    return copy(
        orientation = settings.orientation,
        fit = fitFilter,
        minResolution = minResolution?.reorientedFor(settings.orientation),
    )
}

/** Portrait wants the short side first, landscape the long side first; other orientations keep it. */
fun Resolution.reorientedFor(orientation: OrientationFilter): Resolution {
    val short = minOf(width, height)
    val long = maxOf(width, height)
    return when (orientation) {
        OrientationFilter.Portrait -> Resolution(short, long)
        OrientationFilter.Landscape -> Resolution(long, short)
        else -> this
    }
}

private val RESOLUTION_STEPS: List<Resolution> = listOf(
    Resolution(1280, 720),
    Resolution(1920, 1080),
    Resolution(2560, 1440),
    Resolution(3840, 2160),
)

/** Minimum-size options of the quick filter, oriented like the current orientation filter. */
fun minResolutionOptions(orientation: OrientationFilter): List<Resolution> =
    RESOLUTION_STEPS.map { it.reorientedFor(orientation) }

fun SearchQuery.withMinResolution(resolution: Resolution?): SearchQuery = copy(minResolution = resolution)

/**
 * Sets (or clears) the single colour filter. A single colour and a palette are exclusive in the
 * engine, so any palette is dropped: choosing or clearing a colour replaces the palette search.
 */
fun SearchQuery.withColour(rgb: Int?): SearchQuery =
    copy(color = rgb, palette = emptyList(), paletteMatch = io.github.bruno0416.app.core.model.PaletteMatch.Any)

fun SearchQuery.withCatalog(catalog: io.github.bruno0416.app.core.model.Catalog?): SearchQuery = copy(catalog = catalog)

/**
 * How the colour filter is honoured. Providers that only declare a palette count as native (the
 * palette is the native filter); [FilterSupport.LocalRefinement] means only loaded results are refined.
 */
fun Capabilities.colourSupport(): FilterSupport = when {
    colorFilter != FilterSupport.Unsupported -> colorFilter
    colorPalette.isNotEmpty() -> FilterSupport.Native
    else -> FilterSupport.Unsupported
}
