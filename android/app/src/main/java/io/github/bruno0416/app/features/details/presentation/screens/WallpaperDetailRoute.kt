package io.github.bruno0416.app.features.details.presentation.screens

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.App
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.state.DetailEvent
import io.github.bruno0416.app.features.details.presentation.state.DetailViewModel
import io.github.bruno0416.app.shared.errors.messageRes
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.widgets.PagerRules
import io.github.bruno0416.app.shared.sequence.SequencePaging
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.shared.sequence.singleWallpaperSequence
import kotlinx.coroutines.launch

/**
 * Full-screen wallpaper detail with horizontal paging through the session that opened it.
 *
 * The pager pages through [sequence] (Explore, Results, Favourites, a collection, Downloads),
 * keyed by wallpaper so appended remote pages never move the current one; the next remote page is
 * requested near the end and the sequence ignores repeated requests. One [DetailViewModel] exists,
 * for the settled page only, so metadata, favourite, download state and the full-resolution
 * original are loaded for the wallpaper on screen and never for pages swiped past. The flight to
 * the source tile ([heroOrigin]) follows the page on screen.
 *
 * @param sequence the opening session; null shows [summary] alone.
 * @param heroOrigin origin of the tile the viewer opened from; scopes the shared image key.
 * @param collectionSheet slot for the add-to-collection sheet `(summary, onDismiss)`.
 * @param onOpenTag searches the tag (name and provider tag id) in the provider's feed; offered only
 * when the provider declares a tag search by name or by id. Null hides the search action.
 * @param onFindColours searches the wallpaper's provider by the colours selected in its palette
 * (`0xRRGGBB`: one for a colour search, 2 to 5 for a palette search); offered only when the provider
 * declares a colour filter or a palette search.
 * @param onOpenSimilar opens wallpapers similar to this one; offered only when the provider declares similar search.
 * @param onOpenWallpaper opens another wallpaper (a duplicate hint from the library).
 */
