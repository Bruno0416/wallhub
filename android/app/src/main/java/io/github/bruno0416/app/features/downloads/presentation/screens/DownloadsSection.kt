package io.github.bruno0416.app.features.downloads.presentation.screens

import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.App
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.platform.toIntentSenderRequest
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsEvent
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsViewModel
import io.github.bruno0416.app.shared.errors.messageRes
import io.github.bruno0416.app.shared.sequence.WallpaperSequence

/**
 * Downloads tab of the Library: grouped list with its own snackbars, system consent flow for
 * deleting files the app no longer owns, and pull to refresh.
 *
 * @param contentPadding insets and offsets from the host (top bar, bottom navigation).
 * @param onOpenWallpaper opens the detail of the downloaded wallpaper.
 * @param onExplore shows the empty-state button when not null.
 */
@Composable
fun DownloadsSection(
    contentPadding: PaddingValues,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    modifier: Modifier = Modifier,
    onExplore: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel: DownloadsViewModel = viewModel(factory = context.appContainer().downloadsViewModelFactory())
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshFavourites()
        onPauseOrDispose {}
    }
    var pendingConsent by remember { mutableStateOf<DownloadRecord?>(null) }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pendingConsent?.let { viewModel.onConsentResult(it, result.resultCode == Activity.RESULT_OK) }
        pendingConsent = null
    }

    val removed = stringResource(R.string.downloads_removed)
    val fileDeleted = stringResource(R.string.downloads_file_deleted)
    val deleteFailed = stringResource(R.string.downloads_delete_failed)
    val openFailed = stringResource(R.string.downloads_open_failed)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                DownloadsEvent.Removed -> snackbars.showSnackbar(removed)
                DownloadsEvent.FileDeleted -> snackbars.showSnackbar(fileDeleted)
                DownloadsEvent.DeleteFailed -> snackbars.showSnackbar(deleteFailed)
                DownloadsEvent.OpenFailed -> snackbars.showSnackbar(openFailed)
                is DownloadsEvent.Failed -> snackbars.showSnackbar(resources.getString(event.kind.messageRes()))
                is DownloadsEvent.ConsentRequired -> {
                    pendingConsent = event.record
                    consentLauncher.launch(event.request.toIntentSenderRequest())
                }
            }
        }
    }

    val actions = remember(viewModel, onOpenWallpaper, onExplore) {
        DownloadsActions(
            onOpenWallpaper = { onOpenWallpaper(it.summary, viewModel.sequence) },
            onCancel = viewModel::cancel,
            onRetry = viewModel::retry,
            onOpenFile = viewModel::open,
            onDownloadAgain = viewModel::downloadAgain,
            onRemove = viewModel::requestRemove,
            onRemoveFromList = viewModel::removeFromList,
            onDeleteFile = viewModel::deleteFile,
            onToggleFavourite = { viewModel.toggleFavourite(it.summary) },
            onDismissDialog = viewModel::dismissDialog,
            onRefresh = viewModel::refresh,
            onReload = viewModel::load,
            onExplore = onExplore,
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        DownloadsContent(state = state, actions = actions, contentPadding = contentPadding)
        SnackbarHost(
            hostState = snackbars,
            modifier = Modifier.align(Alignment.BottomCenter).padding(contentPadding),
        )
    }
}

/** The process-wide composition root, reached from the application object. */
internal fun Context.appContainer() = (applicationContext as App).container
