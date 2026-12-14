package io.github.bruno0416.app.features.explore.presentation.component

import io.github.bruno0416.app.features.explore.domain.paletteIsRefinement
import io.github.bruno0416.app.features.explore.domain.ResultsFilters
import io.github.bruno0416.app.features.explore.domain.ResultsMode
import io.github.bruno0416.app.features.explore.domain.resultsFilters
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.pluralStringResource
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.shared.components.wallpaperCategoryLabelRes
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.query.minResolutionOptions
import io.github.bruno0416.app.core.query.orientationChoice
import io.github.bruno0416.app.core.query.orientationChoices
import io.github.bruno0416.app.shared.colorpicker.ColorPickerSheet
import io.github.bruno0416.app.shared.colorpicker.NearestColourResolver
import io.github.bruno0416.app.shared.components.ExpressiveDropdownChip
import io.github.bruno0416.app.shared.components.PillIcon
import io.github.bruno0416.app.shared.components.PillIconSize
import io.github.bruno0416.app.shared.components.SelectablePill

@StringRes
fun SortKey.labelRes(): Int = when (this) {
    SortKey.DateAdded -> R.string.explore_sort_date_added
    SortKey.Relevance -> R.string.explore_sort_relevance
    SortKey.Random -> R.string.explore_sort_random
    SortKey.Views -> R.string.explore_sort_views
    SortKey.Favorites -> R.string.explore_sort_favourites
    SortKey.Toplist -> R.string.explore_sort_toplist
    SortKey.HighestRated -> R.string.explore_sort_highest_rated
    SortKey.Downloads -> R.string.explore_sort_downloads
    SortKey.Oldest -> R.string.explore_sort_oldest
}

@StringRes
fun WallpaperCategory.labelRes(): Int = wallpaperCategoryLabelRes(this)

/** What the quick filter row can ask for. */
class QuickFilterActions(
    val onSort: (SortKey) -> Unit,
    val onTimeRange: (TimeRange) -> Unit,
    val onCategory: (WallpaperCategory) -> Unit,
    val onOrientation: (DefaultOrientation) -> Unit = {},
    val onMinResolution: (Resolution?) -> Unit = {},
    val onColour: (Int?) -> Unit = {},
    val colourResolver: NearestColourResolver = { null },
    val onCatalog: (Catalog) -> Unit = {},
)

/**
 * Horizontally scrolling quick filters. Every control exists only when the provider declares it:
 * sort needs more than one sort, categories more than one category, orientation, minimum size and
 * colour their capability, the catalogue chip more than one catalogue. A colour the provider only
 * applies to loaded results says so in its label.
 *
 * @param hasScreen the device screen is known, so "Fits my screen" can be offered.
 * @param filters the capability matrix entry of the query's mode (see `ResultsFilterMatrix`); a
 * control it does not allow is not shown. Null: the provider's capabilities alone.
 * @param criterion the active search criterion (an exact tag, "similar to") as the first chip.
 */
