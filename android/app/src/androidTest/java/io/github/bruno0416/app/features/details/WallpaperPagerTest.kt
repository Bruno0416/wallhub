package io.github.bruno0416.app.features.details

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.screens.DetailCallbacks
import io.github.bruno0416.app.features.details.presentation.screens.DetailContent
import io.github.bruno0416.app.features.details.presentation.screens.DetailPages
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.widgets.DetailTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Paging between wallpapers from Detail: swipes, accessibility actions and the load-more retry. */
class WallpaperPagerTest {
    @get:Rule val rule = createComposeRule()

    private fun summary(id: String) = WallpaperSummary(
        key = WallpaperKey("wallhaven", id),
        width = 1080,
        height = 1920,
        rating = ContentRating.Safe,
        thumbUrl = "https://invalid.test/$id-t.jpg",
        previewUrl = "https://invalid.test/$id-p.jpg",
        originalUrl = "https://invalid.test/$id-o.jpg",
        pageUrl = "https://provider.test/w/$id",
    )

    private val items = listOf(summary("a"), summary("b"), summary("c"))
    private lateinit var pager: PagerState
    private val retries = mutableListOf<Unit>()

    private fun callbacks() = DetailCallbacks(
        onBack = {}, onToggleFavourite = { true }, onDownloadClick = {}, onCancelDownload = {}, onOpenSource = {},
        onCopyLink = {}, onRetryMetadata = {}, onOpenTag = null,
    )

    private fun show(initial: Int = 0, loadMoreFailed: Boolean = false) {
        rule.setContent {
            AppTheme {
                pager = rememberPagerState(initialPage = initial) { items.size }
                val current = items[pager.settledPage]
                DetailContent(
                    state = DetailUiState(current),
                    callbacks = callbacks(),
                    snackbarHostState = remember { SnackbarHostState() },
                    collectionSheet = { _, _ -> },
                    pages = DetailPages(
                        items = items,
                        state = pager,
                        current = current.key,
                        loadMoreFailed = loadMoreFailed,
                        onRetryLoadMore = { retries += Unit },
                    ),
                )
            }
        }
    }

    @Test
    fun swipesMoveOnePageEachWay() {
        show()
        rule.onNodeWithTag(DetailTags.Pager).performTouchInput { swipeLeft(startX = width * 0.85f, endX = width * 0.1f, durationMillis = 500) }
        rule.waitForIdle()
        assertEquals(1, pager.settledPage)
        rule.onNodeWithTag(DetailTags.Pager).performTouchInput { swipeLeft(startX = width * 0.85f, endX = width * 0.1f, durationMillis = 500) }
        rule.waitForIdle()
        assertEquals(2, pager.settledPage)
        rule.onNodeWithTag(DetailTags.Pager).performTouchInput { swipeRight(startX = width * 0.15f, endX = width * 0.9f, durationMillis = 500) }
        rule.waitForIdle()
        assertEquals(1, pager.settledPage)
    }

    @Test
    fun firstPageDoesNotWrapAround() {
        show()
        rule.onNodeWithTag(DetailTags.Pager).performTouchInput { swipeRight(startX = width * 0.15f, endX = width * 0.9f, durationMillis = 500) }
        rule.waitForIdle()
        assertEquals(0, pager.settledPage)
    }

    @Test
    fun accessibilityActionsPageLikeSwipes() {
        show(initial = 1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun run(label: String) {
            val host = rule.onNodeWithTag(DetailTags.Pager).fetchSemanticsNode()
            val action = host.config[SemanticsActions.CustomActions].first { it.label == label }
            rule.runOnIdle { action.action() }
            rule.waitForIdle()
        }
        run(context.getString(R.string.details_next_wallpaper))
        assertEquals(2, pager.settledPage)
        run(context.getString(R.string.details_previous_wallpaper))
        assertEquals(1, pager.settledPage)
    }

    @Test
    fun failedNextPageOffersARetryOnTheLastPage() {
        show(initial = 2, loadMoreFailed = true)
        rule.onNodeWithTag(DetailTags.LoadMoreRetry).performClick()
        assertEquals(1, retries.size)
    }
}
