package io.github.bruno0416.app.shared.components.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.AppModalBottomSheet

/** Test tags of the first-save explanation. */
object SaveExplanationTags {
    const val Sheet = "save-explanation"
    const val Confirm = "save-explanation-confirm"
    const val Dismiss = "save-explanation-dismiss"
}

/**
 * One-time explanation shown before the first save (UX-01): where the file goes, that no storage
 * permission is involved, and where the original comes from. It is informational only; it never
 * imitates a system permission dialog.
 *
 * @param providerName provider of origin of the wallpaper being saved (attribution).
 * @param onConfirm the user understood: persist the flag and save.
 * @param onDismiss nothing is saved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveExplanationSheet(
    providerName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier.testTag(SaveExplanationTags.Sheet)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space16),
        ) {
            Text(
                text = stringResource(R.string.save_explain_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ExplanationLine(AppIcons.Image.regular, stringResource(R.string.save_explain_location))
            ExplanationLine(AppIcons.Lock.regular, stringResource(R.string.save_explain_permission))
            ExplanationLine(AppIcons.Info.regular, stringResource(R.string.save_explain_attribution, providerName))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.testTag(SaveExplanationTags.Dismiss)) {
                    Text(stringResource(R.string.save_explain_dismiss))
                }
                Button(onClick = onConfirm, modifier = Modifier.testTag(SaveExplanationTags.Confirm)) {
                    Text(stringResource(R.string.save_explain_confirm))
                }
            }
        }
    }
}

@Composable
private fun ExplanationLine(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
