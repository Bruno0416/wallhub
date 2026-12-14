package io.github.bruno0416.app.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/**
 * Owns the two tab back stacks and the selected tab. Screens never touch it; `AppEntries` maps
 * their callbacks to [push], [openLibrary] and [back].
 */
@Stable
class AppNavigator(
    private val exploreStack: NavBackStack<NavKey>,
    private val libraryStack: NavBackStack<NavKey>,
    initialTab: TopLevelTab,
) {
    var currentTab: TopLevelTab by mutableStateOf(initialTab)
        private set

    private val stacks: Map<TopLevelTab, NavBackStack<NavKey>>
        get() = mapOf(TopLevelTab.Explore to exploreStack, TopLevelTab.Library to libraryStack)

    /** The back stack of [tab], for per-stack entry decoration (hidden stacks keep their state). */
    fun stackOf(tab: TopLevelTab): List<NavKey> = stacks.getValue(tab)

    /** What `NavDisplay` shows; read inside composition so it recomposes on every change. */
    val displayStack: List<NavKey>
        get() = BackStackLogic.display(currentTab, stacks)

    /** Push on top of the current tab. */
    fun push(key: NavKey) {
        stacks.getValue(currentTab).add(key)
    }

    /**
     * Select a tab. Selecting the Library again returns to its root; selecting Explore again is its
     * search shortcut (see [reselectExplore]).
     */
    fun selectTab(tab: TopLevelTab) {
        if (tab == currentTab) {
            if (tab == TopLevelTab.Explore) {
                reselectExplore()
                return
            }
            popToRoot(stacks.getValue(tab))
        }
        currentTab = tab
    }

    /**
     * The pending reselect of the Explore root, numbered so each tap is applied once even if it
     * arrives while the root is not composed. The root answers it (open the search form or leave
     * the applied search) and then [consumeExploreReselect]s it.
     */
    var exploreReselect: ExploreReselectRequest? by mutableStateOf(null)
        private set

    /** Moves on every request to focus the open search form again. */
    var searchFocusRequest: Long by mutableStateOf(0L)
        private set

    /** Whether the Explore root currently shows an applied search (for the bar's accessibility label). */
    var exploreSearchActive: Boolean by mutableStateOf(false)

    private fun reselectExplore() {
        val stack = exploreStack
        when (BackStackLogic.reselectAction(stack)) {
            BackStackLogic.ReselectAction.FocusSearch -> searchFocusRequest += 1
            BackStackLogic.ReselectAction.PopToRootAndLeaveSearch -> {
                popToRoot(stack)
                lastRequestId += 1
                exploreReselect = ExploreReselectRequest(lastRequestId, mayOpenSearch = false)
            }
            BackStackLogic.ReselectAction.AtRoot -> {
                lastRequestId += 1
                exploreReselect = ExploreReselectRequest(lastRequestId, mayOpenSearch = true)
            }
        }
    }

    /** Marks the reselect [id] as handled; a newer request is kept. */
    fun consumeExploreReselect(id: Long) {
        if (exploreReselect?.id == id) exploreReselect = null
    }

    private fun popToRoot(stack: NavBackStack<NavKey>) {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /**
     * The pending shortcut to a Library section, numbered so a repeated request still applies. The
     * Library root slides its pager to it and then [consumeLibrarySectionRequest]s it, so a request
     * applies exactly once even if the Library is composed later (e.g. after a tab switch).
     */
    var librarySectionRequest: Pair<LibrarySection, Long>? by mutableStateOf(null)
        private set
    private var lastRequestId = 0L

    /**
     * Show the Library tab at [section]. A Library already on screen at its root keeps its entry
     * (and the state of every section) and slides to [section]; otherwise the stack restarts from a
     * `Library(section)` root. Either way the Library receives a one-off request for [section], so a
     * restored pager page never wins over the section the user asked for.
     */
    fun openLibrary(section: LibrarySection) {
        val onScreenAtRoot = currentTab == TopLevelTab.Library &&
            libraryStack.size == 1 && libraryStack.first() is Library
        if (!onScreenAtRoot) {
            libraryStack.clear()
            libraryStack.add(Library(section))
        }
        lastRequestId += 1
        librarySectionRequest = section to lastRequestId
        currentTab = TopLevelTab.Library
    }

    /** Marks the section request [id] as applied; a newer request is kept. */
    fun consumeLibrarySectionRequest(id: Long) {
        if (librarySectionRequest?.second == id) librarySectionRequest = null
    }

    /** Pops one destination (see [BackStackLogic.backAction]). The last back leaves to the system. */
    fun back() {
        when (BackStackLogic.backAction(currentTab, stacks)) {
            BackStackLogic.BackAction.PopCurrent -> stacks.getValue(currentTab).let { it.removeAt(it.lastIndex) }
            BackStackLogic.BackAction.GoToStartTab -> currentTab = BackStackLogic.startTab
            BackStackLogic.BackAction.Exit -> Unit
        }
    }
}

/**
 * A tap on Explore while Explore is selected. [mayOpenSearch]: at the root with no applied search
 * the tap opens the search form; after popping deeper destinations it only leaves the search.
 */
data class ExploreReselectRequest(val id: Long, val mayOpenSearch: Boolean)

@Composable
fun rememberAppNavigator(): AppNavigator {
    val explore = rememberNavBackStack(Explore)
    val library = rememberNavBackStack(Library())
    var savedTab by rememberSaveable { mutableStateOf(TopLevelTab.Explore.name) }
    val navigator = androidx.compose.runtime.remember(explore, library) {
        AppNavigator(explore, library, TopLevelTab.valueOf(savedTab))
    }
    // Keep the saveable copy of the tab in step with the navigator.
    savedTab = navigator.currentTab.name
    return navigator
}
