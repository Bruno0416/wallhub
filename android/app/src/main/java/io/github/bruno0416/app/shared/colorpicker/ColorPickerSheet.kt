package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.SheetHeader
import kotlinx.coroutines.launch

/**
 * Modal bottom sheet to pick a search colour without knowing HEX codes.
 *
 * @param initial colour the sheet opens with (`0xRRGGBB`), or null for "no colour".
 * @param resolver nearest provider colour for a picked colour (engine-backed, local, debounced here).
 * @param onApply receives the chosen `0xRRGGBB` colour.
 * @param onDismiss called after Cancel or when the sheet is dismissed; never changes the colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerSheet(
    initial: Int?,
    resolver: NearestColourResolver,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
    ) {
        ColorPickerContent(
            initial = initial,
            resolver = resolver,
            onApply = { colour -> scope.launch { sheetState.hide() }.invokeOnCompletion { onApply(colour) } },
            onCancel = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
        )
    }
}

/** Sheet body, separate from the window so it can be tested and previewed on its own. */
@Composable
internal fun ColorPickerContent(
    initial: Int?,
    resolver: NearestColourResolver,
    onApply: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    state: ColorWheelState = rememberColorWheelState(initial),
) {
    LaunchedEffect(state, resolver) { state.trackNearest(resolver) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        SheetHeader(title = stringResource(R.string.colors_title))
        Column(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.colors_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = state::reset,
                    enabled = state.isModified,
                    modifier = Modifier
                        .heightIn(min = Dimens.touchTarget)
                        .testTag(ColorPickerTags.Reset),
                ) { Text(stringResource(R.string.colors_reset)) }
            }
            ColorWheel(state, Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.colors_brightness),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BrightnessSlider(state)
            ColourPreviewRow(
                yours = if (state.hasSelection) state.rgb else null,
                searchUses = state.nearest,
            )
            HexRow(state)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.space4, bottom = Dimens.space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                FilledTonalButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.buttonHeight)
                        .testTag(ColorPickerTags.Cancel),
                ) { Text(stringResource(R.string.colors_cancel)) }
                Button(
                    onClick = { onApply(state.rgb) },
                    enabled = state.hasSelection,
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = Dimens.buttonHeight)
                        .testTag(ColorPickerTags.Apply),
                ) { Text(stringResource(R.string.colors_apply)) }
            }
        }
    }
}
