package io.github.bruno0416.app.features.downloads.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.downloads.DownloadGroup
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsUiState
import io.github.bruno0416.app.features.downloads.presentation.widgets.DownloadRow
import io.github.bruno0416.app.features.downloads.presentation.widgets.DownloadRowActions
import io.github.bruno0416.app.features.downloads.presentation.widgets.DownloadsTags
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.StateArt
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.ErrorUiKind
import io.github.bruno0416.app.shared.components.SectionHeader
import io.github.bruno0416.app.shared.components.menu.LocalWallpaperMenu
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuTarget
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberItemMotion

/** Everything the list can ask for; implemented by the ViewModel in the route. */
class DownloadsActions(
    val onOpenWallpaper: (DownloadRecord) -> Unit,
    val onCancel: (DownloadRecord) -> Unit,
    val onRetry: (DownloadRecord) -> Unit,
    val onOpenFile: (DownloadRecord) -> Unit,
    val onDownloadAgain: (DownloadRecord) -> Unit,
    val onRemove: (DownloadRecord) -> Unit,
    val onRemoveFromList: (DownloadRecord) -> Unit,
    val onDeleteFile: (DownloadRecord) -> Unit,
    val onToggleFavourite: (DownloadRecord) -> Unit,
    val onDismissDialog: () -> Unit,
    val onRefresh: () -> Unit,
    val onReload: () -> Unit,
    val onExplore: (() -> Unit)?,
)

/** Stateless downloads list: grouped In progress / Needs attention / Done, with empty and error states. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsContent(
    state: DownloadsUiState,
    actions: DownloadsActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = actions.onRefresh, modifier = modifier.fillMaxSize()) {
        when {
            state.loadFailed -> ErrorState(
                kind = ErrorUiKind.Generic,
                title = stringResource(R.string.downloads_load_error_title),
                onRetry = actions.onReload,
                modifier = Modifier.padding(contentPadding),
            )
            state.loading -> Unit
            state.isEmpty -> EmptyState(
                icon = AppIcons.Download,
                art = StateArt.Downloads,
                title = stringResource(R.string.downloads_empty_title),
                body = stringResource(R.string.downloads_empty_body),
                modifier = Modifier.align(Alignment.Center).padding(contentPadding).testTag(DownloadsTags.Empty),
                action = actions.onExplore?.let { explore ->
                    { Button(onClick = explore) { Text(stringResource(R.string.downloads_empty_action)) } }
                },
            )
            else -> DownloadsList(state, actions, contentPadding)
        }
    }
    state.removeDialogFor?.let { RemoveDialog(it, actions) }
}

@Composable
private fun DownloadsList(state: DownloadsUiState, actions: DownloadsActions, contentPadding: PaddingValues) {
    val menu = LocalWallpaperMenu.current
    // A finished download moves to its new group with the Spatial role; removed rows fade out.
    val itemMotion = rememberItemMotion(MotionRole.Spatial)
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(DownloadsTags.List),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap),
    ) {
        for ((group, records) in state.groups) {
            item(key = "header-${group.name}") {
                SectionHeader(
                    text = stringResource(group.titleRes()),
                    modifier = Modifier
                        .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                        .padding(top = Dimens.space8),
                )
            }
            items(records, key = { it.id }) { record ->
                val index = records.indexOf(record)
                DownloadRow(
                    record = record,
                    position = GroupPosition.of(index, records.size),
                    providerNames = state.providerNames,
                    actions = DownloadRowActions(
                        onOpenWallpaper = { actions.onOpenWallpaper(record) },
                        onCancel = { actions.onCancel(record) },
                        onRetry = { actions.onRetry(record) }.takeIf { state.canRetry(record) },
                        onOpenFile = { actions.onOpenFile(record) },
                        onDownloadAgain = { actions.onDownloadAgain(record) }.takeIf { state.canSaveAgain(record) },
                        onRemove = { actions.onRemove(record) },
                        onLongClick = menu?.let { launcher ->
                            {
                                launcher.open(
                                    WallpaperMenuTarget(
                                        summary = record.summary,
                                        isFavourite = record.summary.key in state.favourites,
                                        onToggleFavourite = { actions.onToggleFavourite(record) },
                                        onOpen = { actions.onOpenWallpaper(record) },
                                    ),
                                )
                            }
                        },
                    ),
                    modifier = Modifier
                        .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                        .padding(horizontal = Dimens.screenMargin),
                )
            }
        }
    }
}

private fun DownloadGroup.titleRes(): Int = when (this) {
    DownloadGroup.InProgress -> R.string.downloads_section_in_progress
    DownloadGroup.NeedsAttention -> R.string.downloads_section_needs_attention
    DownloadGroup.Done -> R.string.downloads_section_done
}

/** Destructive confirmation: keep the image (remove the row) or delete the gallery file. */
@Composable
private fun RemoveDialog(record: DownloadRecord, actions: DownloadsActions) {
    AlertDialog(
        modifier = Modifier.testTag(DownloadsTags.Dialog),
        onDismissRequest = actions.onDismissDialog,
        icon = {
            Icon(AppIcons.Delete.regular, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text(stringResource(R.string.downloads_dialog_title)) },
        text = { Text(stringResource(R.string.downloads_dialog_body)) },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                TextButton(onClick = { actions.onRemoveFromList(record) }) {
                    Text(stringResource(R.string.downloads_action_remove))
                }
                Button(
                    onClick = { actions.onDeleteFile(record) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(R.string.downloads_action_delete_file)) }
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
