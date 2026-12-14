package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens

/** Snackbar of the detail screen: leading status icon, message and an optional primary action. */
@Composable
fun DetailSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val visuals = data.visuals
    Snackbar(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        action = visuals.actionLabel?.let { label ->
            {
                TextButton(onClick = { data.performAction() }) {
                    Text(label, color = MaterialTheme.colorScheme.inversePrimary)
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space12)) {
            Icon(
                imageVector = AppIcons.Info.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.inversePrimary,
                modifier = Modifier.size(Dimens.icon),
            )
            Text(visuals.message)
        }
    }
}
