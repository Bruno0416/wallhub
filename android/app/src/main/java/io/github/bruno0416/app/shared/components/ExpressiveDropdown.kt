package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.ThemeMode
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.animateDisclosureRotation
import io.github.bruno0416.motion.animateShape

/** Disabled content opacity (Material 3). */
private const val DisabledAlpha = 0.38f

/** Closed dropdown chip: a full pill like every chip of its row. */
private val ChipClosedRadius = Dimens.chipHeight / 2
private val ChipOpenRadius = Radii.sm

/**
 * Single-choice dropdown field. Generic and product-agnostic: it knows only options, a label
 * function and an optional icon per option.
 *
 * The anchor is a Material 3 [ExposedDropdownMenuBox] (tap and keyboard toggling, role and
 * expanded / collapsed state for TalkBack, focus kept on the field); the menu is the app's
 * [ExpressiveMenu] (placement, insets, Back / outside-tap / Escape dismissal, keyboard navigation and
 * the internal scroll of long lists). The field corner radius morphs when the menu opens and the
 * chevron turns with the disclosure spring of the motion library (instant under reduced motion). The
 * selected option is tonal, fully rounded and shows a check.
 *
 * @param label text of an option; also the text of the closed field.
 * @param fieldLabel optional floating label of the field.
 * @param placeholder shown while nothing is selected.
 * @param leadingIcon icon of an option, shown in its row and in the closed field.
 */
@Composable
fun <T> ExpressiveDropdown(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    fieldLabel: String? = null,
    leadingIcon: ((T) -> ImageVector)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    placeholder: String? = null,
    supportingText: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val open = expanded && enabled
    val colors = MaterialTheme.colorScheme
    val fieldShape = animateShape(if (open) Radii.sm else Radii.lg, MotionPreset.Smooth)
    val chevronTurn by animateDisclosureRotation(open)
    val selectedText = selected?.let { label(it) }.orEmpty()
    val hint = placeholder ?: stringResource(R.string.component_dropdown_placeholder)

    val labelSlot: (@Composable () -> Unit)? = fieldLabel?.let { text -> { Text(text) } }
    val supportingSlot: (@Composable () -> Unit)? = supportingText?.let { text -> { Text(text) } }
    val leadingSlot: (@Composable () -> Unit)? =
        if (selected != null && leadingIcon != null) {
            { Icon(leadingIcon(selected), contentDescription = null, modifier = Modifier.size(Dimens.icon)) }
        } else {
            null
        }

    ExposedDropdownMenuBox(
        expanded = open,
        onExpandedChange = { expanded = it && enabled },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            isError = isError,
            singleLine = true,
            label = labelSlot,
            placeholder = { Text(hint) },
            leadingIcon = leadingSlot,
            trailingIcon = {
                Icon(
                    AppIcons.ChevronDown.regular,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.icon).rotate(chevronTurn),
                )
            },
            supportingText = supportingSlot,
            shape = fieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = colors.outlineVariant,
                focusedBorderColor = colors.primary,
            ),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
                .fillMaxWidth(),
        )
        DropdownOptions(
            expanded = open,
            onDismiss = { expanded = false },
            matchAnchorWidth = true,
            options = options,
            selected = selected,
            onSelect = { option ->
                expanded = false
                onSelect(option)
            },
            label = label,
            leadingIcon = leadingIcon,
        )
    }
}

/**
 * Compact chip-style trigger of the same dropdown, for filter bars and sort rows: a pill of the
 * shared chip family ([PillSurface], [Dimens.chipHeight] tall, no border). The pill morphs to a
 * squarer shape while the menu is open (its height never changes); the menu is as wide as its content (at least 200 dp).
 * [placeholder] is the closed text while nothing is selected.
 */
