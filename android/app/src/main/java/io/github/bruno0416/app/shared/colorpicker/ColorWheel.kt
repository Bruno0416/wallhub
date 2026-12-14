package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.bruno0416.app.R
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberMotionRole
import kotlin.math.floor
import kotlin.math.roundToInt

/** Test tags of the picker parts. */
object ColorPickerTags {
    const val Ring = "colour_ring"
    const val Square = "colour_square"
    const val Brightness = "colour_brightness"
    const val YourColour = "colour_yours"
    const val SearchUses = "colour_search_uses"
    const val HexRow = "colour_hex_row"
    const val HexField = "colour_hex_field"
    const val Reset = "colour_reset"
    const val Cancel = "colour_cancel"
    const val Apply = "colour_apply"
}

private val RingThickness = 32.dp
private val RingSquareGap = 8.dp
private val SquareCorner = 16.dp
private val ThumbRadius = 14.dp
private val MaxWheelSize = 280.dp
private val TouchSlop = 8.dp
private const val HUE_SNAP_DEGREES = 30f

/** Scale of the thumb being dragged. */
private const val ACTIVE_THUMB_SCALE = 1.25f
private const val HUE_STEP = 10f
private const val SATURATION_STEP = 0.05f

private val HueStops = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

private enum class Drag { None, Ring, Square }

/**
 * Hue ring with the saturation/value square inside it. Both respond continuously to dragging and
 * tapping; dragging outside clamps (the ring follows the angle, the square clamps to its edges).
 */
@Composable
fun ColorWheel(state: ColorWheelState, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val wheelSize = min(min(maxWidth, maxHeight), MaxWheelSize)
        val density = LocalDensity.current
        val geometry = remember(wheelSize, density) {
            with(density) { WheelGeometry(wheelSize.toPx(), RingThickness.toPx(), RingSquareGap.toPx()) }
        }
        var active by remember { mutableStateOf(Drag.None) }
        val haptics = LocalHapticFeedback.current
        val slopPx = with(density) { TouchSlop.toPx() }

        // The grabbed thumb grows and settles with the Gesture motion role (a barely visible
        // overshoot; it snaps under reduced motion).
        val thumbMotion = rememberMotionRole(MotionRole.Gesture)
        val ringThumbScale by animateFloatAsState(
            targetValue = if (active == Drag.Ring) ACTIVE_THUMB_SCALE else 1f,
            animationSpec = thumbMotion.spatial(),
            label = "ringThumbScale",
        )
        val squareThumbScale by animateFloatAsState(
            targetValue = if (active == Drag.Square) ACTIVE_THUMB_SCALE else 1f,
            animationSpec = thumbMotion.spatial(),
            label = "squareThumbScale",
        )

        val ringBrush = Modifier.drawWithCache {
            val centre = Offset(size.width / 2f, size.height / 2f)
            val brush = Brush.sweepGradient(HueStops, centre)
            val thickness = geometry.ringThickness
            val stroke = Stroke(width = thickness)
            val radius = geometry.ringMidRadius
            onDrawBehind { drawCircle(brush = brush, radius = radius, center = centre, style = stroke) }
        }
        // Reads the hue inside the cache block: the two gradients are rebuilt only when the hue changes.
        val squareBrush = Modifier.drawWithCache {
            val hueColour = Color(0xFF000000.toInt() or ColorMath.hueColour(state.hue))
            val left = geometry.centre - geometry.squareHalf
            val side = geometry.squareSide
            val horizontal = Brush.horizontalGradient(listOf(Color.White, hueColour), startX = left, endX = left + side)
            val vertical = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = left, endY = left + side)
            val corner = CornerRadius(SquareCorner.toPx())
            onDrawBehind {
                drawRoundRect(horizontal, Offset(left, left), Size(side, side), corner)
                drawRoundRect(vertical, Offset(left, left), Size(side, side), corner)
            }
        }
        val thumbs = Modifier.drawWithCache {
            val r = ThumbRadius.toPx()
            val border = 3.dp.toPx()
            val outline = 1.dp.toPx()
            onDrawBehind {
                fun thumb(p: Offset, fill: Color, scale: Float) {
                    val radius = r * scale
                    drawCircle(Color.Black.copy(alpha = 0.35f), radius + outline, p)
                    drawCircle(Color.White, radius, p)
                    drawCircle(fill, radius - border, p)
                }
                // Without a colour the preview shows "—": no thumbs either.
                if (!state.hasSelection) return@onDrawBehind
                val hp = geometry.huePoint(state.hue)
                thumb(Offset(hp.x, hp.y), Color(0xFF000000.toInt() or ColorMath.hueColour(state.hue)), ringThumbScale)
                val sp = geometry.squarePoint(state.saturation, state.value)
                thumb(Offset(sp.x, sp.y), Color(0xFF000000.toInt() or state.rgb), squareThumbScale)
            }
        }

        Box(
            modifier = Modifier
                .size(wheelSize)
                .then(ringBrush)
                .then(squareBrush)
                .then(thumbs)
                .pointerInput(geometry) {
                    wheelGestures(
                        geometry = geometry,
                        slop = slopPx,
                        state = state,
                        onActive = { active = it },
                        onPressStart = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                        onHueSnap = { haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) },
                    )
                },
        ) {
            RingSemantics(state, wheelSize)
            SquareSemantics(state, geometry, density.run { geometry.squareSide.toDp() })
        }
    }
}

