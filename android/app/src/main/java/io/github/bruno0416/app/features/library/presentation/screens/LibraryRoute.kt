package io.github.bruno0416.app.features.library.presentation.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.library.presentation.state.FavoritesViewModel

/**
 * Library host: top bar and [LibrarySections] (the Favourites / Collections / Downloads switch
 * and the swipeable sections). [initialTab] opens a section (drawer shortcuts).
 * Collections and Downloads come from other features, so the host takes them as slots; each
 * receives the padding of the area below the switch. [bottomInset] is the space covered by the
 * root bottom bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryRoute(
    container: AppContainer,
    onOpenMenu: () -> Unit,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    collectionsContent: @Composable (PaddingValues) -> Unit,
    downloadsContent: @Composable (PaddingValues) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: LibraryTab = LibraryTab.Favourites,
    tabRequest: LibraryTabRequest? = null,
    onTabRequestHandled: (Long) -> Unit = {},
    bottomInset: Dp = 0.dp,
) {
    val favorites: FavoritesViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                FavoritesViewModel(container.favoritesRepository, container.providerNames, container.preferencesRepository)
            }
        },
    )
    val snackbarHostState = remember { SnackbarHostState() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { favorites.refresh() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.library_title)) },
                navigationIcon = {
                    IconButton(onClick = onOpenMenu) {
                        Icon(AppIcons.Menu.regular, contentDescription = stringResource(R.string.library_open_menu))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val bottom = PaddingValues(bottom = bottomInset)
        LibrarySections(
            initialTab = initialTab,
            tabRequest = tabRequest,
            onTabRequestHandled = onTabRequestHandled,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
        ) { tab ->
            when (tab) {
                LibraryTab.Favourites -> FavoritesTab(favorites, snackbarHostState, onOpenWallpaper, bottom)
                LibraryTab.Collections -> collectionsContent(bottom)
                LibraryTab.Downloads -> downloadsContent(bottom)
            }
        }
    }
}
