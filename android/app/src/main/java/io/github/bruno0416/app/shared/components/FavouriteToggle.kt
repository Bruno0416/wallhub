package io.github.bruno0416.app.shared.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.isReducedMotion
import io.github.bruno0416.motion.rememberMotionSpec

/*
 * The favourite heart, shared by every surface that shows one (grid tiles over pictures and the
 * Wallpaper Detail toolbar). Geometry, colour and motion live here once:
 *
 * - One container for both states. Over a picture it is a blurred translucent glass tinted with the
 *   theme surface (`favouriteButtonGlass`, no border, never an opaque disc); on a surface (the detail
 *   toolbar) there is no container at all. Only the heart changes.
 * - Off: Fluent Regular heart in `colorScheme.onSurfaceVariant` (the glass keeps it at 3:1 on any
 *   picture). On: Fluent Filled heart, entirely `AppColors.favourite` (fixed, never dynamic), with no
 *   outline of another colour around it. State is never told by colour alone: outline versus filled
 *   glyph.
 * - Both glyphs share ONE box of a fixed size and crossfade only during an accepted tap; at rest only
 *   the glyph of the current state is composed, so two hearts are never drawn on top of each other.
 * - Motion follows the user's accepted tap only (see [FavouriteTapFeedbackState]): adding plays a
 *   press, a spring peak and a settle; removing a short discreet dip. A value that changes because
 *   data loaded, a tile was recycled or state was restored snaps without any motion. Reduced motion:
 *   no scale at all and an instant icon swap.
 */

/** Diameter of the visible circle of the toggle (the touch target is [Dimens.touchTarget]). */
internal val FavouriteContainerSize: Dp = 40.dp

/**
 * Accessible name of every favourite toggle: one stable name ("Favourite"); TalkBack announces the
 * on/off state from the toggleable semantics, so the name never changes with the state.
 */
@StringRes
internal val FavouriteToggleLabelRes: Int = R.string.common_cd_favourite

/** Scale the heart presses down to when the user adds a favourite. */
internal const val FAVOURITE_ADD_PRESS = 0.88f

/** Peak scale of the "added" beat. */
internal const val FAVOURITE_ADD_PEAK = 1.18f

/** Scale of the discreet dip when the user removes a favourite (no overshoot). */
internal const val FAVOURITE_REMOVE_DIP = 0.92f

/** Which beat an accepted tap plays. */
internal enum class FavouriteBeat { Added, Removed }

/** One step of a beat: the scale to reach and the motion-library spring that reaches it. */
internal data class FavouriteBeatStep(val scale: Float, val preset: MotionPreset)

/**
 * Steps of [beat], played in order from the current scale; empty under reduced motion (nothing
 * scales). Added: press to [FAVOURITE_ADD_PRESS], spring up to [FAVOURITE_ADD_PEAK], settle at 1.
 * Removed: dip to [FAVOURITE_REMOVE_DIP] and back to 1 with the critically damped spring.
 */
internal fun favouriteBeatSteps(beat: FavouriteBeat, reducedMotion: Boolean): List<FavouriteBeatStep> = when {
    reducedMotion -> emptyList()
    beat == FavouriteBeat.Added -> listOf(
        FavouriteBeatStep(FAVOURITE_ADD_PRESS, MotionPreset.Snappy),
        FavouriteBeatStep(FAVOURITE_ADD_PEAK, MotionPreset.Snappy),
        FavouriteBeatStep(1f, MotionPreset.Smooth),
    )
    else -> listOf(
        FavouriteBeatStep(FAVOURITE_REMOVE_DIP, MotionPreset.Snappy),
        FavouriteBeatStep(1f, MotionPreset.Snappy),
    )
}

/**
 * Whether the heart crossfades to [checked] (otherwise it snaps): only when the change is the one the
 * user just asked for ([tapTarget]) and motion is not reduced. Loads, recycling, restores and
 * rollbacks after a failed save snap.
 */
internal fun favouriteFillAnimates(checked: Boolean, tapTarget: Boolean?, reducedMotion: Boolean): Boolean =
    !reducedMotion && tapTarget == checked