@Composable
fun <T> ExpressiveDropdownChip(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    leadingIcon: ((T) -> ImageVector)? = null,
    enabled: Boolean = true,
    placeholder: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val open = expanded && enabled
    val shape = animateShape(if (open) ChipOpenRadius else ChipClosedRadius, MotionPreset.Smooth)
    val chevronTurn by animateDisclosureRotation(open)
    val tonal = open || selected != null
    val text = selected?.let { label(it) } ?: placeholder ?: stringResource(R.string.component_dropdown_placeholder)

    ExposedDropdownMenuBox(
        expanded = open,
        onExpandedChange = { expanded = it && enabled },
        modifier = modifier,
    ) {
        // The anchor is a pill of the chip family (same height, colours and press motion as every
        // other chip of the row); only its corners morph while the menu is open.
        PillSurface(
            selected = tonal,
            shape = shape,
            enabled = enabled,
            startPadding = if (selected != null && leadingIcon != null) Dimens.space8 else Dimens.space16,
            endPadding = Dimens.space8,
            interaction = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
                .semantics(mergeDescendants = true) { },
        ) {
            selected?.let { current -> leadingIcon?.let { icon -> PillIcon(icon(current)) } }
            PillLabel(text)
            Icon(
                AppIcons.ChevronDown.regular,
                contentDescription = null,
                modifier = Modifier.size(PillIconSize).rotate(chevronTurn),
            )
        }
        DropdownOptions(
            expanded = open,
            onDismiss = { expanded = false },
            matchAnchorWidth = false,
            options = options,
            selected = selected,
            onSelect = { option ->
                expanded = false
                onSelect(option)
            },
            label = label,
            leadingIcon = leadingIcon,
        )
    }
}

/** The menu shared by the field and the chip: the app's [ExpressiveMenu] with single-choice rows. */
@Composable
private fun <T> DropdownOptions(
    expanded: Boolean,
    onDismiss: () -> Unit,
    matchAnchorWidth: Boolean,
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    leadingIcon: ((T) -> ImageVector)?,
) {
    ExpressiveMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        matchAnchorWidth = matchAnchorWidth,
    ) {
        options.forEachIndexed { index, option ->
            ExpressiveMenuItem(
                text = label(option),
                onClick = { onSelect(option) },
                position = MenuItemPosition.of(index, options.size),
                selected = option == selected,
                leadingIcon = leadingIcon?.invoke(option),
            )
        }
    }
}

private enum class PreviewSort(val title: String) { Relevance("Relevance"), Newest("Newest"), Views("Most viewed") }

@Preview(name = "Dropdown light", showBackground = true)
@Composable
private fun DropdownPreviewLight() = DropdownPreview(ThemeMode.Light)

@Preview(name = "Dropdown dark", showBackground = true)
@Composable
private fun DropdownPreviewDark() = DropdownPreview(ThemeMode.Dark)

@Composable
private fun DropdownPreview(mode: ThemeMode) {
    AppTheme(themeMode = mode) {
        Surface {
            Column(Modifier.padding(Dimens.screenMargin), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                ExpressiveDropdown(
                    options = PreviewSort.entries,
                    selected = PreviewSort.Newest,
                    onSelect = {},
                    label = { it.title },
                    fieldLabel = "Sort by",
                    leadingIcon = { AppIcons.Sort.regular },
                )
                ExpressiveDropdown(
                    options = PreviewSort.entries,
                    selected = null,
                    onSelect = {},
                    label = { it.title },
                    isError = true,
                    supportingText = "Choose one",
                )
                ExpressiveDropdown(
                    options = PreviewSort.entries,
                    selected = PreviewSort.Views,
                    onSelect = {},
                    label = { it.title },
                    enabled = false,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    ExpressiveDropdownChip(PreviewSort.entries, PreviewSort.Relevance, {}, { it.title }, leadingIcon = { AppIcons.Sort.regular })
                    ExpressiveDropdownChip(PreviewSort.entries, null, {}, { it.title }, placeholder = "Sort")
                }
            }
        }
    }
}
