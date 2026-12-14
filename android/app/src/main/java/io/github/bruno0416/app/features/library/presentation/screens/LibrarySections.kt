package io.github.bruno0416.app.features.library.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.SegmentedPills
import io.github.bruno0416.motion.rememberSelectionSettleSpec
import io.github.bruno0416.motion.animateToPageExactly
import io.github.bruno0416.motion.selectionPosition
import kotlinx.coroutines.launch

/** Sections of the Library, in the order of the segmented control and the pager. */
enum class LibraryTab { Favourites, Collections, Downloads }

object LibraryTags {
    const val Tabs = "library_tabs"
    const val Pager = "library_pager"
}

/**
 * The Favourites / Collections / Downloads switch and the swipeable sections under it.
 *
 * One [androidx.compose.foundation.pager.PagerState] is the only source of truth: a tab tap
 * animates the pager to that page, a swipe moves the pager, and the pills read the pager (selected
 * tab = its target page, indicator = its continuous position), so the two can never disagree. The
 * pager state is saveable, so the section survives navigation to a detail and process death; tab
 * changes are not back-stack entries. All three sections stay composed
 * (`beyondViewportPageCount`), so their scroll position, sort, selection and loaded data are kept
 * while switching. [initialTab] opens the given section; a later, different value (a shortcut while
 * the Library is already shown) animates to it.
 */
/** A one-off request to show [tab]; a new [id] asks again even for the same tab. */
@androidx.compose.runtime.Immutable
data class LibraryTabRequest(val tab: LibraryTab, val id: Long)

@Composable
fun LibrarySections(
    initialTab: LibraryTab,
    modifier: Modifier = Modifier,
    tabRequest: LibraryTabRequest? = null,
    onTabRequestHandled: (Long) -> Unit = {},
    content: @Composable (LibraryTab) -> Unit,
) {
    val tabs = LibraryTab.entries
    val pagerState = rememberPagerState(initialPage = initialTab.ordinal) { tabs.size }
    val settleSpec = rememberSelectionSettleSpec()
    val currentSettleSpec by rememberUpdatedState(settleSpec)
    val scope = rememberCoroutineScope()

    // Applies only *changes* of initialTab: on re-entry or after process death the restored page wins.
    var appliedInitialTab by rememberSaveable { mutableStateOf(initialTab) }
    LaunchedEffect(initialTab) {
        if (initialTab != appliedInitialTab) {
            appliedInitialTab = initialTab
            pagerState.animateToPageExactly(initialTab.ordinal, currentSettleSpec)
        }
    }
    // A shortcut to a section (from the drawer): slide there even when it equals the entry's own
    // section or a restored page, then report it handled so it never replays (tab switch, re-entry).
    val currentOnTabRequestHandled by rememberUpdatedState(onTabRequestHandled)
    LaunchedEffect(tabRequest) {
        val request = tabRequest ?: return@LaunchedEffect
        try {
            pagerState.animateToPageExactly(request.tab.ordinal, currentSettleSpec)
        } finally {
            currentOnTabRequestHandled(request.id)
        }
    }

    Column(modifier = modifier) {
        SegmentedPills(
            options = tabs,
            selectedIndex = pagerState.targetPage,
            selectionPosition = { pagerState.selectionPosition() },
            onSelect = { index -> scope.launch { pagerState.animateToPageExactly(index, currentSettleSpec) } },
            label = { stringResource(it.labelRes) },
            role = Role.Tab,
            modifier = Modifier
                .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8)
                .testTag(LibraryTags.Tabs),
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().testTag(LibraryTags.Pager),
            beyondViewportPageCount = tabs.size - 1,
            verticalAlignment = Alignment.Top,
            flingBehavior = PagerDefaults.flingBehavior(state = pagerState, snapAnimationSpec = settleSpec),
            key = { tabs[it].name },
        ) { page ->
            content(tabs[page])
        }
    }
}

private val LibraryTab.labelRes: Int
    get() = when (this) {
        LibraryTab.Favourites -> R.string.library_tab_favourites
        LibraryTab.Collections -> R.string.library_tab_collections
        LibraryTab.Downloads -> R.string.library_tab_downloads
    }
