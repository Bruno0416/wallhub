package io.github.bruno0416.app.shared.components.menu

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The menu rows reach their callbacks; the save explanation confirms or dismisses. */
class WallpaperMenuSheetTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private val summary = WallpaperSummary(
        key = WallpaperKey("wallhaven", "0x1a2b"),
        width = 1080,
        height = 1920,
        rating = ContentRating.Safe,
        thumbUrl = "https://invalid.test/t.jpg",
        previewUrl = "https://invalid.test/p.jpg",
        originalUrl = "https://invalid.test/o.png",
        pageUrl = "https://provider.test/w/0x1a2b",
    )

    @Test
    fun everyRowCallsItsAction() {
        rule.setContent {
            AppTheme {
                WallpaperMenuSheet(
                    summary = summary,
                    providerName = "Wallhaven",
                    isFavourite = false,
                    actions = WallpaperMenuActions(
                        onOpen = { calls += "open" },
                        onToggleFavourite = { calls += "favourite" },
                        onAddToCollection = { calls += "collection" },
                        onSave = { calls += "save" },
                        onShare = { calls += "share" },
                        onCopyLink = { calls += "copy" },
                        onOpenSite = { calls += "site" },
                    ),
                    onDismiss = {},
                )
            }
        }
        listOf(
            WallpaperMenuTags.Open, WallpaperMenuTags.Favourite, WallpaperMenuTags.Collection, WallpaperMenuTags.Save,
            WallpaperMenuTags.Share, WallpaperMenuTags.CopyLink, WallpaperMenuTags.OpenSite,
        ).forEach { rule.onNodeWithTag(it).performClick() }
        assertEquals(listOf("open", "favourite", "collection", "save", "share", "copy", "site"), calls)
    }

    @Test
    fun saveExplanationConfirmsAndDismisses() {
        rule.setContent {
            AppTheme {
                SaveExplanationSheet(
                    providerName = "Wallhaven",
                    onConfirm = { calls += "confirm" },
                    onDismiss = { calls += "dismiss" },
                )
            }
        }
        rule.onNodeWithTag(SaveExplanationTags.Dismiss).performClick()
        rule.onNodeWithTag(SaveExplanationTags.Confirm).performClick()
        assertEquals(listOf("dismiss", "confirm"), calls)
    }
}
