package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.features.details.presentation.state.OriginalState

/**
 * Loading feedback of the visible wallpaper, drawn over the viewer but outside it, so it never
 * moves with the image during a navigation transition: a thin progress bar while the preview or
 * the original loads, and a small retry chip when only the original failed (the preview stays).
 */
@Composable
fun ViewerStatus(
    image: ViewerImageState,
    original: OriginalState,
    onRetryOriginal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        val originalLoading = original is OriginalState.Loading && !image.failed
        if (image.previewLoading || originalLoading) {
            LinearProgressIndicator(
                color = AppTheme.colors.onImage,
                trackColor = AppTheme.colors.onImage.copy(alpha = 0.24f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding(),
            )
        }
        if (original is OriginalState.Failed && !image.failed) {
            // On-image roles: the chip sits on the black stage or the picture in every theme.
            AssistChip(
                onClick = onRetryOriginal,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = AppTheme.colors.imageScrim.copy(alpha = 0.6f),
                    labelColor = AppTheme.colors.onImage,
                    leadingIconContentColor = AppTheme.colors.onImage,
                ),
                border = BorderStroke(1.dp, AppTheme.colors.onImage.copy(alpha = 0.3f)),
                label = { Text(stringResource(R.string.details_original_failed)) },
                leadingIcon = { Icon(AppIcons.Retry.regular, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp)
                    .testTag(ViewerTags.OriginalRetry),
            )
        }
    }
}
