package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Hoisted state of the colour picker. Hue, saturation and value are the source of truth (not RGB),
 * so dragging through grey or black never loses the hue. [initial] is the colour the sheet opened
 * with (`null` = no colour); [reset] returns to it.
 */
@Stable
class ColorWheelState internal constructor(
    val initial: Int?,
    hue: Float,
    saturation: Float,
    value: Float,
    hasSelection: Boolean,
) {
    constructor(initial: Int?) : this(initial, 0f, 0f, 0f, initial != null) {
        seed(initial)
    }

    var hue: Float by mutableFloatStateOf(ColorMath.normaliseHue(hue)); private set
    var saturation: Float by mutableFloatStateOf(ColorMath.clamp01(saturation)); private set
    var value: Float by mutableFloatStateOf(ColorMath.clamp01(value)); private set

    /** False until the user picks a colour when the sheet opened with no colour. */
    var hasSelection: Boolean by mutableStateOf(hasSelection); private set

    /** Last provider match delivered by the resolver; kept until a newer one arrives. */
    var nearest: Int? by mutableStateOf(null); private set

    /** Current colour as `0xRRGGBB`. */
    val rgb: Int by derivedStateOf { ColorMath.hsvToRgb(this.hue, this.saturation, this.value) }

    /** True when the selection differs from what the sheet opened with. */
    val isModified: Boolean
        get() = if (initial == null) hasSelection else !hasSelection || rgb != initial

    private val query = MutableStateFlow<Int?>(null)

    init {
        publish()
    }

    private fun seed(rgb: Int?) {
        if (rgb == null) {
            hue = DEFAULT_HUE; saturation = DEFAULT_SATURATION; value = DEFAULT_VALUE
        } else {
            val hsv = ColorMath.rgbToHsv(rgb)
            hue = hsv.hue; saturation = hsv.saturation; value = hsv.value
        }
        publish()
    }

    private fun publish() {
        query.value = if (hasSelection) rgb else null
    }

    private fun touch() {
        hasSelection = true
        publish()
    }

    fun updateHue(degrees: Float) {
        hue = ColorMath.normaliseHue(degrees)
        touch()
    }

    fun updateSaturationAndValue(saturation: Float, value: Float) {
        this.saturation = ColorMath.clamp01(saturation)
        this.value = ColorMath.clamp01(value)
        touch()
    }

    fun updateSaturation(saturation: Float) = updateSaturationAndValue(saturation, value)

    fun updateValue(value: Float) = updateSaturationAndValue(saturation, value)

    fun stepHue(deltaDegrees: Float) = updateHue(hue + deltaDegrees)

    fun stepSaturation(delta: Float) = updateSaturation(saturation + delta)

    /**
     * Applies an externally entered colour (HEX field). Hue is kept when the colour has none
     * (grey, black), so the ring does not jump.
     */
    fun updateRgb(rgb: Int) {
        val clean = rgb and ColorMath.MAX_RGB
        if (hasSelection && clean == this.rgb) return
        val hsv = ColorMath.rgbToHsv(clean)
        if (hsv.saturation > 0f && hsv.value > 0f) hue = hsv.hue
        saturation = hsv.saturation
        value = hsv.value
        touch()
    }

    /** Restores the colour the sheet opened with (or "no colour"). */
    fun reset() {
        hasSelection = initial != null
        seed(initial)
    }

    /**
     * Feeds [resolver] with the current colour, debounced by [debounceMillis]: only the last colour
     * of a burst is resolved, and [nearest] keeps its previous value until the new match arrives.
     * Runs until cancelled. Local engine call only; never a network request.
     */
    suspend fun trackNearest(resolver: NearestColourResolver, debounceMillis: Long = NEAREST_DEBOUNCE_MS): Nothing {
        var first = true
        query.collectLatest { rgb ->
            if (rgb == null) {
                nearest = null
                return@collectLatest
            }
            if (!first) delay(debounceMillis)
            first = false
            try {
                nearest = resolver(rgb)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the previous match; the picked colour itself is unaffected.
            }
        }
        error("StateFlow collection never completes")
    }

    companion object {
        const val NEAREST_DEBOUNCE_MS: Long = 120L
        private const val DEFAULT_HUE = 220f
        private const val DEFAULT_SATURATION = 0.6f
        private const val DEFAULT_VALUE = 0.9f

        private const val NO_INITIAL = -1

        val Saver = listSaver<ColorWheelState, Any>(
            save = { listOf(it.initial ?: NO_INITIAL, it.hue, it.saturation, it.value, it.hasSelection) },
            restore = {
                ColorWheelState(
                    initial = (it[0] as Int).takeIf { v -> v != NO_INITIAL },
                    hue = it[1] as Float,
                    saturation = it[2] as Float,
                    value = it[3] as Float,
                    hasSelection = it[4] as Boolean,
                )
            },
        )
    }
}

@Composable
fun rememberColorWheelState(initial: Int?): ColorWheelState =
    rememberSaveable(initial, saver = ColorWheelState.Saver) { ColorWheelState(initial) }
