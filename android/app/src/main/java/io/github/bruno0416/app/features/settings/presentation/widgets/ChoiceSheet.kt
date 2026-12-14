package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.SheetHeader

/** One option of a [ChoiceSheetContent]. */
data class Choice<T>(val value: T, val label: String, val description: String? = null)

/** Single-choice list for a bottom sheet (grid size, language, duplicate policy). */
@Composable
fun <T> ChoiceSheetContent(
    title: String,
    choices: List<Choice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(bottom = Dimens.space24)) {
        SheetHeader(title = title, showDragHandle = false)
        choices.forEach { choice ->
            val isSelected = choice.value == selected
            ListItem(
                headlineContent = { Text(choice.label) },
                supportingContent = choice.description?.let { { Text(it) } },
                trailingContent = { RadioButton(selected = isSelected, onClick = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(choice.value) })
                    .testTag("choice-${choice.label}"),
            )
        }
    }
}
