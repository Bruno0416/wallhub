package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.features.search.domain.AdvancedControls
import io.github.bruno0416.app.features.search.domain.ResolutionMode
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.effectiveRatings
import io.github.bruno0416.app.features.search.domain.parseTags
import io.github.bruno0416.app.features.search.presentation.state.SearchUiState
import androidx.compose.ui.graphics.graphicsLayer
import io.github.bruno0416.motion.ExpandCollapse
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.animateDisclosureRotation

/** What the card's expanded body can do. */
class MoreFiltersActions(
    val onOrientation: (io.github.bruno0416.app.core.model.OrientationFilter) -> Unit,
    val onFit: (Boolean) -> Unit,
    val onResolutionMode: (ResolutionMode) -> Unit,
    val onWidth: (String) -> Unit,
    val onHeight: (String) -> Unit,
    val onPreset: (io.github.bruno0416.app.core.model.Resolution) -> Unit,
    val onRatio: (io.github.bruno0416.app.core.model.AspectRatioSpec?) -> Unit,
    val onTags: (String) -> Unit,
    val onToggleRating: (ContentRating) -> Unit,
    val onFileType: (io.github.bruno0416.app.core.model.FileType?) -> Unit,
    val onReset: () -> Unit,
    val onOpenProviderSettings: () -> Unit,
)

/**
 * Expandable card of the advanced filters. The header shows a summary of the active choices and
 * a count of those that differ from the defaults; every control inside exists only when the
 * provider declares the capability.
 */
@Composable
fun MoreFiltersCard(
    state: SearchUiState,
    controls: AdvancedControls,
    actions: MoreFiltersActions,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.search_more_filters)
    val count = state.advancedCount
    val countDescription = stringResource(R.string.search_more_filters_count_cd, count)
    val toggleDescription = stringResource(
        if (expanded) R.string.search_more_filters_collapse_cd else R.string.search_more_filters_expand_cd,
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHigh,
        modifier = modifier.padding(horizontal = Dimens.screenMargin).fillMaxWidth().testTag(SearchTags.MoreFilters),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.listItemMinHeight)
                    .clickable(role = Role.Button, onClickLabel = toggleDescription) { expanded = !expanded }
                    .semantics {
                        val panel = if (expanded) "expanded" else "collapsed"
                        stateDescription = if (count > 0) "$panel, $countDescription" else panel
                    }
                    .padding(horizontal = Dimens.space16, vertical = Dimens.space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.space40)
                        .background(colors.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Filter.regular,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(Dimens.icon),
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = Dimens.space16)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Text(
                        text = summary(state.draft, state, controls),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // The same disclosure chevron as the other expandable controls: it turns with the
                // library's disclosure springs, read in the layer so a frame never recomposes.
                val chevronTurn = animateDisclosureRotation(expanded)
                Icon(
                    AppIcons.ChevronDown.regular,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = Dimens.space12)
                        .graphicsLayer { rotationZ = chevronTurn.value },
                )
            }
            // The body grows with the Spatial motion role; its content fades without overshoot.
            ExpandCollapse(visible = expanded, role = MotionRole.Spatial) {
                FiltersBody(state, controls, actions)
            }
        }
    }
}

@Composable
private fun FiltersBody(state: SearchUiState, controls: AdvancedControls, actions: MoreFiltersActions) {
    val draft = state.draft
    val caps = state.capabilities ?: return
    Column(
        modifier = Modifier.padding(start = Dimens.space8, end = Dimens.space8, bottom = Dimens.space8),
        verticalArrangement = Arrangement.spacedBy(CardInnerGap),
    ) {
        if (controls.orientation || controls.fit) {
            OrientationGroup(
                selected = draft.orientation,
                showOrientation = controls.orientation,
                isLocal = controls.orientationIsLocal,
                fitVisible = controls.fit,
                fitChecked = draft.fitMyScreen,
                fitIsLocal = controls.fitIsLocal,
                onSelect = actions.onOrientation,
                onFitChange = actions.onFit,
            )
        }
        if (controls.resolution) {
            ResolutionGroup(
                draft = draft,
                presets = state.resolutionPresets,
                exactAvailable = controls.exactResolution,
                onMode = actions.onResolutionMode,
                onWidth = actions.onWidth,
                onHeight = actions.onHeight,
                onPreset = actions.onPreset,
            )
        }
        if (controls.ratios) RatioGroup(selected = draft.ratio, onSelect = actions.onRatio)
        if (controls.tags) TagsGroup(tags = draft.tags, onChange = actions.onTags)
        if (controls.ratings) {
            ContentGroup(
                offered = caps.ratings.map { it.rating },
                selected = draft.ratings,
                availability = state.ratingAvailability,
                onToggle = actions.onToggleRating,
                onOpenProviderSettings = actions.onOpenProviderSettings,
            )
        }
        if (controls.fileTypes.isNotEmpty()) {
            FileTypeGroup(available = controls.fileTypes, selected = draft.fileType, onSelect = actions.onFileType)
        }
        ResetFiltersButton(enabled = state.advancedCount > 0, onClick = actions.onReset)
    }
}

/** "Portrait · Safe · Any size": the choices that shape the search, in a fixed order. */
@Composable
private fun summary(draft: SearchDraft, state: SearchUiState, controls: AdvancedControls): String {
    val caps = state.capabilities ?: return ""
    val ratingLabels = caps.ratings.associate { it.rating to stringResource(it.rating.labelRes()) }
    val parts = buildList {
        if (controls.orientation) add(stringResource(draft.orientation.labelRes()))
        if (controls.fit && draft.fitMyScreen) add(stringResource(R.string.search_summary_fit))
        if (controls.ratings) {
            add(draft.effectiveRatings(caps, state.availableRatings).joinToString(", ") { ratingLabels[it].orEmpty() })
        }
        if (controls.resolution) {
            val size = draft.resolution()
            add(
                when {
                    size == null || draft.resolutionMode == ResolutionMode.Any -> stringResource(R.string.search_resolution_any)
                    draft.resolutionMode == ResolutionMode.AtLeast ->
                        stringResource(R.string.search_summary_resolution_at_least, "${size.width}×${size.height}")
                    else -> stringResource(R.string.search_summary_resolution_exactly, "${size.width}×${size.height}")
                },
            )
        }
        if (controls.ratios) draft.ratio?.let { add("${it.width}:${it.height}") }
        draft.fileType?.takeIf { it in controls.fileTypes }?.let { add(stringResource(it.labelRes())) }
        if (controls.tags && parseTags(draft.tags).let { it.first.isNotEmpty() || it.second.isNotEmpty() }) {
            add(stringResource(R.string.search_summary_tags))
        }
    }
    return parts.filter { it.isNotEmpty() }.joinToString(stringResource(R.string.search_summary_separator))
}
