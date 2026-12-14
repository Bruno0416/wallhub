package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import io.github.bruno0416.app.features.explore.domain.SearchSummary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.motion.MotionTransitions
import io.github.bruno0416.motion.heroBounds
import kotlin.math.roundToInt

/**
 * Header of Explore: top bar (menu, provider title), pinned search surface, quick filters. The top
 * bar and the chips collapse with [collapsedFraction]; the search surface and the status bar area
 * stay. The header paints an opaque background over the grid scrolling under it.
 */
@Composable
fun ExploreHeader(
    title: String,
    searchHint: String,
    collapsedFraction: Float,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    search: SearchSummary = SearchSummary("", null, false),
    onClearSearch: () -> Unit = {},
    chips: @Composable () -> Unit,
) {
    ExploreHeaderLayout(title, searchHint, collapsedFraction, onOpenDrawer, onOpenSearch, modifier, search, onClearSearch, chips)
}

@Composable
private fun ExploreHeaderLayout(
    title: String,
    searchHint: String,
    collapsedFraction: Float,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier,
    search: SearchSummary,
    onClearSearch: () -> Unit,
    chips: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Box(Modifier.collapsing(1f - collapsedFraction, slide = true)) {
            ExploreTopBar(title = title, onOpenDrawer = onOpenDrawer)
        }
        Spacer(Modifier.height(ExploreHeaderMetrics.gapAboveSearch))
        ExploreSearchSurface(hint = searchHint, onClick = onOpenSearch, search = search, onClear = onClearSearch)
        Box(
            Modifier
                .fillMaxWidth()
                .heightLerp(
                    ExploreHeaderMetrics.collapsedChipsArea,
                    ExploreHeaderMetrics.chipsArea,
                    1f - collapsedFraction,
                )
                .clipToBounds()
                .graphicsLayer { alpha = 1f - collapsedFraction },
            contentAlignment = Alignment.CenterStart,
        ) {
            chips()
        }
    }
}

@Composable
private fun ExploreTopBar(title: String, onOpenDrawer: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ExploreHeaderMetrics.topBar)
            .padding(start = Dimens.space4, end = Dimens.space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onOpenDrawer) {
            Icon(AppIcons.Menu.regular, contentDescription = stringResource(R.string.explore_menu_cd))
        }
        Spacer(Modifier.size(Dimens.space4))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Pinned 56 dp search surface: opens the Search screen (container transform source). */
@Composable
fun ExploreSearchSurface(
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    search: SearchSummary = SearchSummary("", null, false),
    onClear: () -> Unit = {},
) {
    val filtersLabel = stringResource(R.string.explore_search_filters_cd)
    Surface(
        onClick = onClick,
        shape = FullShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .padding(horizontal = Dimens.screenMargin)
            .fillMaxWidth()
            .height(Dimens.searchBarHeight)
            .heroBounds(
                key = HeroKeys.searchBar,
                spec = MotionTransitions.searchHero(),
                cornerRadius = SearchCorner,
            )
            .semantics { role = Role.Button },
    ) {
        Row(
            modifier = Modifier.padding(start = Dimens.space16, end = Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                AppIcons.Search.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.icon),
            )
            Spacer(Modifier.size(Dimens.space12))
            val colour = search.colour
            if (search.isActive) {
                // Terms, else the colour as a swatch plus hex, else a generic "filters applied".
                if (search.text.isEmpty() && colour != null) {
                    ColourSwatch(colour)
                    Spacer(Modifier.size(Dimens.space8))
                }
                Text(
                    text = when {
                        search.text.isNotEmpty() -> search.text
                        colour != null -> formatHex(colour)
                        else -> stringResource(R.string.explore_search_filters_applied)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (search.text.isNotEmpty() && colour != null) {
                    ColourSwatch(colour)
                    Spacer(Modifier.size(Dimens.space4))
                }
                val clearLabel = stringResource(R.string.explore_search_clear_cd)
                IconButton(onClick = onClear, modifier = Modifier.testTag(ExploreTags.ClearSearch)) {
                    Icon(
                        AppIcons.Close.regular,
                        contentDescription = clearLabel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            IconButton(onClick = onClick) {
                Icon(
                    AppIcons.Filters.regular,
                    contentDescription = filtersLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val SearchCorner: Dp = 28.dp

/** Test tags of the Explore header. */
object ExploreTags {
    const val ClearSearch = "explore-clear-search"
    const val PeriodChip = "explore-period-chip"
    const val OrientationChip = "explore-orientation-chip"
    const val ResolutionChip = "explore-resolution-chip"
    const val ColourChip = "explore-colour-chip"
    const val ColourClear = "explore-colour-clear"
    const val CatalogChip = "explore-catalog-chip"
    const val WidenOrientation = "explore-widen-orientation"
    const val PaletteChip = "explore-palette-chip"
    const val PaletteClear = "explore-palette-clear"
}

private val SwatchSize = 20.dp

@Composable
private fun ColourSwatch(rgb: Int) {
    Box(Modifier.size(SwatchSize).background(Color(0xFF000000.toInt() or rgb), CircleShape))
}

/** `#RRGGBB` of a palette colour. */
fun formatHex(rgb: Int): String = "#%06X".format(rgb and 0xFFFFFF)

/**
 * Layout height interpolated between [collapsed] and [expanded]. The content is always measured at
 * exactly [expanded] (so its own alignment centres the chips in the full slot) and placed at the top.
 */
private fun Modifier.heightLerp(collapsed: Dp, expanded: Dp, fraction: Float): Modifier =
    layout { measurable, constraints ->
        val expandedPx = expanded.roundToPx()
        val placeable = measurable.measure(constraints.copy(minHeight = expandedPx, maxHeight = expandedPx))
        val height = (collapsed.toPx() + (expanded.toPx() - collapsed.toPx()) * fraction).roundToInt()
        layout(placeable.width, height) { placeable.placeRelative(0, 0) }
    }

/** Shrinks the height with [fraction] (1 = full); with [slide] the content moves up with it. */
private fun Modifier.collapsing(fraction: Float, slide: Boolean): Modifier =
    clipToBounds().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val height = (placeable.height * fraction).roundToInt()
        layout(placeable.width, height) {
            placeable.placeRelative(0, if (slide) height - placeable.height else 0)
        }
    }
