package io.github.bruno0416.app.features.details

import io.github.bruno0416.app.features.details.presentation.state.OriginalState
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerTags
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerImageShownKey
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerLayer
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerLayerKey
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerZoomKey
import io.github.bruno0416.app.features.details.presentation.widgets.WallpaperViewer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** D-06: double tap zooms, the first Back resets the zoom, the second Back leaves. */
class WallpaperViewerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private val summary = WallpaperSummary(
        key = WallpaperKey("wallhaven", "0x1a2b"),
        width = 3840,
        height = 2160,
        fileSize = null,
        mime = "image/png",
        category = WallpaperCategory.General,
        rating = ContentRating.Safe,
        thumbUrl = "https://invalid.test/t.jpg",
        previewUrl = "https://invalid.test/p.jpg",
        originalUrl = "https://invalid.test/o.png",
        pageUrl = "https://provider.test/w/0x1a2b",
    )

    /** A real local original: Telephoto zooms only once an image is displayed. */
    private fun localOriginal(): String {
        val file = java.io.File(rule.activity.cacheDir, "viewer-test-original.png")
        val bitmap = android.graphics.Bitmap.createBitmap(384, 216, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(40, 90, 160))
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private fun setUp() {
        val originalPath = localOriginal()
        rule.setContent {
            AppTheme {
                // Registered before the viewer's handler, so it only runs when the viewer lets Back through.
                BackHandler { calls += "back" }
                Box(Modifier.fillMaxSize()) {
                    WallpaperViewer(
                        summary = summary,
                        contentDescription = "wallpaper",
                        onTap = { calls += "tap" },
                        onState = {},
                        original = OriginalState.Ready(originalPath),
                    )
                }
            }
        }
    }

    private fun zoom(): Float =
        rule.onNodeWithTag(ViewerTags.Viewer).fetchSemanticsNode().config[ViewerZoomKey]

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun awaitZoom(matches: (Float) -> Boolean) = rule.waitUntil(5_000) { matches(zoom()) }

    /** Waits for the zoomable layer to draw the original (gestures apply from then on), then double taps. */
    private fun zoomIn() {
        rule.waitUntil(10_000) {
            rule.onNodeWithTag(ViewerTags.Viewer).fetchSemanticsNode().config[ViewerImageShownKey]
        }
        rule.onNodeWithTag(ViewerTags.Viewer).performTouchInput { doubleClick() }
        awaitZoom { it > 1.5f }
    }

    @Test fun doubleTapZoomsIn() {
        setUp()
        awaitZoom { it == 1f }
        zoomIn()
        assertEquals(emptyList<String>(), calls)
    }

    private fun layer(): ViewerLayer =
        rule.onNodeWithTag(ViewerTags.Viewer).fetchSemanticsNode().config[ViewerLayerKey]

    /** Invariant: once the original is the visible resource, zoom and Back never bring a worse one back. */
    @Test fun theOriginalBecomesTheVisibleLayerAndStays() {
        setUp()
        rule.waitUntil(10_000) { layer() == ViewerLayer.Original }
        zoomIn()
        assertEquals(ViewerLayer.Original, layer())
        pressBack()
        awaitZoom { it == 1f }
        assertEquals(ViewerLayer.Original, layer())
    }

    @Test fun backResetsTheZoomFirstAndLeavesOnTheSecondBack() {
        setUp()
        zoomIn()

        pressBack()
        awaitZoom { it == 1f }
        assertEquals("the first Back only resets the zoom", emptyList<String>(), calls)

        pressBack()
        assertEquals(listOf("back"), calls)
    }
}
