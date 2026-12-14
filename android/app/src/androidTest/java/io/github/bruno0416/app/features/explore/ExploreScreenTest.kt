package io.github.bruno0416.app.features.explore

import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.bruno0416.app.app.navigation.drawer.AppDrawerContent
import io.github.bruno0416.app.app.navigation.drawer.DrawerActions
import io.github.bruno0416.app.app.navigation.drawer.DrawerUiState
import io.github.bruno0416.app.app.navigation.drawer.LibraryCounts
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.RatingCapability
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.presentation.component.rememberExploreHeaderState
import io.github.bruno0416.app.features.explore.presentation.screen.ExploreActions
import io.github.bruno0416.app.features.explore.presentation.screen.ExploreScreen
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithTag
import io.github.bruno0416.app.features.explore.presentation.component.ExploreFooterTags

class ExploreScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val capabilities = Capabilities(
        textSearch = true, tagFilters = true, uploaderFilter = false, tagIdFilter = false, similar = false,
        fileTypes = listOf(FileType.Png), categories = WallpaperCategory.entries,
        defaultCategories = listOf(WallpaperCategory.General), ratings = listOf(RatingCapability(ContentRating.Safe, false)),
        sorts = listOf(SortKey.DateAdded, SortKey.Views), defaultSort = SortKey.DateAdded, sortOrder = true,
        timeRanges = emptyList(), seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
        orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
        pagination = PaginationKind.Page, pageSize = 24,
    )
    private val provider = ProviderInfo(
        ProviderDescriptor("wallhaven", "Wallhaven", "https://wallhaven.cc", AuthMode.None, capabilities),
        hasCredential = false,
    )

    private fun summary(id: String) = WallpaperSummary(
        key = WallpaperKey("wallhaven", id), width = 3840, height = 2160, category = WallpaperCategory.General,
        rating = ContentRating.Safe, thumbUrl = "https://example.test/$id.jpg", previewUrl = "https://example.test/$id.jpg",
        originalUrl = "https://example.test/$id.jpg", pageUrl = "https://example.test/w/$id",
    )

    private fun actions(onOpenDrawer: () -> Unit = {}, onOpenSearch: () -> Unit = {}) = ExploreActions(
        onOpenDrawer = onOpenDrawer, onOpenSearch = onOpenSearch, onOpenWallpaper = {}, onToggleFavourite = { true },
        onSelectSort = {}, onSelectTimeRange = {}, onToggleCategory = {}, onRetry = {}, onResetFilters = {}, onLoadMore = {},
    )

    @Composable
    private fun Screen(state: ExploreUiState, actions: ExploreActions) {
        ExploreScreen(
            state = state,
            gridState = rememberLazyStaggeredGridState(),
            headerState = rememberExploreHeaderState(collapsiblePx = 300f),
            bottomInset = 88.dp,
            actions = actions,
        )
    }

    @Test
    fun rendersHeaderChipsAndTilesOfAFakeFeed() {
        val state = ExploreUiState(
            provider = provider,
            items = listOf(summary("a"), summary("b")),
            paging = PagingStatus.Idle,
        )
        compose.setContent { AppTheme { Screen(state, actions()) } }

        compose.onNodeWithText("Search Wallhaven").assertIsDisplayed()
        compose.onNodeWithText("General").assertIsDisplayed()
        compose.onNodeWithText("Date added").assertIsDisplayed()
        compose.onAllNodesWithContentDescriptionCount("Wallpaper, 3840 × 2160, General", 2)
    }

    @Test
    fun searchSurfaceOpensSearch() {
        var opened = 0
        compose.setContent {
            AppTheme { Screen(ExploreUiState(provider = provider, paging = PagingStatus.Idle), actions(onOpenSearch = { opened++ })) }
        }
        compose.onNodeWithText("Search Wallhaven").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun finishedFeedEndsWithTheEndNote() {
        val state = ExploreUiState(
            provider = provider,
            query = io.github.bruno0416.app.core.model.SearchQuery(text = "sea"),
            items = listOf(summary("a"), summary("b")),
            paging = PagingStatus.EndReached,
            total = 2,
        )
        compose.setContent { AppTheme { Screen(state, actions()) } }

        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithTag(ExploreFooterTags.EndNote).performScrollTo()
            .assertTextContains(context.getString(io.github.bruno0416.app.R.string.explore_end_reached))
    }

    @Test
    fun offlineStateShowsRetry() {
        val state = ExploreUiState(provider = provider, paging = PagingStatus.Error(ErrorKind.Offline, null, initial = true))
        compose.setContent { AppTheme { Screen(state, actions()) } }
        compose.onNodeWithText("You’re offline").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun menuButtonOpensTheDrawerWithLibraryCounts() {
        val state = ExploreUiState(provider = provider, items = listOf(summary("a")), paging = PagingStatus.Idle)
        compose.setContent {
            AppTheme {
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                ModalNavigationDrawer(
                    drawerContent = {
                        AppDrawerContent(
                            state = DrawerUiState(provider = provider, counts = LibraryCounts(42, 5, 6)),
                            actions = DrawerActions({}, {}, {}, {}, {}, {}),
                        )
                    },
                    drawerState = drawerState,
                    gesturesEnabled = false,
                ) {
                    Screen(state, actions(onOpenDrawer = { scope.launch { drawerState.open() } }))
                }
            }
        }
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNodeWithText("Favourites").assertIsDisplayed()
        compose.onNodeWithText("42").assertIsDisplayed()
        compose.onNodeWithText("About & licences").assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCount(description: String, expected: Int) {
    val count = onAllNodes(androidx.compose.ui.test.hasContentDescription(description)).fetchSemanticsNodes().size
    assertEquals(expected, count)
}
