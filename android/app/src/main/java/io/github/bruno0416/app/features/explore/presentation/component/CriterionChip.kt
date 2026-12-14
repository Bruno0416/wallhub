package io.github.bruno0416.app.features.explore.presentation.component

import io.github.bruno0416.app.shared.components.ActionPill

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons

/** Test tag of the active criterion chip of the Results quick filters. */
const val CRITERION_CHIP_TAG: String = "results_criterion_chip"

/**
 * The active search criterion of a Results screen (an exact tag, "similar to") as a removable chip.
 * Removing it keeps the filters and browses the provider.
 */
@Composable
fun CriterionChip(label: String, icon: ImageVector, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.explore_results_criterion_remove_cd, label)
    ActionPill(
        label = label,
        onClick = onRemove,
        selected = true,
        leadingIcon = icon,
        trailingIcon = AppIcons.Close.regular,
        modifier = modifier.testTag(CRITERION_CHIP_TAG).semantics { contentDescription = description },
    )
}
