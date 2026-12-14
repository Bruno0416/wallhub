package io.github.bruno0416.app.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.unit.IntOffset
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberMotionRole
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.navigation.drawer.AppDrawerContent
import io.github.bruno0416.app.app.navigation.drawer.DrawerActions
import io.github.bruno0416.app.app.navigation.drawer.DrawerViewModel
import io.github.bruno0416.app.app.navigation.menu.WallpaperMenuHost
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.motion.MotionSharedLayout
import kotlinx.coroutines.launch

/** Height of the short navigation bar without the system navigation bar inset. */
private val BottomBarHeight: Dp = 64.dp

/**
 * Root of the UI: modal drawer (opened only by the menu button), the Navigation 3 host and the
 * bottom bar, which shows on tab roots only. Content draws edge to edge; tab roots receive the
 * bottom inset (bar plus system bar) as a parameter so their lists end above the bar.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppRoot(container: AppContainer, modifier: Modifier = Modifier) {
    val navigator = rememberAppNavigator()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val drawerViewModel: DrawerViewModel = viewModel(factory = remember { container.drawerViewModelFactory() })
    val drawerUi by drawerViewModel.state.collectAsStateWithLifecycle()

    // Refresh as the drawer starts to open (target), not when the animation has finished (current):
    // the rows are already there from the start-up read; this only updates statuses and counts.
    LaunchedEffect(drawerState.targetValue) {
        if (drawerState.targetValue == DrawerValue.Open) drawerViewModel.refresh()
    }

    fun closeDrawerThen(action: () -> Unit): () -> Unit = {
        scope.launch { drawerState.close() }
        action()
    }
    val drawerActions = DrawerActions(
        onOpenProviderSettings = { id -> closeDrawerThen { navigator.push(ProviderSettings(id)) }() },
        onOpenFavourites = closeDrawerThen { navigator.openLibrary(LibrarySection.Favourites) },
        onOpenCollections = closeDrawerThen { navigator.openLibrary(LibrarySection.Collections) },
        onOpenDownloads = closeDrawerThen { navigator.openLibrary(LibrarySection.Downloads) },
        onOpenSettings = closeDrawerThen { navigator.push(Settings) },
        onOpenAbout = closeDrawerThen { navigator.push(About) },
        onSelectProvider = { id -> closeDrawerThen { drawerViewModel.select(id) }() },
    )

    val navigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The measured bar height is the truth (it includes the system inset the bar draws under);
    // the estimate covers the first frame, before the bar is measured.
    var measuredBarHeight by remember { mutableStateOf<Dp?>(null) }
    val tabInset = measuredBarHeight ?: (BottomBarHeight + navigationBarInset)
    val density = LocalDensity.current
    val searchHandoff = remember { SearchHandoff() }
    val entries = remember(container, navigator) {
        AppEntryEnvironment(
            container = container,
            navigator = navigator,
            searchHandoff = searchHandoff,
            openDrawer = { scope.launch { drawerState.open() } },
        )
    }

    ModalNavigationDrawer(
        drawerContent = { AppDrawerContent(state = drawerUi, actions = drawerActions, drawerState = drawerState) },
        modifier = modifier,
        drawerState = drawerState,
        // Opens only from the menu button (no edge swipe fighting the grids and the system back
        // gesture); once open, a tap on the scrim or a swipe closes it, as users expect.
        gesturesEnabled = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            MotionSharedLayout {
                WallpaperMenuHost(
                    container = container,
                    onOpenWallpaper = { summary -> navigator.push(WallpaperDetail(summary)) },
                ) {
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalTabBottomInset provides tabInset) {
                        AppNavHost(navigator = navigator, entries = entries)
                    }
                    // The bar enters and exits with the Enter/Exit motion roles (emphasized curves, exit
                    // shorter than enter); under reduced motion the slide snaps and only a short fade remains.
                    val barEnter = rememberMotionRole(MotionRole.Enter)
                    val barExit = rememberMotionRole(MotionRole.Exit)
                    AnimatedVisibility(
                        visible = BackStackLogic.isTabRoot(navigator.displayStack),
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(barEnter.spatial(IntOffset.VisibilityThreshold)) { it } +
                            fadeIn(barEnter.effects()),
                        exit = slideOutVertically(barExit.spatial(IntOffset.VisibilityThreshold)) { it } +
                            fadeOut(barExit.effects()),
                    ) {
                        AppBottomBar(
                            current = navigator.currentTab,
                            exploreSearchActive = navigator.exploreSearchActive,
                            onSelect = navigator::selectTab,
                            modifier = Modifier.onSizeChanged { size ->
                                val height = with(density) { size.height.toDp() }
                                if (height > 0.dp && height != measuredBarHeight) measuredBarHeight = height
                            },
                        )
                    }
                }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppBottomBar(
    current: TopLevelTab,
    exploreSearchActive: Boolean,
    onSelect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Tapping the selected Explore tab opens the search form, or leaves an applied search: TalkBack
    // announces what the tap does next, and offers it as a named action.
    val reselectLabel = stringResource(
        if (exploreSearchActive) R.string.nav_explore_reselect_home else R.string.nav_explore_reselect_search,
    )
    ShortNavigationBar(modifier = modifier) {
        TopLevelTab.entries.forEach { tab ->
            val selected = tab == current
            val icons = if (tab == TopLevelTab.Explore) AppIcons.Explore else AppIcons.Library
            val reselects = selected && tab == TopLevelTab.Explore
            ShortNavigationBarItem(
                modifier = if (reselects) {
                    Modifier.semantics {
                        customActions = listOf(CustomAccessibilityAction(reselectLabel) { onSelect(tab); true })
                    }
                } else {
                    Modifier
                },
                selected = selected,
                onClick = { onSelect(tab) },
                icon = { Icon(icons.resolve(selected), contentDescription = null) },
                label = {
                    Text(
                        stringResource(if (tab == TopLevelTab.Explore) R.string.nav_explore else R.string.nav_library),
                    )
                },
            )
        }
    }
}
