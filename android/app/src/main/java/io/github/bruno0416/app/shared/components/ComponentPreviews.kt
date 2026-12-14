package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ThemeMode

@Preview(name = "Tile light", showBackground = true)
@Composable
private fun TilePreviewLight() = TilePreview(ThemeMode.Light)

@Preview(name = "Tile dark", showBackground = true)
@Composable
private fun TilePreviewDark() = TilePreview(ThemeMode.Dark)

@Composable
private fun TilePreview(mode: ThemeMode) {
    AppTheme(themeMode = mode) {
        Surface {
            Row(Modifier.padding(Dimens.screenMargin), horizontalArrangement = Arrangement.spacedBy(Dimens.gutterComfortable)) {
                Column(Modifier.width(160.dp), verticalArrangement = Arrangement.spacedBy(Dimens.gutterComfortable)) {
                    WallpaperTile(width = 1080, height = 2160, onClick = {}, favourite = FavouriteState(false) { true }) { PreviewImage() }
                    WallpaperTile(width = 1920, height = 1080, onClick = {}, selected = true) { PreviewImage() }
                }
                Column(Modifier.width(160.dp), verticalArrangement = Arrangement.spacedBy(Dimens.gutterComfortable)) {
                    WallpaperTile(width = 1080, height = 1920, onClick = {}, favourite = FavouriteState(true) { true }, badge = "Wallhaven") { PreviewImage() }
                }
            }
        }
    }
}

@Composable
private fun PreviewImage() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF3A5A8C), Color(0xFFE8A24A)))),
    )
}

@Preview(name = "Grouped list light", showBackground = true)
@Composable
private fun GroupedListPreviewLight() = GroupedListPreview(ThemeMode.Light)

@Preview(name = "Grouped list dark", showBackground = true)
@Composable
private fun GroupedListPreviewDark() = GroupedListPreview(ThemeMode.Dark)

@Composable
private fun GroupedListPreview(mode: ThemeMode) {
    AppTheme(themeMode = mode) {
        Surface {
            Column(Modifier.padding(horizontal = Dimens.screenMargin)) {
                ExpressiveListSection(title = "Appearance") {
                    item(
                        headline = "Theme",
                        supporting = "Follows your phone",
                        leadingIcon = AppIcons.Theme,
                        onClick = {},
                        trailing = { GroupedListTrailingValue("System") },
                    )
                    item(
                        headline = "Remember searches",
                        supporting = "Shows recent searches in Search",
                        leadingIcon = AppIcons.History,
                        switch = SwitchSpec(checked = true, onCheckedChange = {}),
                    )
                    item(
                        headline = "Wallhaven",
                        supporting = "API key not set",
                        leadingIcon = AppIcons.Provider,
                        onClick = {},
                        trailing = { GroupedListTrailingIcon(AppIcons.ChevronRight.regular) },
                    )
                }
            }
        }
    }
}
