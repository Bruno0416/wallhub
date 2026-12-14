package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.isReducedMotion
import io.github.bruno0416.motion.rememberMotionSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.min

/** Pure decisions of the swipe-up gesture, kept free of Compose so they are unit-tested. */
internal object SwipeUpRules {
    /** Net upward travel that opens on release. */
    val OpenDistance = 72.dp

    /** Upward release speed (per second) that opens even before [OpenDistance]. */
    val OpenVelocity = 1000.dp

    /** Largest finger-feedback translation of the image. */
    val MaxTranslation = 48.dp

    /** Fraction of the drag that the image follows: the resistance. */
    const val Resistance = 0.25f

    /**
     * Whether a release opens. [upwardDistancePx] and [upwardVelocityPxPerSec] are positive when
     * moving up; a downward or reversed drag therefore never opens.
     */
    fun shouldOpen(
        upwardDistancePx: Float,
        upwardVelocityPxPerSec: Float,
        distanceThresholdPx: Float,
        velocityThresholdPx: Float,
    ): Boolean {
        if (upwardDistancePx <= 0f) return false
        return upwardDistancePx >= distanceThresholdPx || upwardVelocityPxPerSec >= velocityThresholdPx
    }

    /** Upward image translation (px, positive) for a drag, with resistance and a cap. */
    fun feedbackPx(upwardDistancePx: Float, capPx: Float): Float =
        if (upwardDistancePx <= 0f) 0f else min(upwardDistancePx * Resistance, capPx)
}

/**
 * Finger feedback of [swipeUpToOpen]. Read [translationPx] inside a `graphicsLayer` block so
 * dragging never recomposes. Under reduced motion it stays 0 (no translation, no spring).
 */
@Stable
class SwipeUpState internal constructor(private val scope: CoroutineScope) {
    /** Current image translation in pixels (negative is up). */
    var translationPx by mutableFloatStateOf(0f)
        private set

    internal var springSpec: FiniteAnimationSpec<Float> = spring()
    internal var reducedMotion: Boolean = false
    private var job: Job? = null

    internal fun onDrag(upwardDistancePx: Float, capPx: Float) {
        if (reducedMotion) return
        job?.cancel()
        translationPx = -SwipeUpRules.feedbackPx(upwardDistancePx, capPx)
    }

    internal fun release() {
        job?.cancel()
        if (reducedMotion || translationPx == 0f) {
            translationPx = 0f
            return
        }
        job = scope.launch { animate(translationPx, 0f, animationSpec = springSpec) { value, _ -> translationPx = value } }
    }
}

@Composable
fun rememberSwipeUpState(): SwipeUpState {
    val scope = rememberCoroutineScope()
    val spec = rememberMotionSpec(MotionPreset.Smooth)
    val reduced = isReducedMotion()
    val state = remember(scope) { SwipeUpState(scope) }
    SideEffect {
        state.springSpec = spec.spatial<Float>()
        state.reducedMotion = reduced
    }
    return state
}

/**
 * Calls [onOpen] when the user drags up past [SwipeUpRules.OpenDistance] or flings up fast.
 * Down events are never consumed (taps and double taps still reach the child), and a down the
 * child already consumed still starts the detection; events are only
 * consumed after the vertical touch slop. Drags already consumed by a child (a zoomed pan, a
 * pinch) and mostly horizontal drags are ignored. Put it before the `graphicsLayer` that applies
 * [state] so the detector is not moved with the image.
 */
fun Modifier.swipeUpToOpen(state: SwipeUpState, enabled: Boolean, onOpen: () -> Unit): Modifier {
    return pointerInput(enabled, state) {
        if (!enabled) {
            state.release()
            return@pointerInput
        }
        val distanceThreshold = SwipeUpRules.OpenDistance.toPx()
        val velocityThreshold = SwipeUpRules.OpenVelocity.toPx()
        val cap = SwipeUpRules.MaxTranslation.toPx()
        awaitEachGesture {
            // The zoomable child consumes the down for its tap detection: accept it anyway. A
            // consumed move (a zoomed pan, a pinch) still cancels the slop detection below.
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var total = 0f
            val slopChange = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                // Only an upward start is ours; a downward drag is left unconsumed.
                if (overSlop < 0f) {
                    change.consume()
                    total += overSlop
                }
            } ?: return@awaitEachGesture
            if (total >= 0f) return@awaitEachGesture
            tracker.addPosition(slopChange.uptimeMillis, slopChange.position)
            state.onDrag(-total, cap)
            val finished = verticalDrag(slopChange.id) { change ->
                total += change.positionChange().y
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                state.onDrag(-total, cap)
            }
            val open = finished && SwipeUpRules.shouldOpen(
                upwardDistancePx = -total,
                upwardVelocityPxPerSec = -tracker.calculateVelocity().y,
                distanceThresholdPx = distanceThreshold,
                velocityThresholdPx = velocityThreshold,
            )
            state.release()
            if (open) onOpen()
        }
    }
}
