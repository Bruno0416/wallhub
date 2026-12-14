package io.github.bruno0416.app.shared.colorpicker

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** A point in the wheel's pixel space. */
data class WheelPoint(val x: Float, val y: Float)

enum class WheelRegion { Ring, Square, None }

/**
 * Geometry of the picker control: an outer hue ring with an inner saturation/value square.
 * Hue 0 (red) is at 3 o'clock and grows clockwise, matching a Compose sweep gradient.
 * Pure Kotlin (pixels in, values out) so the drag mapping is unit-testable.
 */
class WheelGeometry(val size: Float, val ringThickness: Float, val gap: Float) {
    val centre: Float = size / 2f
    val outerRadius: Float = size / 2f
    val innerRadius: Float = (outerRadius - ringThickness).coerceAtLeast(0f)
    val ringMidRadius: Float = outerRadius - ringThickness / 2f

    /** Half the side of the square, sized to fit inside the ring with [gap] to spare. */
    val squareHalf: Float = ((innerRadius - gap) / SQRT2).coerceAtLeast(0f)
    val squareSide: Float = squareHalf * 2f
    private val squareLeft: Float = centre - squareHalf

    /** Which control a press at ([x], [y]) belongs to; [slop] widens both targets. */
    fun regionAt(x: Float, y: Float, slop: Float = 0f): WheelRegion {
        val dx = x - centre
        val dy = y - centre
        val reach = squareHalf + slop
        if (kotlin.math.abs(dx) <= reach && kotlin.math.abs(dy) <= reach) return WheelRegion.Square
        return if (hypot(dx, dy) <= outerRadius + slop) WheelRegion.Ring else WheelRegion.None
    }

    /** Hue under the pointer; depends only on the angle, so dragging outside the ring still works. */
    fun hueAt(x: Float, y: Float): Float {
        val degrees = Math.toDegrees(atan2((y - centre).toDouble(), (x - centre).toDouble())).toFloat()
        return ColorMath.normaliseHue(degrees)
    }

    /** Saturation (x axis, 0 at the left edge) clamped to the square. */
    fun saturationAt(x: Float): Float =
        if (squareSide <= 0f) 0f else ColorMath.clamp01((x - squareLeft) / squareSide)

    /** Value (y axis, 1 at the top edge) clamped to the square. */
    fun valueAt(y: Float): Float =
        if (squareSide <= 0f) 0f else 1f - ColorMath.clamp01((y - squareLeft) / squareSide)

    fun huePoint(hue: Float): WheelPoint {
        val a = Math.toRadians(ColorMath.normaliseHue(hue).toDouble())
        return WheelPoint(centre + (ringMidRadius * cos(a)).toFloat(), centre + (ringMidRadius * sin(a)).toFloat())
    }

    fun squarePoint(saturation: Float, value: Float): WheelPoint = WheelPoint(
        squareLeft + ColorMath.clamp01(saturation) * squareSide,
        squareLeft + (1f - ColorMath.clamp01(value)) * squareSide,
    )

    private companion object {
        val SQRT2 = sqrt(2f)
    }
}