@Composable
private fun RingSemantics(state: ColorWheelState, size: Dp) {
    val label = stringResource(R.string.colors_cd_ring)
    val family = familyName(state)
    val degrees = state.hue.roundToInt() % 360
    val stateText = stringResource(R.string.colors_state_hue, family, degrees)
    val up = stringResource(R.string.colors_action_hue_up)
    val down = stringResource(R.string.colors_action_hue_down)
    Box(
        Modifier
            .size(size)
            .testTag(ColorPickerTags.Ring)
            .semantics {
                contentDescription = label
                stateDescription = stateText
                progressBarRangeInfo = ProgressBarRangeInfo(state.hue, 0f..360f)
                setProgress { target -> state.updateHue(target); true }
                customActions = listOf(
                    CustomAccessibilityAction(up) { state.stepHue(HUE_STEP); true },
                    CustomAccessibilityAction(down) { state.stepHue(-HUE_STEP); true },
                )
            },
    )
}

@Composable
private fun SquareSemantics(state: ColorWheelState, geometry: WheelGeometry, side: Dp) {
    val label = stringResource(R.string.colors_cd_square)
    val stateText = stringResource(
        R.string.colors_state_square,
        (state.saturation * 100).roundToInt(),
        (state.value * 100).roundToInt(),
    )
    val up = stringResource(R.string.colors_action_saturation_up)
    val down = stringResource(R.string.colors_action_saturation_down)
    val offset = with(LocalDensity.current) { ((geometry.size - geometry.squareSide) / 2f).toDp() }
    Box(
        Modifier
            .offset(offset, offset)
            .size(side)
            .testTag(ColorPickerTags.Square)
            .semantics {
                contentDescription = label
                stateDescription = stateText
                progressBarRangeInfo = ProgressBarRangeInfo(state.saturation, 0f..1f)
                setProgress { target -> state.updateSaturation(target); true }
                customActions = listOf(
                    CustomAccessibilityAction(up) { state.stepSaturation(SATURATION_STEP); true },
                    CustomAccessibilityAction(down) { state.stepSaturation(-SATURATION_STEP); true },
                )
            },
    )
}

@Composable
internal fun familyName(state: ColorWheelState): String {
    val family = ColorMath.family(Hsv(state.hue, state.saturation, state.value))
    return stringResource(family.labelRes())
}

private suspend fun PointerInputScope.wheelGestures(
    geometry: WheelGeometry,
    slop: Float,
    state: ColorWheelState,
    onActive: (Drag) -> Unit,
    onPressStart: () -> Unit,
    onHueSnap: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val mode = when (geometry.regionAt(down.position.x, down.position.y, slop)) {
            WheelRegion.Square -> Drag.Square
            WheelRegion.Ring -> Drag.Ring
            WheelRegion.None -> return@awaitEachGesture
        }
        onActive(mode)
        onPressStart()
        var lastSector = floor(state.hue / HUE_SNAP_DEGREES).toInt()
        fun apply(p: Offset) {
            if (mode == Drag.Ring) {
                state.updateHue(geometry.hueAt(p.x, p.y))
                val sector = floor(state.hue / HUE_SNAP_DEGREES).toInt()
                if (sector != lastSector) {
                    lastSector = sector
                    onHueSnap()
                }
            } else {
                state.updateSaturationAndValue(geometry.saturationAt(p.x), geometry.valueAt(p.y))
            }
        }
        apply(down.position)
        down.consume()
        drag(down.id) { change ->
            apply(change.position)
            change.consume()
        }
        onActive(Drag.None)
    }
}
