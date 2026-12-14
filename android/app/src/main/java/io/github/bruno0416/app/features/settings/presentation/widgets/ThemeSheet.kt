package io.github.bruno0416.app.features.settings.presentation.widgets

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppPalette
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.app.theme.supportsDynamicColor
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.SheetHeader
import io.github.bruno0416.app.shared.components.SwitchSpec

const val DeviceColorsRowTag = "device-colors-row"
const val DevicePaletteTag = "device-palette"

/**
 * Content of the Theme sheet: System / Light / Dark cards, then, on Android 12 and later
 * ([sdkInt] 31+), the "Use device colours" switch with a preview of the device palette. [sdkInt]
 * is injected so the row can be tested for older devices.
 */
@Composable
fun ThemeSheetContent(
    theme: ThemePreference,
    deviceColors: Boolean,
    sdkInt: Int,
    onTheme: (ThemePreference) -> Unit,
    onDeviceColors: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val deviceColorsAvailable = supportsDynamicColor(sdkInt)
    Column(modifier = modifier.fillMaxWidth().padding(bottom = Dimens.space24)) {
        SheetHeader(title = stringResource(R.string.settings_theme_title), showDragHandle = false)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ThemePreference.entries.forEach { option ->
                ThemeCard(option, selected = option == theme, onClick = { onTheme(option) })
            }
        }
        if (deviceColorsAvailable) {
            ExpressiveListSection(
                title = null,
                modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8).testTag(DeviceColorsRowTag),
            ) {
                item(
                    headline = resources.getString(R.string.settings_device_colors_title),
                    supporting = resources.getString(R.string.settings_device_colors_body),
                    leadingIcon = SettingsRowIcons.DeviceColours,
                    switch = SwitchSpec(deviceColors, onDeviceColors),
                )
            }
            if (deviceColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                DevicePalettePreview(theme, modifier = Modifier.padding(horizontal = Dimens.screenMargin))
            }
        }
        Text(
            text = stringResource(
                if (deviceColorsAvailable) R.string.settings_theme_footer else R.string.settings_theme_footer_no_device_colors,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12),
        )
    }
}

@Composable
private fun ThemeCard(option: ThemePreference, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(option.labelRes())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(Radii.lg))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("theme-card-${option.name}")
            .padding(Dimens.space8),
    ) {
        Box(
            modifier = Modifier
                .size(width = 76.dp, height = 152.dp)
                .clip(RoundedCornerShape(Radii.md))
                .border(
                    BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    RoundedCornerShape(Radii.md),
                ),
        ) {
            when (option) {
                ThemePreference.Light -> MiniPhone(AppPalette.lightScheme, Modifier.fillMaxSize())
                ThemePreference.Dark -> MiniPhone(AppPalette.darkScheme, Modifier.fillMaxSize())
                ThemePreference.System -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { MiniPhone(AppPalette.lightScheme, Modifier.fillMaxSize()) }
                    Box(Modifier.weight(1f).fillMaxHeight()) { MiniPhone(AppPalette.darkScheme, Modifier.fillMaxSize()) }
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Dimens.space8),
        )
    }
}

/** A tiny stand-in for a screen drawn with the colours of [scheme]. */
@Composable
private fun MiniPhone(scheme: ColorScheme, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(scheme.surface).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(scheme.surfaceContainerHighest))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp)).background(scheme.primaryContainer))
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp)).background(scheme.secondaryContainer))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp)).background(scheme.tertiaryContainer))
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp)).background(scheme.primary))
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun DevicePalettePreview(theme: ThemePreference, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = when (theme) {
        ThemePreference.System -> isSystemInDarkTheme()
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }
    val colors = remember(dark) {
        val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        listOf(scheme.primary, scheme.primaryContainer, scheme.tertiary, scheme.secondaryContainer)
    }
    Surface(
        shape = RoundedCornerShape(Radii.md),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth().testTag(DevicePaletteTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.space16, vertical = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_device_palette),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                colors.forEach { Box(Modifier.size(Dimens.space24).clip(CircleShape).background(it)) }
            }
            Box(Modifier.width(Dimens.space4))
        }
    }
}

fun ThemePreference.labelRes(): Int = when (this) {
    ThemePreference.System -> R.string.settings_theme_system
    ThemePreference.Light -> R.string.settings_theme_light
    ThemePreference.Dark -> R.string.settings_theme_dark
}
