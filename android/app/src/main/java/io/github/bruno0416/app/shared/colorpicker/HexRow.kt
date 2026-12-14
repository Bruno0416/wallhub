package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.bruno0416.app.app.theme.TextFieldShape
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens

/**
 * Secondary "advanced" HEX row. Tapping edits the value; a valid entry drives the wheel live, an
 * invalid one shows an error and leaves the colour untouched. Wheel changes rewrite the text.
 */
@Composable
internal fun HexRow(state: ColorWheelState, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val parsed = ColorMath.parseHex(draft)
    val invalid = editing && draft.isNotBlank() && parsed == null
    val focus = remember { FocusRequester() }
    val current = if (state.hasSelection) ColorMath.formatHex(state.rgb) else stringResource(R.string.colors_no_value)

    // The wheel changed while editing: mirror it, unless the text already means this colour.
    LaunchedEffect(state.rgb, state.hasSelection) {
        if (editing && state.hasSelection && ColorMath.parseHex(draft) != state.rgb) draft = ColorMath.formatHex(state.rgb)
    }
    LaunchedEffect(editing) { if (editing) focus.requestFocus() }

    if (!editing) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag(ColorPickerTags.HexRow),
            shape = TextFieldShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            onClick = {
                draft = if (state.hasSelection) ColorMath.formatHex(state.rgb) else ""
                editing = true
            },
        ) {
            val editLabel = stringResource(R.string.colors_hex_label)
            Row(
                Modifier
                    .heightIn(min = Dimens.touchTarget)
                    .padding(horizontal = Dimens.space16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(editLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(current, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    } else {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it.take(MAX_INPUT)
                ColorMath.parseHex(draft)?.let(state::updateRgb)
            },
            modifier = modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .testTag(ColorPickerTags.HexField),
            label = { Text(stringResource(R.string.colors_hex_label)) },
            singleLine = true,
            isError = invalid,
            supportingText = if (invalid) {
                { Text(stringResource(R.string.colors_hex_error)) }
            } else null,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onDone = { if (!invalid) editing = false },
            ),
            shape = TextFieldShape,
        )
    }
}

private const val MAX_INPUT = 7
