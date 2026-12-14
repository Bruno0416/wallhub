package io.github.bruno0416.app.app.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import io.github.bruno0416.app.app.navigation.BackStackLogic.EntryRole
import io.github.bruno0416.app.app.navigation.BackStackLogic.TransitionKind
import io.github.bruno0416.motion.LocalSharedTransitionScope
import io.github.bruno0416.motion.MotionNavigation
import io.github.bruno0416.motion.MotionTokens
import io.github.bruno0416.motion.ProvideHeroVisibility
import io.github.bruno0416.motion.SharedAxis
import io.github.bruno0416.motion.isReducedMotion

/**
 * The Navigation 3 host: one `NavDisplay` over the display stack of [AppNavigator], per-entry
 * saveable state, ViewModel store and hero scope, and the app's transitions. Must be placed inside
 * a `MotionSharedLayout`.
 */
@Composable
fun AppNavHost(
    navigator: AppNavigator,
    entries: AppEntryEnvironment,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = isReducedMotion()
    val sharedScope = LocalSharedTransitionScope.current
    val provider = entryProvider<NavKey> { appEntries(entries) }
    val heroScope = remember {
        NavEntryDecorator<NavKey>(decorate = { entry ->
            ProvideHeroVisibility(LocalNavAnimatedContentScope.current) { entry.Content() }
        })
    }

    fun transition(scope: androidx.compose.animation.AnimatedContentTransitionScope<Scene<NavKey>>, isPop: Boolean): ContentTransform {
        val from = scope.initialState.roleOfTop()
        val to = scope.targetState.roleOfTop()
        return when (BackStackLogic.transitionKind(from, to, isPop)) {
            TransitionKind.TabSwitch -> MotionNavigation.fadeThrough(reducedMotion)
            TransitionKind.HeroFade -> HeroFade
            TransitionKind.ViewerPush -> viewerPush(reducedMotion)
            TransitionKind.ViewerPop -> viewerPop(reducedMotion)
            TransitionKind.Push -> MotionNavigation.sharedAxis(SharedAxis.X, forward = true, reducedMotion = reducedMotion)
            TransitionKind.Pop -> MotionNavigation.sharedAxis(SharedAxis.X, forward = false, reducedMotion = reducedMotion)
        }
    }

    // Each tab stack is decorated on its own: an entry keeps its saved state and ViewModels while
    // it stays in its stack, even when that stack is hidden (Library while Explore is shown). A
    // single decorated display stack would clear the hidden tab's state on every tab switch.
    val exploreEntries = rememberDecoratedNavEntries(
        backStack = navigator.stackOf(TopLevelTab.Explore),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
            heroScope,
        ),
        entryProvider = provider,
    )
    val libraryEntries = rememberDecoratedNavEntries(
        backStack = navigator.stackOf(TopLevelTab.Library),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
            heroScope,
        ),
        entryProvider = provider,
    )
    val displayed = if (navigator.currentTab == TopLevelTab.Explore) exploreEntries else exploreEntries + libraryEntries

    NavDisplay(
        entries = displayed,
        modifier = modifier,
        onBack = navigator::back,
        sharedTransitionScope = sharedScope,
        transitionSpec = { transition(this, isPop = false) },
        popTransitionSpec = { transition(this, isPop = true) },
        predictivePopTransitionSpec = { _ ->
            if (BackStackLogic.transitionKind(initialState.roleOfTop(), targetState.roleOfTop(), isPop = true) ==
                TransitionKind.ViewerPop
            ) {
                viewerPop(reducedMotion)
            } else {
                MotionNavigation.predictivePop(reducedMotion)
            }
        },
    )
}

/** Entry metadata of the wallpaper viewer (flies by itself, see [EntryRole.Viewer]). */
internal val ViewerRole: Map<String, Any> = mapOf(ENTRY_ROLE to EntryRole.Viewer)

private val HeroFade: ContentTransform =
    fadeIn(tween(MotionTokens.Duration.Short)) togetherWith fadeOut(tween(MotionTokens.Duration.Short))

/**
 * Holds the outgoing scene for the length of the viewer's own flight without drawing anything
 * different: `ExitTransition.KeepUntilTransitionsFinished` is internal to Compose, so the public
 * equivalent is a fade to full alpha (a no-op visually) that lasts as long as the flight.
 */
private fun holdFor(reducedMotion: Boolean): ExitTransition {
    // Same duration as the viewer flight, so the source stays drawn until the flight lands.
    val millis = if (reducedMotion) MotionTokens.Transition.ReducedHero else MotionTokens.Transition.ViewerFlight
    return fadeOut(tween(millis, easing = LinearEasing), targetAlpha = 1f)
}

/**
 * The viewer flies by itself (see `sharedImageFlight`): nothing enters or exits visually. The
 * outgoing scene is kept until the viewer's own transition finishes.
 */
private fun viewerPush(reducedMotion: Boolean): ContentTransform =
    ContentTransform(EnterTransition.None, holdFor(reducedMotion))

/** Pop and predictive pop: the source (target content) stays drawn below the viewer. */
private fun viewerPop(reducedMotion: Boolean): ContentTransform =
    ContentTransform(EnterTransition.None, holdFor(reducedMotion), targetContentZIndex = -1f)

private fun Scene<NavKey>.roleOfTop(): EntryRole =
    entries.lastOrNull()?.metadata?.get(ENTRY_ROLE) as? EntryRole ?: EntryRole.Plain
