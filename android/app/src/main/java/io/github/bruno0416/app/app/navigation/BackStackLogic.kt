package io.github.bruno0416.app.app.navigation

import androidx.navigation3.runtime.NavKey

/**
 * Pure back-stack rules of the two-tab navigation, free of Compose so they are unit-tested.
 *
 * The display list given to `NavDisplay` is the start tab's stack, followed by the current tab's
 * stack when it is not the start tab. Back therefore pops the current stack, then returns to the
 * start tab, then leaves the app, and a tab switch is a normal push/pop for the host.
 */
object BackStackLogic {
    val startTab: TopLevelTab = TopLevelTab.Explore

    /** What a back press does. */
    sealed interface BackAction {
        /** Pop the top destination of the current tab. */
        data object PopCurrent : BackAction

        /** The current tab is at its root: go to the start tab. */
        data object GoToStartTab : BackAction

        /** Nothing left: let the system close the activity. */
        data object Exit : BackAction
    }

    fun display(current: TopLevelTab, stacks: Map<TopLevelTab, List<NavKey>>): List<NavKey> {
        val start = stacks.getValue(startTab)
        return if (current == startTab) start else start + stacks.getValue(current)
    }

    fun backAction(current: TopLevelTab, stacks: Map<TopLevelTab, List<NavKey>>): BackAction = when {
        stacks.getValue(current).size > 1 -> BackAction.PopCurrent
        current != startTab -> BackAction.GoToStartTab
        else -> BackAction.Exit
    }

    /** What tapping the bottom-bar item of the tab that is already selected does. */
    enum class ReselectAction {
        /** The search form is on top: keep it (and its draft) and focus its field again. */
        FocusSearch,

        /** Destinations sit above the root: pop back to the root and leave any applied search. */
        PopToRootAndLeaveSearch,

        /** At the root: the root decides (open the search form, or leave an applied search). */
        AtRoot,
    }

    /** Reselect of the tab whose back stack is [stack] (its root first). */
    fun reselectAction(stack: List<NavKey>): ReselectAction = when {
        stack.lastOrNull() is Search -> ReselectAction.FocusSearch
        stack.size > 1 -> ReselectAction.PopToRootAndLeaveSearch
        else -> ReselectAction.AtRoot
    }

    /** True when the top of the display list is a tab root (the bottom bar is shown). */
    fun isTabRoot(display: List<NavKey>): Boolean = display.lastOrNull()?.let { TopLevelTab.rootOf(it) != null } == true

    /** Role of a destination for transition and chrome decisions (set as entry metadata). */
    enum class EntryRole { TabRoot, Hero, Viewer, Plain }

    enum class TransitionKind { TabSwitch, HeroFade, ViewerPush, ViewerPop, Push, Pop }

    /**
     * Transition between two consecutive top destinations. Tab roots fade through; destinations
     * that run a hero (shared element or container) only fade, so the hero is the motion; others
     * use shared axis in the direction of travel. The wallpaper viewer ([EntryRole.Viewer]) owns its
     * motion (a progress-driven flight): the stack only keeps the source drawn below it on a pop.
     */
    fun transitionKind(from: EntryRole, to: EntryRole, isPop: Boolean): TransitionKind = when {
        from == EntryRole.TabRoot && to == EntryRole.TabRoot -> TransitionKind.TabSwitch
        (if (isPop) from else to) == EntryRole.Viewer ->
            if (isPop) TransitionKind.ViewerPop else TransitionKind.ViewerPush
        (if (isPop) from else to) == EntryRole.Hero -> TransitionKind.HeroFade
        isPop -> TransitionKind.Pop
        else -> TransitionKind.Push
    }
}
