package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ThemeMode

@Composable
private fun PickerPreview(mode: ThemeMode, initial: Int?) {
    AppTheme(themeMode = mode) {
        Surface {
            ColorPickerContent(initial = initial, resolver = { it and 0xF8F8F8 }, onApply = {}, onCancel = {})
        }
    }
}

@Preview(name = "Light", widthDp = 412, heightDp = 915)
@Composable
private fun PickerLight() = PickerPreview(ThemeMode.Light, 0xEC679C)

@Preview(name = "Dark", widthDp = 412, heightDp = 915)
@Composable
private fun PickerDark() = PickerPreview(ThemeMode.Dark, 0xEC679C)

@Preview(name = "Compact 320 light", widthDp = 320, heightDp = 640)
@Composable
private fun PickerCompactLight() = PickerPreview(ThemeMode.Light, null)

@Preview(name = "Compact 320 dark", widthDp = 320, heightDp = 640)
@Composable
private fun PickerCompactDark() = PickerPreview(ThemeMode.Dark, 0x2E7D32)