@Composable
fun WallpaperDetailRoute(
    summary: WallpaperSummary,
    heroOrigin: String,
    onBack: () -> Unit,
    collectionSheet: @Composable (WallpaperSummary, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    sequence: WallpaperSequence? = null,
    onOpenTag: ((Tag) -> Unit)? = null,
    onFindColours: (List<Int>) -> Unit = {},
    onOpenSimilar: (WallpaperSummary) -> Unit = {},
    onOpenWallpaper: (WallpaperSummary) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val container = (context.applicationContext as App).container
    val session = remember(sequence, summary.key) { sequence ?: singleWallpaperSequence(summary) }
    val snapshot by session.snapshot.collectAsStateWithLifecycle()

    var currentId by rememberSaveable { mutableStateOf(listOf(summary.key.providerId, summary.key.externalId)) }
    val currentKey = WallpaperKey(currentId[0], currentId[1])
    // The wallpaper on screen is always a page. If the session drops it (unfavourited, removed from
    // the collection) the last list that held it stays until the user settles on another page.
    val lastItems = remember { arrayOf(listOf(summary)) }
    val live = snapshot.items
    val items = if (live.any { it.key == currentKey }) live else lastItems[0]
    SideEffect { lastItems[0] = items }
    val pagerState = rememberPagerState(initialPage = PagerRules.indexOf(items, currentKey, 0)) { items.size }
    // Pages are keyed by wallpaper: when the list changes around the current one, keep it on screen.
    LaunchedEffect(items) {
        val index = PagerRules.indexOf(items, currentKey, -1)
        if (index >= 0 && index != pagerState.currentPage && !pagerState.isScrollInProgress) pagerState.scrollToPage(index)
    }
    val latestItems by rememberUpdatedState(items)
    LaunchedEffect(pagerState, session) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val settled = latestItems.getOrNull(page) ?: return@collect
            currentId = listOf(settled.key.providerId, settled.key.externalId)
            session.reveal(settled.key)
        }
    }
    val idle = snapshot.paging == SequencePaging.Idle
    LaunchedEffect(pagerState.currentPage, items.size, idle) {
        if (PagerRules.shouldLoadMore(pagerState.currentPage, items.size, idle)) session.loadMore()
    }
    val current = items.firstOrNull { it.key == currentKey } ?: summary

    // One ViewModel, for the settled page: its store is cleared when the page changes.
    val owner = rememberCurrentPageOwner(current.key)
    val viewModel: DetailViewModel = viewModel(
        viewModelStoreOwner = owner,
        key = "detail:${current.key.providerId}:${current.key.externalId}",
        factory = container.detailViewModelFactory(current),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            // One launch per message: the collector must not wait for a snackbar to time out.
            scope.launch {
                when (event) {
                    is DetailEvent.FavouriteChanged -> {
                        if (event.added) {
                            val result = snackbars.showSnackbar(
                                message = resources.getString(R.string.details_favourite_added),
                                actionLabel = resources.getString(R.string.details_undo),
                                duration = SnackbarDuration.Short,
                                withDismissAction = false,
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.toggleFavourite()
                        } else {
                            snackbars.showSnackbar(resources.getString(R.string.details_favourite_removed))
                        }
                    }
                    DetailEvent.DownloadStarted -> snackbars.showSnackbar(resources.getString(R.string.details_download_started))
                    is DetailEvent.DownloadCompleted -> {
                        val result = snackbars.showSnackbar(
                            message = resources.getString(R.string.details_download_completed),
                            actionLabel = resources.getString(R.string.details_download_open),
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.openDownload(event.record)
                    }
                    is DetailEvent.DownloadFailed -> snackbars.showSnackbar(
                        resources.getString(R.string.details_download_failed, resources.getString(event.kind.messageRes())),
                    )
                    DetailEvent.LinkCopied -> snackbars.showSnackbar(resources.getString(R.string.details_link_copied))
                    DetailEvent.OpenSourceFailed -> snackbars.showSnackbar(resources.getString(R.string.details_open_source_failed))
                    DetailEvent.OpenFileFailed -> snackbars.showSnackbar(resources.getString(R.string.details_download_open_failed))
                    is DetailEvent.Failed -> snackbars.showSnackbar(resources.getString(event.kind.messageRes()))
                    is DetailEvent.TagHidden -> {
                        val result = snackbars.showSnackbar(
                            message = resources.getString(R.string.details_tag_hidden, event.hidden.name),
                            actionLabel = resources.getString(R.string.details_undo),
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.undoHideTag(event.hidden)
                    }
                    is DetailEvent.TagAlreadyHidden -> snackbars.showSnackbar(resources.getString(R.string.details_tag_already_hidden, event.name))
                    is DetailEvent.TagHideFailed -> snackbars.showSnackbar(
                        resources.getString(R.string.details_tag_hide_failed, resources.getString(event.kind.messageRes())),
                    )
                }
            }
        }
    }

    val callbacks = remember(viewModel, onBack, onOpenTag, onFindColours, onOpenSimilar, onOpenWallpaper, current) {
        DetailCallbacks(
            onBack = onBack,
            onToggleFavourite = viewModel::toggleFavourite,
            onDownloadClick = viewModel::onDownloadClick,
            onCancelDownload = viewModel::cancelDownload,
            onOpenSource = { url -> if (url == null) viewModel.openSource() else viewModel.openSource(url) },
            onCopyLink = viewModel::copyLink,
            onRetryMetadata = viewModel::loadMetadata,
            onOpenTag = onOpenTag,
            onHideTag = viewModel::hideTag,
            onRetryOriginal = viewModel::loadOriginal,
            onConfirmSaveExplanation = viewModel::confirmSaveExplanation,
            onDismissSaveExplanation = viewModel::dismissSaveExplanation,
            onFindColours = onFindColours,
            onToggleColour = viewModel::toggleColourSelection,
            onOpenSimilar = { onOpenSimilar(current) },
            onOpenWallpaper = onOpenWallpaper,
        )
    }
    // State of a previous page must never be shown as this page's: until the new ViewModel's
    // state is collected, the chrome describes the wallpaper on screen from its summary.
    val shown = if (state.summary.key == current.key) state else DetailUiState(current)
    DetailContent(
        state = shown,
        callbacks = callbacks,
        heroOrigin = heroOrigin,
        snackbarHostState = snackbars,
        collectionSheet = collectionSheet,
        modifier = modifier,
        pages = DetailPages(
            items = items,
            state = pagerState,
            current = current.key,
            loadMoreFailed = snapshot.paging == SequencePaging.Failed,
            onRetryLoadMore = session::retry,
        ),
    )
}

/**
 * A ViewModel store for the page on screen only, held by the navigation entry (so it survives
 * configuration changes and the trip to a Results screen and back): a new [key] clears the previous
 * page's store (its loads are cancelled), and popping the entry clears the last one.
 */
@Composable
private fun rememberCurrentPageOwner(key: WallpaperKey): ViewModelStoreOwner {
    val holder: PageStoreHolder = viewModel()
    return remember(holder, key) { holder.ownerFor(key) }
}

internal class PageStoreHolder : ViewModel() {
    private var key: WallpaperKey? = null
    private var store = ViewModelStore()

    fun ownerFor(key: WallpaperKey): ViewModelStoreOwner {
        if (key != this.key) {
            store.clear()
            store = ViewModelStore()
            this.key = key
        }
        val current = store
        return object : ViewModelStoreOwner {
            override val viewModelStore = current
        }
    }

    override fun onCleared() {
        store.clear()
    }
}