/** Haptic for a favourite change: the platform's toggle-on / toggle-off ticks. */
internal fun favouriteHapticType(checked: Boolean): HapticFeedbackType =
    if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff

/** Feedback of one tap on a favourite toggle: the haptic tick and the beat. */
internal data class FavouriteTapFeedback(val haptic: HapticFeedbackType, val beat: FavouriteBeat)

/**
 * Feedback for a tap asking for [next], or null when the screen did not [accept] the tap (an
 * earlier change is still saving): an ignored tap is silent and still.
 */
internal fun favouriteTapFeedback(next: Boolean, accepted: Boolean): FavouriteTapFeedback? =
    if (accepted) FavouriteTapFeedback(favouriteHapticType(next), if (next) FavouriteBeat.Added else FavouriteBeat.Removed) else null

/**
 * Tap feedback of a favourite toggle. Beat, crossfade and haptic come from the user's accepted tap,
 * never from the value changing: a favourite that turns on because data arrived (the stored state
 * loading, a refresh, a recycled tile) neither moves nor buzzes.
 */
@Stable
class FavouriteTapFeedbackState internal constructor(private val haptics: HapticFeedback) {
    /** Changes once per accepted tap; drives the beat. */
    var beatKey: Int by mutableIntStateOf(0)
        private set

    /** Beat of the last accepted tap. */
    internal var beat: FavouriteBeat = FavouriteBeat.Added
        private set

    /** Value the last accepted tap asked for, until the heart shows it (then null again). */
    internal var tapTarget: Boolean? = null

    /** Plays the feedback of a tap towards [next] that the screen [accepted]. */
    fun onTap(next: Boolean, accepted: Boolean) {
        val feedback = favouriteTapFeedback(next, accepted) ?: return
        haptics.performHapticFeedback(feedback.haptic)
        beat = feedback.beat
        tapTarget = next
        beatKey++
    }
}

/** The [FavouriteTapFeedbackState] of one toggle, remembered. */
@Composable
fun rememberFavouriteTapFeedback(): FavouriteTapFeedbackState {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { FavouriteTapFeedbackState(haptics) }
}

/**
 * The favourite toggle of every screen.
 *
 * - [hazeState] set: the toggle floats over a picture (grid tiles); its container is the blurred
 *   theme-surface glass ([favouriteButtonGlass]).
 * - [hazeState] null: the toggle sits on a surface (the detail toolbar); no container.
 *
 * In both the off heart is `onSurfaceVariant` and the on heart is entirely `AppColors.favourite`.
 *
 * Both share one geometry: a [Dimens.touchTarget] (48 dp) touch target centred on a
 * [FavouriteContainerSize] (40 dp) circle. Stateless: [checked] comes from the screen's ViewModel
 * (single source of truth, optimistic with rollback); a tap asks for the opposite value through
 * [onCheckedChange], which returns whether the screen accepted it. Exposed to accessibility as a
 * checkbox with the stable name "Favourite"; TalkBack reads its state.
 */
@Composable
fun FavouriteToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(FavouriteToggleLabelRes)
    val feedback = rememberFavouriteTapFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val overImage = hazeState != null
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .size(Dimens.touchTarget)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = FavouriteContainerSize / 2),
                role = Role.Checkbox,
                onValueChange = { next -> feedback.onTap(next, accepted = onCheckedChange(next)) },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(FavouriteContainerSize)
                .then(if (hazeState != null) Modifier.favouriteButtonGlass(hazeState) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            FavouriteHeart(
                checked = checked,
                feedback = feedback,
                size = if (overImage) Dimens.iconSmall else Dimens.icon,
                outline = outline,
                fill = AppTheme.colors.favourite,
            )
        }
    }
}

/**
 * The heart glyph: outline when off, filled when on, at a constant [size]. During the crossfade of an
 * accepted tap both glyphs are composed; at rest only the current one is ([favouriteGlyphsAt]).
 * Decorative: the toggle that holds it carries the semantics.
 */
