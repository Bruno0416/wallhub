package io.github.bruno0416.app.features.downloads.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.shared.components.isKnownSize
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.app.shared.components.menu.menuAnchorSemantics
import io.github.bruno0416.app.shared.components.menu.menuAnchorStateDescription
import io.github.bruno0416.app.shared.errors.messageRes
import io.github.bruno0416.app.shared.formatting.formatFileSize
import io.github.bruno0416.app.shared.formatting.formatResolution
import io.github.bruno0416.motion.animateProgress

/** Test tags of the downloads list. */
object DownloadsTags {
    const val List = "downloads-list"
    const val Empty = "downloads-empty"
    const val Dialog = "downloads-remove-dialog"
    fun row(id: Long) = "download-row-$id"
    fun primary(id: Long) = "download-primary-$id"
    fun more(id: Long) = "download-more-$id"
}

/** Callbacks of a row; the row never touches a repository. */
class DownloadRowActions(
    val onOpenWallpaper: () -> Unit,
    val onCancel: () -> Unit,
    /** Null when the record's provider may not save again (retired, or its terms refuse it). */
    val onRetry: (() -> Unit)?,
    val onOpenFile: () -> Unit,
    /** Null when the record's provider may not save again. */
    val onDownloadAgain: (() -> Unit)?,
    val onRemove: () -> Unit,
    /** Long press on the row (the wallpaper context menu); null when there is no menu. */
    val onLongClick: (() -> Unit)? = null,
)

/**
 * Provider name for display: the provider's display name, or, while names are unknown, its id with
 * the first letter capitalised (ids are lowercase slugs).
 */
fun providerLabel(providerId: String, names: Map<String, String> = emptyMap()): String =
    names[providerId] ?: providerId.replaceFirstChar { it.uppercase() }

/**
 * One download: thumbnail, resolution, provider with progress or reason, and the actions that make
 * sense in the state (cancel while running, retry when failed, open when saved, overflow for
 * removal). The state is always written out, never colour alone.
 */
@Composable
fun DownloadRow(
    record: DownloadRecord,
    position: GroupPosition,
    actions: DownloadRowActions,
    modifier: Modifier = Modifier,
    providerNames: Map<String, String> = emptyMap(),
) {
    val summary = record.summary
    val provider = providerLabel(summary.key.providerId, providerNames)
    val stateLabel = stateLabel(record.state)
    // Some providers publish no size (0 x 0): never show "0 × 0".
    val knownSize = isKnownSize(summary.width, summary.height)
    val title = if (knownSize) formatResolution(summary.width, summary.height) else stringResource(R.string.downloads_title_unknown_size)
    val rowDescription = if (knownSize) {
        stringResource(R.string.downloads_row_cd, provider, summary.width, summary.height, stateLabel)
    } else {
        stringResource(R.string.downloads_row_cd_unknown_size, provider, stateLabel)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(DownloadsTags.row(record.id))
            .semantics(mergeDescendants = true) { contentDescription = rowDescription },
        shape = position.shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(onClick = actions.onOpenWallpaper, onLongClick = actions.onLongClick)
                .padding(horizontal = Dimens.space12, vertical = Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppTheme.colors.skeleton)
                    .clearAndSetSemantics {},
            ) {
                EngineAsyncImage(
                    image = EngineImage.thumbnailOf(summary),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 40.dp, height = 56.dp),
                )
            }
            Spacer(Modifier.width(Dimens.space12))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = supportingText(record, provider, stateLabel, canRetry = actions.onRetry != null),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (record.state == DownloadState.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (record.state.isActive()) {
                    Spacer(Modifier.height(Dimens.space4))
                    RowProgress(record)
                }
            }
            Trailing(record, actions)
        }
    }
}

private fun DownloadState.isActive() =
    this == DownloadState.Queued || this == DownloadState.Running || this == DownloadState.AwaitingCommit

