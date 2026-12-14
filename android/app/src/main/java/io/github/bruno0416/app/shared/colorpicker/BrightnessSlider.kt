package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import kotlin.math.roundToInt

/**
 * Brightness (value) slider, a real Material [Slider] kept in sync with the square's vertical axis.
 * The track runs from black to the current hue/saturation at full brightness.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrightnessSlider(state: ColorWheelState, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.colors_brightness)
    val percent = (state.value * 100).roundToInt()
    val stateText = stringResource(R.string.colors_state_brightness, percent)
    val slider = remember { SliderState(value = state.value) }
    // Keep the slider in sync with the square's vertical axis (and the HEX field).
    SideEffect { if (slider.value != state.value) slider.value = state.value }
    Slider(
        state = slider,
        onValueChange = {
            slider.value = it
            state.updateValue(it)
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(ColorPickerTags.Brightness)
            .semantics {
                contentDescription = label
                stateDescription = stateText
            },
        track = {
            // No colour yet: a neutral ramp instead of a tint nobody chose.
            val full = if (state.hasSelection) {
                Color(0xFF000000.toInt() or ColorMath.hsvToRgb(state.hue, state.saturation, 1f))
            } else {
                Color.White
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(Dimens.space24)
                    .background(Brush.horizontalGradient(listOf(Color.Black, full)), CircleShape)
                    .border(BorderStroke(1.dp, Color.Black.copy(alpha = 0.2f)), CircleShape),
            )
        },
        thumb = {
            if (state.hasSelection) {
                Box(
                    Modifier
                        .size(Dimens.space32)
                        .background(Color(0xFF000000.toInt() or state.rgb), CircleShape)
                        .border(BorderStroke(3.dp, Color.White), CircleShape)
                        .border(BorderStroke(1.dp, Color.Black.copy(alpha = 0.35f)), CircleShape),
                )
            } else {
                Box(Modifier.size(Dimens.space32))
            }
        },
    )
}