@Composable
private fun FavouriteHeart(
    checked: Boolean,
    feedback: FavouriteTapFeedbackState,
    size: Dp,
    outline: Color,
    fill: Color,
) {
    val reduced = isReducedMotion()
    val progress = rememberFavouriteFill(checked, feedback, reduced)
    val scale = rememberFavouriteBeat(feedback, reduced)
    // Recomposes only when a glyph appears or goes, not on every frame of the crossfade.
    val glyphs by remember(progress) { derivedStateOf { favouriteGlyphsAt(progress.value) } }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                val s = scale.value
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        // A glyph composed alone draws fully: between a snap of the value and the recomposition that
        // swaps the glyphs, the old glyph stays for that frame instead of fading out to nothing.
        val crossfading = glyphs.outline && glyphs.filled
        if (glyphs.outline) {
            Icon(
                imageVector = AppIcons.Favourite.regular,
                contentDescription = null,
                tint = outline,
                modifier = Modifier.size(size).testTag(FavouriteTags.Outline).graphicsLayer { alpha = if (crossfading) 1f - progress.value else 1f },
            )
        }
        if (glyphs.filled) {
            Icon(
                imageVector = AppIcons.Favourite.filled,
                contentDescription = null,
                tint = fill,
                modifier = Modifier.size(size).testTag(FavouriteTags.Filled).graphicsLayer { alpha = if (crossfading) progress.value else 1f },
            )
        }
    }
}

/** Test tags of the heart glyphs (decorative; tests check that only one is composed at rest). */
internal object FavouriteTags {
    const val Outline = "favourite.glyph.outline"
    const val Filled = "favourite.glyph.filled"
}

/** Which heart glyphs are composed at a fill [progress] (0 = outline only, 1 = filled only). */
internal data class FavouriteGlyphs(val outline: Boolean, val filled: Boolean)

/** Glyphs composed at [progress]: only the outline at 0, only the fill at 1, both in between. */
internal fun favouriteGlyphsAt(progress: Float): FavouriteGlyphs = FavouriteGlyphs(outline = progress < 1f, filled = progress > 0f)

/**
 * Fill progress (0 = outline, 1 = filled). It starts at the current value (no animation on first
 * composition) and crossfades with the motion library's effects tween only for the change the user
 * just asked for ([favouriteFillAnimates]); every other change snaps.
 */
@Composable
private fun rememberFavouriteFill(
    checked: Boolean,
    feedback: FavouriteTapFeedbackState,
    reduced: Boolean,
): Animatable<Float, AnimationVector1D> {
    val spec = rememberMotionSpec(MotionPreset.Smooth)
    val fill = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        val animate = favouriteFillAnimates(checked, feedback.tapTarget, reduced)
        feedback.tapTarget = null
        if (animate) fill.animateTo(target, spec.effects()) else fill.snapTo(target)
    }
    return fill
}

/**
 * Scale of the heart: 1 at rest; on each accepted tap ([FavouriteTapFeedbackState.beatKey]) it plays
 * [favouriteBeatSteps] with the motion library's springs. A new tap mid-beat restarts from the
 * current scale. Never on first composition, never under reduced motion.
 */
@Composable
private fun rememberFavouriteBeat(
    feedback: FavouriteTapFeedbackState,
    reduced: Boolean,
): Animatable<Float, AnimationVector1D> {
    val snappy = rememberMotionSpec(MotionPreset.Snappy)
    val smooth = rememberMotionSpec(MotionPreset.Smooth)
    val scale = remember { Animatable(1f) }
    val key = feedback.beatKey
    val last = remember { intArrayOf(key) }
    LaunchedEffect(key) {
        if (last[0] == key) return@LaunchedEffect
        last[0] = key
        val steps = favouriteBeatSteps(feedback.beat, reduced)
        if (steps.isEmpty()) scale.snapTo(1f)
        steps.forEach { step ->
            val spec = if (step.preset == MotionPreset.Snappy) snappy else smooth
            scale.animateTo(step.scale, spec.spatial())
        }
    }
    return scale
}
