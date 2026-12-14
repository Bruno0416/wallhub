package io.github.bruno0416.app.app.navigation.menu

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.presentation.screens.AddToCollectionSheet
import io.github.bruno0416.app.shared.components.menu.LocalWallpaperMenu
import io.github.bruno0416.app.shared.components.menu.SaveExplanationSheet
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuActions
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuLauncher
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuSheet
import io.github.bruno0416.app.shared.errors.messageRes

/**
 * Composition-root host of the wallpaper context menu. It provides [LocalWallpaperMenu] to
 * [content] (grids call it on long press) and shows the menu, the first-save explanation and the
 * collection sheet above whatever screen opened it.
 *
 * @param onOpenWallpaper opens the detail when the grid did not supply its own open action.
 */
@Composable
fun WallpaperMenuHost(
    container: AppContainer,
    onOpenWallpaper: (WallpaperSummary) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel: WallpaperMenuViewModel = viewModel(factory = remember(container) { container.wallpaperMenuViewModelFactory() })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val openWallpaper by rememberUpdatedState(onOpenWallpaper)
    val launcher = remember(viewModel) { WallpaperMenuLauncher(viewModel::open) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbars.currentSnackbarData?.dismiss()
            snackbars.showSnackbar(
                when (event) {
                    MenuEvent.SaveStarted -> resources.getString(R.string.menu_save_started)
                    is MenuEvent.SaveFailed -> resources.getString(event.kind.messageRes())
                    MenuEvent.LinkCopied -> resources.getString(R.string.menu_link_copied)
                    MenuEvent.OpenSiteFailed -> resources.getString(R.string.menu_open_failed)
                },
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalWallpaperMenu provides launcher) { content() }

        SnackbarHost(
            hostState = snackbars,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = Dimens.screenMargin)
                .padding(bottom = 88.dp),
        )
    }

    state.target?.let { target ->
        val actions = remember(viewModel) {
            WallpaperMenuActions(
                onOpen = { viewModel.openWallpaper { openWallpaper(it) } },
                onToggleFavourite = viewModel::toggleFavourite,
                onAddToCollection = viewModel::addToCollection,
                onSave = viewModel::save,
                onShare = { viewModel.takeShareLink()?.let { context.shareLink(it, resources.getString(R.string.menu_share_title)) } },
                onCopyLink = viewModel::copyLink,
                onOpenSite = viewModel::openSite,
            )
        }
        WallpaperMenuSheet(
            summary = target.summary,
            providerName = state.providerName,
            isFavourite = target.isFavourite,
            canSave = state.canSave,
            actions = actions,
            onDismiss = viewModel::dismissMenu,
        )
    }
    state.explainSave?.let {
        SaveExplanationSheet(
            providerName = state.providerName,
            onConfirm = viewModel::confirmSaveExplanation,
            onDismiss = viewModel::dismissSaveExplanation,
        )
    }
    state.collectionFor?.let { summary ->
        AddToCollectionSheet(container = container, summary = summary, onDismiss = viewModel::dismissCollection)
    }
}

/** Opens the system share sheet with a link. Only the public page URL of the wallpaper is shared. */
private fun Context.shareLink(url: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    val chooser = Intent.createChooser(send, title)
    try {
        startActivity(chooser)
    } catch (e: android.content.ActivityNotFoundException) {
        // No share target installed: nothing to do, the link can still be copied from the menu.
    }
}
