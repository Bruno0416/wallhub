package io.github.bruno0416.app.shared.colorpicker

import androidx.annotation.StringRes
import io.github.bruno0416.app.R

@StringRes
internal fun ColourFamily.labelRes(): Int = when (this) {
    ColourFamily.Red -> R.string.colors_family_red
    ColourFamily.Orange -> R.string.colors_family_orange
    ColourFamily.Yellow -> R.string.colors_family_yellow
    ColourFamily.Green -> R.string.colors_family_green
    ColourFamily.Cyan -> R.string.colors_family_cyan
    ColourFamily.Blue -> R.string.colors_family_blue
    ColourFamily.Purple -> R.string.colors_family_purple
    ColourFamily.Pink -> R.string.colors_family_pink
    ColourFamily.White -> R.string.colors_family_white
    ColourFamily.Grey -> R.string.colors_family_grey
    ColourFamily.Black -> R.string.colors_family_black
}
