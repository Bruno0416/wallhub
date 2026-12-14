package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.DownloadUi
import io.github.bruno0416.motion.animateProgress

/** Test tags of the detail screen. */
object DetailTags {
    const val Back = "detail-back"
    const val More = "detail-more"
    const val Toolbar = "detail-toolbar"
    const val Info = "detail-info"
    const val Favourite = "detail-favourite"
    const val Collection = "detail-collection"
    const val Download = "detail-download"
    const val OpenSource = "detail-open-source"
    const val DownloadBlockedReason = "detail-download-blocked-reason"
    const val Caption = "detail-caption"
    const val LoadMoreRetry = "detail-load-more-retry"
    const val Pager = "detail-pager"
    const val InfoSheet = "detail-info-sheet"
    const val Retry = "detail-retry"
    const val Similar = "detail-similar"
    const val Duplicates = "detail-duplicates"
    const val Attribution = "detail-attribution"
    const val ImageError = "detail-image-error"
    const val Fit = "detail-fit"

    /** Prefix of a tag pill; the tag name follows (`detail-tag:sunset`). */
    const val TagPrefix = "detail-tag:"
}

/**
 * The tonal primary action of the floating toolbar. It follows the latest download: Download,
 * waiting or percent (tap cancels), saving, Open, Retry, Download again.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadActionButton(
    ui: DownloadUi,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tagged = modifier.testTag(DetailTags.Download)
    when (ui.phase) {
        DownloadPhase.Idle ->
            ActionButton(AppIcons.Download.regular, stringResource(R.string.details_download), onClick, tagged, enabled = enabled)
        DownloadPhase.Missing ->
            ActionButton(AppIcons.Download.regular, stringResource(R.string.details_download_again), onClick, tagged)
        DownloadPhase.Completed -> ActionButton(
            icon = AppIcons.Check.regular,
            label = stringResource(R.string.details_download_open),
            onClick = onClick,
            modifier = tagged,
            description = stringResource(R.string.details_download_open_cd),
        )
        DownloadPhase.Failed -> ActionButton(AppIcons.Retry.regular, stringResource(R.string.details_download_retry), onClick, tagged)
        DownloadPhase.Queued, DownloadPhase.Downloading -> {
            val percent = ui.percent
            val label = when {
                percent != null -> stringResource(R.string.details_downloading, percent)
                ui.phase == DownloadPhase.Queued -> stringResource(R.string.details_download_queued)
                else -> stringResource(R.string.details_downloading_unknown)
            }
            val cancel = stringResource(R.string.details_download_cancel)
            val spoken = (percent?.let { stringResource(R.string.details_downloading_cd, it) } ?: label) + ". " + cancel
            val progress = ui.progress?.let { animateProgress(it).value }
            FilledTonalButton(
                onClick = onCancel,
                modifier = tagged.semantics {
                    contentDescription = spoken
                    role = Role.Button
                    liveRegion = LiveRegionMode.Polite
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ButtonDefaults.IconSpacing),
                    modifier = Modifier.clearAndSetSemantics {},
                ) {
                    if (progress != null) {
                        CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        DownloadPhase.Saving -> FilledTonalButton(
            onClick = {},
            enabled = false,
            modifier = tagged.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.details_download_saving), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
        }
    }
}

@Composable
private fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = if (description != null) modifier.semantics { contentDescription = description } else modifier,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Text(label, modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
    }
}
