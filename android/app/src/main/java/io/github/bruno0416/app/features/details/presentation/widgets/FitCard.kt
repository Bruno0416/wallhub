package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitResult
import kotlin.math.roundToInt

/** How the fit reads at a glance: drives the leading icon and its tonal container. */
internal enum class FitTone {
    /** Fills the screen with little or no crop, at full sharpness. */
    Good,

    /** Fills the screen by cropping a noticeable share. */
    Cropped,

    /** Heavy crop, or smaller than the screen (scaled up, may look soft). */
    Caution,
}

/**
 * Tone of [fit]: never computed here, only read from the engine's class and flags (the thresholds
 * stay in Rust). Upscaling always reads as a caution, whatever the crop.
 */
internal fun fitTone(fit: FitResult): FitTone = when {
    fit.requiresUpscaling -> FitTone.Caution
    fit.fitClass == FitClass.Perfect || fit.fitClass == FitClass.Excellent -> FitTone.Good
    fit.fitClass == FitClass.Any -> FitTone.Caution
    else -> FitTone.Cropped
}

/** Whole percentage of the picture cropped to fill the screen (0 when nothing is cropped). */
internal fun fitCropPercent(fit: FitResult): Int = (fit.cropFraction * 100).roundToInt().coerceIn(0, 100)

private fun FitTone.icon(): ImageVector = when (this) {
    FitTone.Good -> AppIcons.Success.filled
    FitTone.Cropped -> AppIcons.Fullscreen.filled
    FitTone.Caution -> AppIcons.Warning.filled
}

/**
 * Compact tonal card "Fit on this screen": a filled icon in a tonal circle, the engine's rating,
 * one short explanation (no crop, or the cropped percentage) and the upscaling warning when the
 * picture is smaller than the screen. The rating is always written: the icon and its colour only
 * repeat it. Read by TalkBack as one item.
 */
@Composable
internal fun FitCard(fit: FitResult, modifier: Modifier = Modifier) {
    val tone = fitTone(fit)
    val (container, content) = when (tone) {
        FitTone.Good -> AppTheme.colors.successContainer to AppTheme.colors.onSuccessContainer
        FitTone.Cropped -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        FitTone.Caution -> AppTheme.colors.warningContainer to AppTheme.colors.onWarningContainer
    }
    val percent = fitCropPercent(fit)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8)
            .clip(RoundedCornerShape(Radii.lg))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(Dimens.space16)
            .semantics(mergeDescendants = true) {}
            .testTag(DetailTags.Fit),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
        verticalAlignment = Alignment.Top,
    ) {
        FitBadge(tone.icon(), container, content)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            Text(
                text = stringResource(R.string.details_fit_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(fit.fitClass.labelRes()),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val body = MaterialTheme.typography.bodyMedium
            val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                text = if (percent <= 0) stringResource(R.string.details_fit_no_crop) else stringResource(R.string.details_fit_crop, percent),
                style = body,
                color = bodyColor,
            )
            if (fit.requiresUpscaling) {
                Text(stringResource(R.string.details_fit_upscale), style = body, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun FitBadge(icon: ImageVector, container: Color, content: Color) {
    Box(
        modifier = Modifier.size(Dimens.space40).clip(FullShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(Dimens.icon))
    }
}