@Composable
fun QuickFilters(
    query: SearchQuery,
    capabilities: Capabilities,
    hasScreen: Boolean,
    actions: QuickFilterActions,
    modifier: Modifier = Modifier,
    providerName: String = "",
    filters: ResultsFilters? = null,
    criterion: (@Composable () -> Unit)? = null,
) {
    val groupLabel = stringResource(R.string.explore_quick_filters_cd)
    // A fresh scroll state per provider: each provider's row starts at its first chip.
    val listState = remember(providerName) { LazyListState() }
    val allowed = filters ?: resultsFilters(capabilities, ResultsMode.Browse)
    LazyRow(
        state = listState,
        modifier = modifier.semantics { contentDescription = groupLabel },
        contentPadding = PaddingValues(horizontal = Dimens.screenMargin),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        if (criterion != null) item(key = "criterion") { criterion() }
        if (allowed.sortChoice) {
            item(key = "sort") {
                val current = stringResource(query.sort.labelRes())
                val description = stringResource(R.string.explore_sort_cd, current)
                ExpressiveDropdownChip(
                    options = allowed.sorts,
                    selected = query.sort,
                    onSelect = actions.onSort,
                    label = { stringResource(it.labelRes()) },
                    leadingIcon = { AppIcons.Sort.regular },
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
        }
        // The top list period: only while the top list is the sort and the provider declares periods.
        if (query.sort == SortKey.Toplist && allowed.timeRange && capabilities.timeRanges.size > 1) {
            item(key = "period") {
                val selected = query.timeRange ?: capabilities.defaultTimeRange ?: capabilities.timeRanges.first()
                val description = stringResource(R.string.explore_period_cd, stringResource(selected.labelRes()))
                ExpressiveDropdownChip(
                    options = capabilities.timeRanges,
                    selected = selected,
                    onSelect = actions.onTimeRange,
                    label = { stringResource(it.labelRes()) },
                    modifier = Modifier.testTag(ExploreTags.PeriodChip).semantics { contentDescription = description },
                )
            }
        }
        val orientations = if (allowed.orientation || allowed.fit) orientationChoices(capabilities, hasScreen) else emptyList()
        if (orientations.isNotEmpty()) {
            item(key = "orientation") {
                val selected = query.orientationChoice()
                val description = stringResource(R.string.explore_orientation_cd, stringResource(selected.labelRes()))
                ExpressiveDropdownChip(
                    options = orientations,
                    selected = selected,
                    onSelect = actions.onOrientation,
                    label = { stringResource(it.labelRes()) },
                    leadingIcon = { it.icon() },
                    modifier = Modifier.testTag(ExploreTags.OrientationChip).semantics { contentDescription = description },
                )
            }
        }
        if (allowed.minResolution) {
            item(key = "resolution") {
                val options = remember(query.orientation) { listOf<Resolution?>(null) + minResolutionOptions(query.orientation) }
                val description = stringResource(R.string.explore_resolution_cd)
                ExpressiveDropdownChip(
                    options = options,
                    selected = query.minResolution,
                    onSelect = actions.onMinResolution,
                    label = { resolution -> resolution?.let { stringResource(R.string.explore_resolution_at_least, it.chipLabel()) } ?: stringResource(R.string.explore_resolution_any) },
                    leadingIcon = { AppIcons.Resolution.regular },
                    placeholder = stringResource(R.string.explore_resolution_placeholder),
                    modifier = Modifier.testTag(ExploreTags.ResolutionChip).semantics { contentDescription = description },
                )
            }
        }
        val colourSupport = allowed.colour
        if (query.palette.isNotEmpty()) {
            // A palette search (from Search or a wallpaper's colours) replaces the colour chip and
            // says when it only refines the loaded results.
            item(key = "palette") {
                PaletteChip(
                    colours = query.palette,
                    refinesLoaded = paletteIsRefinement(capabilities),
                    onClear = { actions.onColour(null) },
                )
            }
        } else if (colourSupport != FilterSupport.Unsupported) {
            item(key = "colour") {
                ColourChip(
                    colour = query.color,
                    refinesLoaded = colourSupport == FilterSupport.LocalRefinement,
                    resolver = actions.colourResolver,
                    onApply = { actions.onColour(it) },
                    onClear = { actions.onColour(null) },
                )
            }
        }
        if (allowed.catalog) {
            item(key = "catalog") {
                val selected = query.catalog ?: capabilities.defaultCatalog ?: capabilities.catalogs.first()
                val description = stringResource(R.string.explore_catalog_cd, stringResource(selected.labelRes()))
                ExpressiveDropdownChip(
                    options = capabilities.catalogs,
                    selected = selected,
                    onSelect = actions.onCatalog,
                    label = { stringResource(it.labelRes()) },
                    leadingIcon = { AppIcons.Grid.regular },
                    modifier = Modifier.testTag(ExploreTags.CatalogChip).semantics { contentDescription = description },
                )
            }
        }
        if (allowed.categories) {
            items(capabilities.categories, key = { it.name }) { category ->
                val selected = category in query.categories
                SelectablePill(
                    label = stringResource(category.labelRes()),
                    selected = selected,
                    onClick = { actions.onCategory(category) },
                )
            }
        }
    }
}

@StringRes
fun DefaultOrientation.labelRes(): Int = when (this) {
    DefaultOrientation.Portrait -> R.string.explore_orientation_portrait
    DefaultOrientation.Landscape -> R.string.explore_orientation_landscape
    DefaultOrientation.Square -> R.string.explore_orientation_square
    DefaultOrientation.Any -> R.string.explore_orientation_any
    DefaultOrientation.FitScreen -> R.string.explore_orientation_fit
}

private fun DefaultOrientation.icon(): ImageVector = when (this) {
    DefaultOrientation.Portrait -> AppIcons.Portrait.regular
    DefaultOrientation.Landscape -> AppIcons.Landscape.regular
    DefaultOrientation.Square -> AppIcons.Square.regular
    DefaultOrientation.Any -> AppIcons.Image.regular
    DefaultOrientation.FitScreen -> AppIcons.Fullscreen.regular
}

@StringRes
fun Catalog.labelRes(): Int = when (this) {
    Catalog.Mobile -> R.string.explore_catalog_mobile
    Catalog.Desktop -> R.string.explore_catalog_desktop
}

/** "HD", "Full HD", "2K", "4K" from the long side, else the size itself. */
private fun Resolution.chipLabel(): String = when (maxOf(width, height)) {
    1280 -> "HD"
    1920 -> "Full HD"
    2560 -> "2K"
    3840 -> "4K"
    else -> "${width}\u00D7$height"
}

/**
 * The colour filter: a chip that opens the colour picker. With a colour set it shows a swatch and
 * a clear action. When the provider only refines loaded results the label says so, so it is never
 * read as a search of the whole catalogue.
 */
@Composable
private fun ColourChip(
    colour: Int?,
    refinesLoaded: Boolean,
    resolver: NearestColourResolver,
    onApply: (Int) -> Unit,
    onClear: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(if (refinesLoaded) R.string.explore_colour_refines else R.string.explore_colour)
    val description = stringResource(
        if (refinesLoaded) R.string.explore_colour_refines_cd else R.string.explore_colour_cd,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
        SelectablePill(
            label = label,
            selected = colour != null,
            onClick = { picking = true },
            leading = {
                if (colour != null) {
                    Box(
                        modifier = Modifier
                            .size(PillIconSize)
                            .clip(CircleShape)
                            .background(Color(0xFF000000.toInt() or colour)),
                    )
                } else {
                    PillIcon(AppIcons.Colour.regular)
                }
            },
            modifier = Modifier.testTag(ExploreTags.ColourChip).semantics { contentDescription = description },
        )
        if (colour != null) {
            IconButton(onClick = onClear, modifier = Modifier.size(Dimens.touchTarget).testTag(ExploreTags.ColourClear)) {
                Icon(AppIcons.Close.regular, contentDescription = stringResource(R.string.explore_colour_clear_cd), modifier = Modifier.size(Dimens.iconSmall))
            }
        }
    }
    if (picking) {
        ColorPickerSheet(
            initial = colour,
            resolver = resolver,
            onApply = { picked ->
                picking = false
                onApply(picked)
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * The active palette search: up to five swatches, the colour count and, for providers that only
 * refine what is loaded, that scope in the label. The clear action returns to no colour filter.
 */
@Composable
private fun PaletteChip(colours: List<Int>, refinesLoaded: Boolean, onClear: () -> Unit) {
    val count = colours.size
    val label = pluralStringResource(
        if (refinesLoaded) R.plurals.explore_palette_chip_refines else R.plurals.explore_palette_chip,
        count,
        count,
    )
    val description = pluralStringResource(
        if (refinesLoaded) R.plurals.explore_palette_chip_refines_cd else R.plurals.explore_palette_chip_cd,
        count,
        count,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
        SelectablePill(
            label = label,
            selected = true,
            onClick = {},
            leading = {
                Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                    colours.take(MAX_PALETTE_COLORS).forEach { rgb ->
                        Box(
                            modifier = Modifier
                                .size(PillIconSize)
                                .clip(CircleShape)
                                .background(Color(0xFF000000.toInt() or rgb)),
                        )
                    }
                }
            },
            modifier = Modifier.testTag(ExploreTags.PaletteChip).clearAndSetSemantics { contentDescription = description },
        )
        IconButton(onClick = onClear, modifier = Modifier.size(Dimens.touchTarget).testTag(ExploreTags.PaletteClear)) {
            Icon(AppIcons.Close.regular, contentDescription = stringResource(R.string.explore_palette_clear_cd), modifier = Modifier.size(Dimens.iconSmall))
        }
    }
}

@StringRes
fun TimeRange.labelRes(): Int = when (this) {
    TimeRange.Day -> R.string.search_range_day
    TimeRange.ThreeDays -> R.string.search_range_three_days
    TimeRange.Week -> R.string.search_range_week
    TimeRange.Month -> R.string.search_range_month
    TimeRange.ThreeMonths -> R.string.search_range_three_months
    TimeRange.SixMonths -> R.string.search_range_six_months
    TimeRange.Year -> R.string.search_range_year
}
