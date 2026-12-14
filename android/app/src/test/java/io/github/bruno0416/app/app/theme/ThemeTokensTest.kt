package io.github.bruno0416.app.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import io.github.bruno0416.app.core.model.ThemeMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Token values must equal the approved Figma export (copy in `src/test/resources/design`). */
class ThemeTokensTest {
    private val variables: JsonObject = Json.parseToJsonElement(
        checkNotNull(javaClass.getResourceAsStream("/design/figma-variables.json")) { "fixture missing" }
            .bufferedReader().readText(),
    ).jsonObject

    private fun hex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)

    private fun ColorScheme.byRole(): Map<String, Color> = mapOf(
        "primary" to primary, "onPrimary" to onPrimary,
        "primaryContainer" to primaryContainer, "onPrimaryContainer" to onPrimaryContainer,
        "inversePrimary" to inversePrimary,
        "secondary" to secondary, "onSecondary" to onSecondary,
        "secondaryContainer" to secondaryContainer, "onSecondaryContainer" to onSecondaryContainer,
        "tertiary" to tertiary, "onTertiary" to onTertiary,
        "tertiaryContainer" to tertiaryContainer, "onTertiaryContainer" to onTertiaryContainer,
        "error" to error, "onError" to onError,
        "errorContainer" to errorContainer, "onErrorContainer" to onErrorContainer,
        "surface" to surface, "onSurface" to onSurface, "onSurfaceVariant" to onSurfaceVariant,
        "surfaceContainerLowest" to surfaceContainerLowest, "surfaceContainerLow" to surfaceContainerLow,
        "surfaceContainer" to surfaceContainer, "surfaceContainerHigh" to surfaceContainerHigh,
        "surfaceContainerHighest" to surfaceContainerHighest,
        "surfaceDim" to surfaceDim, "surfaceBright" to surfaceBright,
        "inverseSurface" to inverseSurface, "onInverseSurface" to inverseOnSurface,
        "outline" to outline, "outlineVariant" to outlineVariant, "scrim" to scrim,
    )

    private fun AppColors.byRole(): Map<String, Color> = mapOf(
        "success" to success, "successContainer" to successContainer, "onSuccessContainer" to onSuccessContainer,
        "warning" to warning, "warningContainer" to warningContainer, "onWarningContainer" to onWarningContainer,
        "info" to info, "infoContainer" to infoContainer, "onInfoContainer" to onInfoContainer,
        "onImage" to onImage, "imageScrim" to imageScrim,
        "selected" to selected, "onSelected" to onSelected, "focused" to focused,
        "disabled" to disabled, "pressed" to pressed, "scrim" to scrim,
        "skeleton" to skeleton, "shimmer" to shimmer,
    )

    @Test
    fun colorsEqualFigmaVariables() {
        val colorVars = variables.getValue("Color").jsonObject
        val light = AppPalette.lightScheme.byRole() + AppColors.Light.byRole().mapKeys { it.key }
        val dark = AppPalette.darkScheme.byRole() + AppColors.Dark.byRole().mapKeys { it.key }
        var checked = 0
        for ((name, value) in colorVars) {
            val role = name.substringAfter('/')
            val modes = value.jsonObject
            // `scrim` exists twice (surface/scrim and interaction/scrim) with identical values.
            assertEquals("$name light", modes.getValue("Light").jsonPrimitive.content.uppercase(), hex(light.getValue(role)))
            assertEquals("$name dark", modes.getValue("Dark").jsonPrimitive.content.uppercase(), hex(dark.getValue(role)))
            checked++
        }
        assertEquals(51, checked)
    }

    @Test
    fun dimensionsEqualFigmaVariables() {
        val actual: Map<String, Dp> = mapOf(
            "space/2" to Dimens.space2, "space/4" to Dimens.space4, "space/8" to Dimens.space8,
            "space/12" to Dimens.space12, "space/16" to Dimens.space16, "space/20" to Dimens.space20,
            "space/24" to Dimens.space24, "space/28" to Dimens.space28, "space/32" to Dimens.space32,
            "space/40" to Dimens.space40, "space/48" to Dimens.space48, "space/56" to Dimens.space56,
            "space/64" to Dimens.space64,
            "margin/screen" to Dimens.screenMargin,
            "grid/gutter-comfortable" to Dimens.gutterComfortable,
            "grid/gutter-standard" to Dimens.gutterStandard,
            "grid/gutter-compact" to Dimens.gutterCompact,
            "radius/xs" to Radii.xs, "radius/sm" to Radii.sm, "radius/md" to Radii.md, "radius/lg" to Radii.lg,
            "radius/lg-increased" to Radii.lgIncreased, "radius/xl" to Radii.xl,
            "radius/xl-increased" to Radii.xlIncreased, "radius/xxl" to Radii.xxl,
            "radius/group-outer" to Radii.groupOuter, "radius/group-inner" to Radii.groupInner,
            "size/touch-target" to Dimens.touchTarget, "size/icon" to Dimens.icon,
            "size/icon-small" to Dimens.iconSmall, "size/list-item" to Dimens.listItemMinHeight,
            "size/button" to Dimens.buttonHeight, "size/search-bar" to Dimens.searchBarHeight,
        )
        val dims = variables.getValue("Dimension").jsonObject
        for ((name, value) in dims) {
            if (name == "radius/full") continue // 999 = fully rounded, mapped to CircleShape
            val expected = (value as JsonPrimitive).content.toFloat()
            assertEquals(name, expected, actual.getValue(name).value, 0f)
        }
        assertEquals(dims.size - 1, actual.size)
    }

    @Test
    fun resolveDarkThemeFollowsModeOrSystem() {
        assertTrue(resolveDarkTheme(ThemeMode.System, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.System, systemDark = false))
        assertFalse(resolveDarkTheme(ThemeMode.Light, systemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.Dark, systemDark = false))
    }

    @Test
    fun dynamicColorNeedsApi31() {
        assertFalse(supportsDynamicColor(29))
        assertFalse(supportsDynamicColor(30))
        assertTrue(supportsDynamicColor(31))
        assertTrue(supportsDynamicColor(36))
    }

    @Test
    fun groupPositionsMapFromIndexAndCount() {
        assertEquals(GroupPosition.Single, GroupPosition.of(0, 1))
        assertEquals(GroupPosition.First, GroupPosition.of(0, 3))
        assertEquals(GroupPosition.Middle, GroupPosition.of(1, 3))
        assertEquals(GroupPosition.Last, GroupPosition.of(2, 3))
        assertEquals(GroupPosition.Last, GroupPosition.of(1, 2))
    }
}
