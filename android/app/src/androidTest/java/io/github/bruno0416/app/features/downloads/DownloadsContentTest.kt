package io.github.bruno0416.app.features.downloads

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.downloads.groupDownloads
import io.github.bruno0416.app.features.downloads.presentation.screens.DownloadsActions
import io.github.bruno0416.app.features.downloads.presentation.screens.DownloadsContent
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsUiState
import io.github.bruno0416.app.features.downloads.presentation.widgets.DownloadsTags
import io.github.bruno0416.app.shared.formatting.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DownloadsContentTest {
    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun str(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun record(id: Long, state: DownloadState, done: Long = 0, total: Long? = null, error: ErrorKind? = null, uri: String? = null) =
        DownloadRecord(
            id = id,
            summary = WallpaperSummary(
                key = WallpaperKey("wallhaven", "w$id"),
                width = 3840,
                height = 2160,
                fileSize = 6_400_000,
                mime = "image/jpeg",
                rating = ContentRating.Safe,
                thumbUrl = "https://invalid.test/t$id.jpg",
                previewUrl = "https://invalid.test/p$id.jpg",
                originalUrl = "https://invalid.test/o$id.jpg",
                pageUrl = "https://provider.test/w/$id",
            ),
            state = state,
            bytesDone = done,
            bytesTotal = total,
            displayName = "w$id.jpg",
            mime = "image/jpeg",
            contentUri = uri,
            error = error,
            createdAt = id,
            updatedAt = id,
        )

    private fun actions(explore: Boolean = true) = DownloadsActions(
        onOpenWallpaper = { calls += "wallpaper:${it.id}" },
        onCancel = { calls += "cancel:${it.id}" },
        onRetry = { calls += "retry:${it.id}" },
        onOpenFile = { calls += "open:${it.id}" },
        onDownloadAgain = { calls += "again:${it.id}" },
        onRemove = { calls += "remove:${it.id}" },
        onRemoveFromList = { calls += "list:${it.id}" },
        onDeleteFile = { calls += "delete:${it.id}" },
        onToggleFavourite = { calls += "favourite:${it.id}" },
        onDismissDialog = { calls += "dismiss" },
        onRefresh = { calls += "refresh" },
        onReload = { calls += "reload" },
        onExplore = if (explore) ({ calls += "explore" }) else null,
    )

    private fun show(state: DownloadsUiState, actions: DownloadsActions = actions()) {
        rule.setContent {
            AppTheme { DownloadsContent(state, actions, PaddingValues(0.dp)) }
        }
    }

    private val mixed = listOf(
        record(1, DownloadState.Running, done = 3_800_000, total = 6_100_000),
        record(2, DownloadState.Queued),
        record(3, DownloadState.Failed, error = ErrorKind.Offline),
        record(4, DownloadState.Missing),
        record(5, DownloadState.Completed, uri = "content://media/5"),
    )

    private fun loaded(records: List<DownloadRecord>, dialog: DownloadRecord? = null) =
        DownloadsUiState(loading = false, groups = groupDownloads(records), removeDialogFor = dialog, savableProviders = setOf("wallhaven"))

    @Test
    fun groupsAppearInProgressNeedsAttentionDone() {
        show(loaded(mixed))

        rule.onNodeWithText(str(R.string.downloads_section_in_progress)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_section_needs_attention)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_section_done)).assertIsDisplayed()
    }

    @Test
    fun rowsExplainTheirStateInWords() {
        show(loaded(mixed))

        rule.onNodeWithText("Wallhaven · " + str(R.string.downloads_progress, formatFileSize(3_800_000), formatFileSize(6_100_000))).assertIsDisplayed()
        rule.onNodeWithText("Wallhaven · " + str(R.string.downloads_error_offline)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_missing_hint)).assertIsDisplayed()
    }

    @Test
    fun primaryActionsFollowTheState() {
        show(loaded(mixed))

        rule.onNodeWithTag(DownloadsTags.primary(1)).performClick() // cancel
        rule.onNodeWithTag(DownloadsTags.primary(3)).performClick() // retry
        rule.onNodeWithTag(DownloadsTags.primary(4)).performClick() // download again
        rule.onNodeWithTag(DownloadsTags.primary(5)).performClick() // open

        assertEquals(listOf("cancel:1", "retry:3", "again:4", "open:5"), calls)
    }

    @Test
    fun tappingARowOpensTheWallpaperDetail() {
        show(loaded(mixed))

        rule.onNodeWithTag(DownloadsTags.row(5)).performClick()

        assertEquals(listOf("wallpaper:5"), calls)
    }

    @Test
    fun overflowRemoveCallsRemove() {
        show(loaded(mixed))

        rule.onNodeWithTag(DownloadsTags.more(3)).performClick()
        rule.onNodeWithText(str(R.string.downloads_action_remove)).performClick()

        assertEquals(listOf("remove:3"), calls)
    }

    @Test
    fun removeDialogOffersRemoveFromListAndDeleteFile() {
        val done = record(5, DownloadState.Completed, uri = "content://media/5")
        show(loaded(listOf(done), dialog = done))

        rule.onNodeWithTag(DownloadsTags.Dialog).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_action_remove)).performClick()
        rule.onNodeWithText(str(R.string.downloads_action_delete_file)).performClick()
        rule.onNodeWithText(str(R.string.common_cancel)).performClick()

        assertEquals(listOf("list:5", "delete:5", "dismiss"), calls)
    }

    @Test
    fun emptyStateOffersExplore() {
        show(DownloadsUiState(loading = false))

        rule.onNodeWithTag(DownloadsTags.Empty).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.downloads_empty_action)).performClick()

        assertEquals(listOf("explore"), calls)
    }

    @Test
    fun loadErrorOffersRetry() {
        show(DownloadsUiState(loading = false, loadFailed = true))

        rule.onNodeWithText(str(R.string.downloads_load_error_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.common_retry)).performClick()

        assertEquals(listOf("reload"), calls)
    }
}
