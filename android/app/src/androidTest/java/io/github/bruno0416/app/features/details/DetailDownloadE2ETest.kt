package io.github.bruno0416.app.features.details

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.App
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.image.LocalEngineImageLoader
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.features.details.presentation.screens.WallpaperDetailRoute
import io.github.bruno0416.app.features.details.presentation.widgets.DetailTags
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Real end-to-end check of the detail screen against the live provider: opens one wallpaper,
 * downloads its original once through the engine, publishes it to MediaStore and shows "Open".
 * Needs network, so it only runs with `-e e2e true` (it is skipped otherwise).
 * Screenshots go to the app's external files dir (`detail-*.png`).
 */
class DetailDownloadE2ETest {
    @get:Rule val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private fun shot(name: String) {
        val dir = context.getExternalFilesDir(null)!!
        File(dir, "$name.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun downloadsOneOriginalIntoTheGallery() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("e2e") == "true")
        val container = (context.applicationContext as App).container
        val summary = runBlocking {
            val api = container.engineApi()
            val handle = api.feedOpen("wallhaven", "e2e", SearchQuery())
            val page = api.feedNextPage(handle.feedId, handle.generation)
            api.feedClose(handle.feedId)
            // The smallest original keeps the transfer short.
            page.items.filter { it.fileSize != null }.minByOrNull { it.fileSize!! } ?: page.items.first()
        }

        rule.setContent {
            CompositionLocalProvider(LocalEngineImageLoader provides container.imageLoader) {
                AppTheme {
                    WallpaperDetailRoute(
                        summary = summary,
                        heroOrigin = "",
                        onBack = {},
                        collectionSheet = { _, _ -> },
                    )
                }
            }
        }
        rule.waitUntil(30_000) { rule.onAllNodesWithTagCount(DetailTags.Toolbar) == 1 }
        Thread.sleep(4_000) // let the preview decode
        shot("detail-idle")

        rule.onNodeWithTag(DetailTags.Download).performClick()
        // A fresh install explains the first save; confirm it to start the download.
        val confirm = context.getString(R.string.save_explain_confirm)
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(confirm) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText(confirm) and hasClickAction())[0].performClick()
        rule.waitUntil(120_000) {
            rule.onAllNodes(hasContentDescription(context.getString(R.string.details_download_open_cd))).fetchSemanticsNodes().isNotEmpty()
        }
        shot("detail-downloaded")

        val names = mutableListOf<String>()
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH),
            "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
            arrayOf("%${summary.key.externalId}%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                names += c.getString(1) + "@" + c.getString(2)
                assertTrue(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)).toString().isNotEmpty())
            }
        }
        File(context.getExternalFilesDir(null)!!, "e2e-mediastore.txt").writeText(names.joinToString("\n"))
        assertTrue("published file not found in MediaStore for ${summary.key.externalId}", names.isNotEmpty())
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size
}
