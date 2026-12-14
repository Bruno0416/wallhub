package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R

/** Localised colour family of [rgb] (`0xRRGGBB`), e.g. "Blue". */
@Composable
fun colourFamilyName(rgb: Int): String = stringResource(ColorMath.family(ColorMath.rgbToHsv(rgb)).labelRes())

/** Spoken description of a colour for TalkBack: family and HEX, e.g. "Blue, #0099CC". */
@Composable
fun colourDescription(rgb: Int): String =
    stringResource(R.string.colors_description, colourFamilyName(rgb), ColorMath.formatHex(rgb))

/** Opaque Compose colour of a `0xRRGGBB` value. */
fun rgbToColor(rgb: Int): Color = Color(OPAQUE or (rgb and ColorMath.MAX_RGB))

/** Black or white, whichever reads better on [background] (marks drawn over a swatch). */
fun contentColourOn(background: Color): Color = if (background.luminance() > HALF) Color.Black else Color.White

private const val OPAQUE = 0xFF000000.toInt()
private const val HALF = 0.5f