@Composable
private fun RowProgress(record: DownloadRecord) {
    val label = stringResource(R.string.downloads_progress_cd)
    val total = record.bytesTotal
    val modifier = Modifier
        .fillMaxWidth()
        .semantics { contentDescription = label }
    if (record.state == DownloadState.Running && total != null && total > 0) {
        val fraction by animateProgress((record.bytesDone.toDouble() / total).toFloat())
        LinearProgressIndicator(progress = { fraction }, modifier = modifier)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

@Composable
private fun stateLabel(state: DownloadState): String = stringResource(
    when (state) {
        DownloadState.Queued -> R.string.downloads_state_queued
        DownloadState.Running -> R.string.downloads_state_running
        DownloadState.AwaitingCommit -> R.string.downloads_state_saving
        DownloadState.Completed -> R.string.downloads_state_completed
        DownloadState.Failed -> R.string.downloads_state_failed
        DownloadState.Cancelled -> R.string.downloads_state_cancelled
        DownloadState.Missing -> R.string.downloads_state_missing
    },
)

@Composable
private fun supportingText(record: DownloadRecord, provider: String, stateLabel: String, canRetry: Boolean): String {
    val total = record.bytesTotal ?: record.summary.fileSize
    return when (record.state) {
        DownloadState.Running -> {
            val done = formatFileSize(record.bytesDone)
            if (total != null && total > 0) {
                "$provider · " + stringResource(R.string.downloads_progress, done, formatFileSize(total))
            } else {
                "$provider · $done"
            }
        }
        DownloadState.Queued, DownloadState.AwaitingCommit -> "$provider · $stateLabel"
        // Without Retry (a retired or view-only source) the error's own advice ("try again") would
        // point at an action that is not there; say why instead.
        DownloadState.Failed -> if (canRetry) {
            "$provider · " + stringResource((record.error ?: io.github.bruno0416.app.core.model.ErrorKind.Unexpected).messageRes())
        } else {
            "$provider · " + stringResource(R.string.downloads_failed_not_retryable)
        }
        DownloadState.Missing -> stringResource(R.string.downloads_missing_hint)
        DownloadState.Cancelled -> "$provider · $stateLabel"
        DownloadState.Completed -> if (total != null) "$provider · ${formatFileSize(total)}" else provider
    }
}

@Composable
private fun Trailing(record: DownloadRecord, actions: DownloadRowActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        when (record.state) {
            DownloadState.Queued, DownloadState.Running ->
                RowIconButton(AppIcons.Close.regular, R.string.downloads_action_cancel, actions.onCancel, DownloadsTags.primary(record.id))
            DownloadState.AwaitingCommit -> Unit
            DownloadState.Failed, DownloadState.Cancelled -> actions.onRetry?.let {
                RowIconButton(AppIcons.Retry.regular, R.string.downloads_action_retry, it, DownloadsTags.primary(record.id))
            }
            DownloadState.Completed ->
                RowIconButton(AppIcons.OpenSource.regular, R.string.downloads_action_open, actions.onOpenFile, DownloadsTags.primary(record.id))
            DownloadState.Missing -> actions.onDownloadAgain?.let {
                RowIconButton(AppIcons.Download.regular, R.string.downloads_action_download_again, it, DownloadsTags.primary(record.id))
            }
        }
        if (record.state != DownloadState.Queued && record.state != DownloadState.Running && record.state != DownloadState.AwaitingCommit) {
            OverflowMenu(record, actions)
        }
    }
}

@Composable
private fun RowIconButton(icon: ImageVector, descriptionRes: Int, onClick: () -> Unit, tag: String) {
    val description = stringResource(descriptionRes)
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
        Icon(imageVector = icon, contentDescription = description)
    }
}

@Composable
private fun OverflowMenu(record: DownloadRecord, actions: DownloadRowActions) {
    var expanded by remember { mutableStateOf(false) }
    val description = stringResource(R.string.downloads_action_more)
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .testTag(DownloadsTags.more(record.id))
                .menuAnchorSemantics(expanded, menuAnchorStateDescription(expanded)) { expanded = it },
        ) {
            Icon(imageVector = AppIcons.More.regular, contentDescription = description)
        }
        ExpressiveMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ExpressiveMenuItem(
                text = stringResource(R.string.downloads_action_remove),
                onClick = {
                    expanded = false
                    actions.onRemove()
                },
                position = MenuItemPosition.Single,
                leadingIcon = AppIcons.Delete.regular,
            )
        }
    }
}
