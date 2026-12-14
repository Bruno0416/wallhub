package io.github.bruno0416.app.features.details

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.screens.DetailCallbacks
import io.github.bruno0416.app.features.details.presentation.screens.DetailContent
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.state.MetadataState
import io.github.bruno0416.app.features.details.presentation.widgets.DetailTags
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerTags
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.DownloadUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.search.testCaps

class DetailContentTest {
    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    private val summary = WallpaperSummary(
        key = WallpaperKey("wallhaven", "0x1a2b"),
        width = 3840,
        height = 2160,
        fileSize = 6_400_000,
        mime = "image/png",
        category = WallpaperCategory.General,
        rating = ContentRating.Safe,
        thumbUrl = "https://invalid.test/t.jpg",
        previewUrl = "https://invalid.test/p.jpg",
        originalUrl = "https://invalid.test/o.png",
        pageUrl = "https://provider.test/w/0x1a2b",
        colors = listOf(0x663300, 0xD2691E),
        views = 12_400,
        favorites = 842,
    )

    private fun tapImage() = rule.onNodeWithTag(ViewerTags.Viewer).performTouchInput { click(percentOffset(0.5f, 0.3f)) }

    private fun count(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun str(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun callbacks() = DetailCallbacks(
        onBack = { calls += "back" },
        onToggleFavourite = { calls += "favourite"; true },
        onDownloadClick = { calls += "download" },
        onCancelDownload = { calls += "cancel" },
        onOpenSource = { calls += "source:${it ?: "page"}" },
        onCopyLink = { calls += "copy" },
        onRetryMetadata = { calls += "retry-metadata" },
        onOpenTag = { calls += "tag:$it" },
    )

    private fun show(state: DetailUiState) {
        rule.setContent {
            AppTheme {
                DetailContent(
                    state = state,
                    callbacks = callbacks(),
                    snackbarHostState = SnackbarHostState(),
                    collectionSheet = { _, dismiss ->
                        Text("collection-sheet")
                        TextButton(onClick = dismiss) { Text("close-sheet") }
                    },
                )
            }
        }
    }

    private fun base(
        favourite: Boolean = false,
        download: DownloadUi = DownloadUi.Idle,
        metadata: MetadataState = MetadataState.Loaded(WallpaperDetail(summary, listOf(Tag("1", "desert", null, ContentRating.Safe)))),
        access: DownloadAuthorization = DownloadAuthorization.Authorized,
        target: WallpaperSummary = summary,
    ) = DetailUiState(
        target,
        favourite = favourite,
        metadata = metadata,
        download = download,
        provider = provider(access),
        providerResolved = true,
    )

    /** The wallpaper's provider as listed by the engine, with the download authorisation of its terms. */
    private fun provider(access: DownloadAuthorization) = ProviderInfo(
        descriptor = ProviderDescriptor(
            id = "wallhaven",
            displayName = "Wallhaven",
            websiteUrl = "https://wallhaven.cc",
            auth = AuthMode.OptionalApiKey,
            capabilities = testCaps().copy(download = access),
        ),
        hasCredential = false,
    )

    @Test
    fun aProviderPendingPermissionOffersItsPageInsteadOfTheDownload() {
        show(base(access = DownloadAuthorization.PendingPermission))

        rule.onNodeWithTag(DetailTags.Download).assertDoesNotExist()
        rule.onNodeWithTag(DetailTags.DownloadBlockedReason)
            .assertTextContains(str(R.string.details_download_pending_permission))
        // The accessible name contains the visible label "Open page" (WCAG 2.5.3) and the provider.
        rule.onNodeWithTag(DetailTags.OpenSource).assertContentDescriptionEquals(str(R.string.details_open_page_on, "Wallhaven"))
        assertTrue(str(R.string.details_open_page_on, "Wallhaven").startsWith(str(R.string.details_open_page)))
        rule.onNodeWithTag(DetailTags.OpenSource).performClick()
        rule.onNodeWithTag(DetailTags.Favourite).performClick()

        assertEquals(listOf("source:page", "favourite"), calls)
    }

    @Test
    fun aDisplayOnlyProviderSaysSo() {
        show(base(access = DownloadAuthorization.DisplayOnly))

        rule.onNodeWithTag(DetailTags.Download).assertDoesNotExist()
        rule.onNodeWithTag(DetailTags.DownloadBlockedReason).assertTextContains(str(R.string.details_download_display_only))
    }

    @Test
    fun anUnknownSizeShowsNoResolution() {
        show(base(target = summary.copy(width = 0, height = 0)))

        rule.onNodeWithText("General").assertIsDisplayed()
        rule.onNodeWithText("0 × 0", substring = true).assertDoesNotExist()
    }

    @Test
    fun captionShowsResolutionAndCategory() {
        show(base())

        rule.onNodeWithTag(DetailTags.Caption).assertIsDisplayed()
        rule.onNodeWithText("3840 × 2160 · General").assertIsDisplayed()
    }

    @Test
    fun toolbarActionsInvokeTheirCallbacks() {
        show(base())

        rule.onNodeWithTag(DetailTags.Back).performClick()
        rule.onNodeWithTag(DetailTags.Favourite).performClick()
        rule.onNodeWithTag(DetailTags.Download).performClick()

        assertEquals(listOf("back", "favourite", "download"), calls)
    }

    @Test
    fun favouriteButtonIsAnUncheckedToggleNamedFavourite() {
        show(base(favourite = false))
        rule.onNodeWithTag(DetailTags.Favourite)
            .assertContentDescriptionEquals(str(R.string.common_cd_favourite))
            .assertIsOff()
    }

    @Test
    fun favouriteButtonOfAFavouriteIsCheckedUnderTheSameName() {
        show(base(favourite = true))
        rule.onNodeWithTag(DetailTags.Favourite)
            .assertContentDescriptionEquals(str(R.string.common_cd_favourite))
            .assertIsOn()
    }

    @Test
    fun collectionButtonShowsTheSlotAndDismisses() {
        show(base())

        rule.onNodeWithTag(DetailTags.Collection).performClick()
        rule.onNodeWithText("collection-sheet").assertIsDisplayed()
        rule.onNodeWithText("close-sheet").performClick()
        rule.onNodeWithText("collection-sheet").assertDoesNotExist()
    }

    @Test
    fun infoSheetListsFactsColoursTagsAndProviderLinks() {
        show(base())

        rule.onNodeWithTag(DetailTags.Info).performClick()

        rule.onNodeWithText(str(R.string.details_info)).assertIsDisplayed()
        rule.onNodeWithText("3840 × 2160").assertIsDisplayed()
        rule.onNodeWithText("PNG · 6.1 MB").assertIsDisplayed()
        rule.onNodeWithText("desert").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.details_open_source, "Wallhaven")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.details_copy_link)).performClick()
        assertTrue("copy" in calls)
    }

    @Test
    fun infoSheetShowsMetadataErrorAndRetries() {
        show(base(metadata = MetadataState.Failed(ErrorKind.Offline)))

        rule.onNodeWithTag(DetailTags.Info).performClick()
        rule.onNodeWithText(str(R.string.details_metadata_error)).assertIsDisplayed()
        rule.onNodeWithTag(DetailTags.Retry).performClick()

        assertEquals(listOf("retry-metadata"), calls)
    }

    @Test
    fun downloadingShowsPercentAndTapCancels() {
        show(base(download = DownloadUi(DownloadPhase.Downloading, progress = 0.62f, percent = 62)))

        rule.onNodeWithContentDescription(
            str(R.string.details_downloading_cd, 62) + ". " + str(R.string.details_download_cancel),
        ).assertIsDisplayed()
        rule.onNodeWithTag(DetailTags.Download).performClick()

        assertEquals(listOf("cancel"), calls)
    }

    @Test
    fun completedOffersOpen() {
        show(base(download = DownloadUi(DownloadPhase.Completed)))

        rule.onNode(hasContentDescription(str(R.string.details_download_open_cd))).assertIsDisplayed()
        rule.onNodeWithTag(DetailTags.Download).performClick()

        assertEquals(listOf("download"), calls)
    }

    @Test
    fun failedShowsReasonAndRetry() {
        show(base(download = DownloadUi(DownloadPhase.Failed, error = ErrorKind.InsufficientSpace)))

        rule.onNode(hasText(str(R.string.details_download_failed, str(R.string.downloads_error_insufficient_space)))).assertIsDisplayed()
        rule.onNodeWithTag(DetailTags.Download).assertTextContains(str(R.string.details_download_retry))
    }

    @Test
    fun savingIsNotInteractive() {
        show(base(download = DownloadUi(DownloadPhase.Saving)))

        rule.onNodeWithText(str(R.string.details_download_saving)).assertIsDisplayed()
    }

    @Test
    fun tappingTheImageHidesAndRestoresTheChrome() {
        show(base())
        rule.onNodeWithTag(DetailTags.Toolbar).assertIsDisplayed()

        // Tap away from the centre, where the unreachable-image error message sits in this test.
        tapImage()
        rule.waitUntil(5_000) { count(DetailTags.Toolbar) == 0 }

        tapImage()
        rule.waitUntil(5_000) { count(DetailTags.Toolbar) == 1 }
    }

    @Test
    fun unreachableImageShowsErrorWithRetry() {
        show(base())

        rule.waitUntil(10_000) { count(DetailTags.ImageError) == 1 }
        rule.onNodeWithText(str(R.string.details_image_error)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.common_retry)).assertIsDisplayed()
    }

    @Test
    fun aRetiredProviderExplainsTheMissingImageWithoutRetry() {
        // Resolved, but no longer in the provider list: its images are never fetched again.
        show(base().copy(provider = null, originName = "NexWall"))

        rule.waitUntil(10_000) { count(DetailTags.ImageError) == 1 }
        rule.onNodeWithText(str(R.string.details_image_unavailable_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.details_image_unavailable_body, "NexWall", str(R.string.app_name))).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.details_image_error)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.common_retry)).assertDoesNotExist()
        // The provider's page stays one tap away.
        rule.onNodeWithTag(DetailTags.OpenSource).assertContentDescriptionEquals(str(R.string.details_open_page_on, "NexWall"))
    }
}
