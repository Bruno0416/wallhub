package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.motion.MotionTransitions
import io.github.bruno0416.motion.heroBounds

object SearchTags {
    const val Field = "search_field"
    const val Back = "search_back"
    const val Clear = "search_clear"
    const val Submit = "search_submit"
    const val SortChip = "search_sort_chip"
    const val SortSheet = "search_sort_sheet"
    const val SortDone = "search_sort_done"
    const val MoreFilters = "search_more_filters"
    const val ColourPalette = "search_colour_palette"
    const val ColourClear = "search_colour_clear"
    const val ResolutionWidth = "search_resolution_width"
    const val ResolutionHeight = "search_resolution_height"
    const val ResolutionError = "search_resolution_error"
    const val ResetFilters = "search_reset_filters"
    fun swatch(rgb: Int): String = "search_swatch_$rgb"
}

/**
 * The Search field: the destination of the Explore search bar's container transform. It is the
 * only text field of the screen (no second field cuts in); focus is requested by the caller
 * once the transition has settled.
 */
@Composable
fun SearchField(
    text: String,
    hint: String,
    onTextChange: (String) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(FieldCorner)
    val fieldDescription = stringResource(R.string.search_field_cd)
    Row(
        modifier = modifier
            .padding(horizontal = Dimens.screenMargin)
            .fillMaxWidth()
            .height(Dimens.searchBarHeight)
            .heroBounds(key = HeroKeys.searchBar, spec = MotionTransitions.searchHero(), cornerRadius = FieldCorner)
            .background(colors.surfaceContainerHigh, shape)
            .border(if (focused) 2.dp else 0.dp, if (focused) colors.primary else colors.surfaceContainerHigh, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Dimens.touchTarget).testTag(SearchTags.Back)) {
            Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back), tint = colors.onSurface)
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .testTag(SearchTags.Field)
                    .semantics { contentDescription = fieldDescription },
            )
        }
        if (text.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(Dimens.touchTarget).testTag(SearchTags.Clear)) {
                Icon(
                    AppIcons.Close.regular,
                    contentDescription = stringResource(R.string.search_clear_text_cd),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private val FieldCorner = 28.dp
