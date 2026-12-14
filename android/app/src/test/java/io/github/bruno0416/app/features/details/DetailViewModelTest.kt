package io.github.bruno0416.app.features.details

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.DuplicateHint
import io.github.bruno0416.app.core.model.DuplicateSource
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.features.library.FakePreferences
import io.github.bruno0416.app.shared.components.menu.FirstSaveGate
import io.github.bruno0416.app.features.details.presentation.state.OriginalState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FitResult
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ClipboardHelper
import io.github.bruno0416.app.core.platform.ExternalLinks
import io.github.bruno0416.app.features.details.domain.DetailRepository
import io.github.bruno0416.app.features.details.presentation.state.DetailEvent
import io.github.bruno0416.app.features.details.presentation.state.DetailViewModel
import io.github.bruno0416.app.features.details.presentation.state.MetadataState
import io.github.bruno0416.app.features.downloads.FakeDownloadsRepository
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.OpenResult
import io.github.bruno0416.app.features.downloads.record
import io.github.bruno0416.app.features.downloads.summary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import io.github.bruno0416.app.core.model.Attribution
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.LicenseInfo
import io.github.bruno0416.app.core.model.LicenseKind
import io.github.bruno0416.app.core.model.ToneClass
import org.junit.Test
import io.github.bruno0416.app.R
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.features.details.domain.DownloadAccess
import io.github.bruno0416.app.features.details.presentation.widgets.downloadBlockedReasonRes

private class FakeDetailRepository : DetailRepository {
    var detailResult: () -> WallpaperDetail = { WallpaperDetail(summary()) }
    var favourite = false
    var favouriteGate: CompletableDeferred<Unit>? = null
    var favouriteFailure: BridgeException? = null
    val favouriteCalls = mutableListOf<Boolean>()
    var detailCalls = 0

    override suspend fun detail(key: WallpaperKey): WallpaperDetail {
        detailCalls++
        return detailResult()
    }

    var fitCalls = 0
    override suspend fun fit(summary: WallpaperSummary): FitResult? {
        fitCalls++
        return null
    }
    override suspend fun isFavourite(key: WallpaperKey) = favourite

    override suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean {
        favouriteGate?.await()
        favouriteFailure?.let { throw it }
        favouriteCalls += favourite
        this.favourite = favourite
        return favourite
    }

    /** An active provider that authorises downloads, unless a test changes it. */
    var providerInfo: ProviderInfo? = io.github.bruno0416.app.features.explore.testProvider()
    override suspend fun provider(providerId: ProviderId): ProviderInfo? = providerInfo

    /** Names of active and retired providers (`provider_names`). */
    var providerNames: Map<ProviderId, String> = mapOf("wallhaven" to "Wallhaven", "calyxos" to "CalyxOS Wallpapers")
    override suspend fun providerName(providerId: ProviderId): String? = providerNames[providerId]

    var originalResult: () -> String = { "/cache/original.jpg" }
    var originalCalls = 0
    var paletteResult: () -> List<Int> = { emptyList() }
    var paletteCalls = 0
    var duplicatesResult: () -> List<DuplicateHint> = { emptyList() }

    override suspend fun originalFile(summary: WallpaperSummary): String {
        originalCalls++
        return originalResult()
    }

    override suspend fun palette(summary: WallpaperSummary): List<Int> {
        paletteCalls++
        return paletteResult()
    }

    override suspend fun duplicates(summary: WallpaperSummary): List<DuplicateHint> = duplicatesResult()
}

private class FakeLinks(var result: Boolean = true) : ExternalLinks {
    val opened = mutableListOf<String>()
    override fun open(url: String): Boolean {
        opened += url
        return result
    }
}

private class FakeClipboard : ClipboardHelper {
    val copied = mutableListOf<String>()
    override fun copy(label: String, text: String): Boolean {
        copied += text
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val repository = FakeDetailRepository()
    private val downloads = FakeDownloadsRepository(emptyList())
    private val links = FakeLinks()
    private val clipboard = FakeClipboard()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private var preferences = FakePreferences(Preferences(downloadExplained = true))

    private val hiddenTags = FakeHiddenTagsRepository()

    private fun viewModel(summary: WallpaperSummary = summary()) =
        DetailViewModel(summary, repository, downloads, links, clipboard, FirstSaveGate(preferences), hiddenTags)

    private suspend fun DetailViewModel.nextEvent(): DetailEvent = withTimeout(2_000) { events.first() }

    @Test
    fun `favourite toggles optimistically before the engine answers`() = runTest {
        repository.favouriteGate = CompletableDeferred()
        val vm = viewModel()
        assertFalse(vm.state.value.favourite)

        vm.toggleFavourite()

        assertTrue(vm.state.value.favourite)
        assertTrue(repository.favouriteCalls.isEmpty())
        repository.favouriteGate!!.complete(Unit)
        assertEquals(listOf(true), repository.favouriteCalls)
        assertEquals(DetailEvent.FavouriteChanged(added = true), vm.nextEvent())
    }

    @Test
    fun `a refused favourite rolls the heart back and reports the error`() = runTest {
        repository.favouriteFailure = BridgeException(ErrorKind.DatabaseFailure)
        val vm = viewModel()

        vm.toggleFavourite()

        assertFalse(vm.state.value.favourite)
        assertEquals(DetailEvent.Failed(ErrorKind.DatabaseFailure), vm.nextEvent())
    }

    @Test
    fun `a tap while a favourite change is saving is ignored and a failure restores the stored value`() = runTest {
        repository.favouriteGate = CompletableDeferred()
        repository.favouriteFailure = BridgeException(ErrorKind.DatabaseFailure)
        val vm = viewModel()

        assertTrue("the first tap is accepted", vm.toggleFavourite())
        assertTrue(vm.state.value.favourite)
        assertFalse("a second tap while saving is ignored", vm.toggleFavourite())
        assertTrue("the ignored tap changes nothing", vm.state.value.favourite)

        repository.favouriteGate!!.complete(Unit)

        assertEquals(DetailEvent.Failed(ErrorKind.DatabaseFailure), vm.nextEvent())
        assertFalse("the heart shows the stored value again", vm.state.value.favourite)
        assertEquals(repository.favourite, vm.state.value.favourite)
        // Once the change settled, taps are accepted again.
        repository.favouriteFailure = null
        assertTrue(vm.toggleFavourite())
        assertEquals(listOf(true), repository.favouriteCalls)
        assertTrue(vm.state.value.favourite)
    }

    @Test
    fun `a failed removal restores the favourite that is still stored`() = runTest {
        repository.favourite = true
        repository.favouriteFailure = BridgeException(ErrorKind.DatabaseFailure)
        val vm = viewModel()

        assertTrue(vm.toggleFavourite())

        assertEquals(DetailEvent.Failed(ErrorKind.DatabaseFailure), vm.nextEvent())
        assertTrue(vm.state.value.favourite)
    }

    @Test
    fun `undo after adding removes the favourite again`() = runTest {
        val vm = viewModel()
        vm.toggleFavourite()
        vm.toggleFavourite()

        assertEquals(listOf(true, false), repository.favouriteCalls)
        assertFalse(vm.state.value.favourite)
    }

    @Test
    fun `an already favourite wallpaper starts filled`() = runTest {
        repository.favourite = true

        assertTrue(viewModel().state.value.favourite)
    }

    @Test
    fun `metadata error shows failed and retry loads it`() = runTest {
        repository.detailResult = { throw BridgeException(ErrorKind.Offline) }
        val vm = viewModel()
        assertEquals(MetadataState.Failed(ErrorKind.Offline), vm.state.value.metadata)

        repository.detailResult = { WallpaperDetail(summary(), uploader = "someone") }
        vm.loadMetadata()

        val loaded = vm.state.value.metadata as MetadataState.Loaded
        assertEquals("someone", loaded.detail.uploader)
        assertEquals(2, repository.detailCalls)
    }

    @Test
    fun `download button follows the latest record of the wallpaper`() = runTest {
        val vm = viewModel()
        assertEquals(DownloadPhase.Idle, vm.state.value.download.phase)

        downloads.put(record(1, DownloadState.Running, done = 620, total = 1000))
        assertEquals(DownloadPhase.Downloading, vm.state.value.download.phase)
        assertEquals(62, vm.state.value.download.percent)

        downloads.put(record(1, DownloadState.AwaitingCommit))
        assertEquals(DownloadPhase.Saving, vm.state.value.download.phase)

        downloads.put(record(1, DownloadState.Completed, uri = "content://media/1"))
        assertEquals(DownloadPhase.Completed, vm.state.value.download.phase)
    }

    @Test
    fun `records of other wallpapers do not change the button`() = runTest {
        val vm = viewModel()

        downloads.put(record(9, DownloadState.Running, externalId = "other"))

        assertEquals(DownloadPhase.Idle, vm.state.value.download.phase)
    }

    @Test
    fun `clicking download starts it and announces the queue`() = runTest {
        val vm = viewModel()

        vm.onDownloadClick()

        assertEquals(1, downloads.started.size)
        assertEquals(DetailEvent.DownloadStarted, vm.nextEvent())
        assertEquals(DownloadPhase.Queued, vm.state.value.download.phase)
    }

    @Test
    fun `an already saved wallpaper opens instead of downloading again`() = runTest {
        downloads.put(record(1, DownloadState.Completed, uri = "content://media/1"))
        val vm = viewModel()

        vm.onDownloadClick()

        assertTrue(downloads.started.isEmpty())
        assertEquals(listOf(1L), downloads.opened)
    }

    @Test
    fun `opening a file that vanished reports it`() = runTest {
        downloads.put(record(1, DownloadState.Completed, uri = "content://media/1"))
        downloads.openResult = OpenResult.Missing
        val vm = viewModel()

        vm.onDownloadClick()

        assertEquals(DetailEvent.OpenFileFailed, vm.nextEvent())
    }

    @Test
    fun `failed download retries and missing downloads again`() = runTest {
        downloads.put(record(1, DownloadState.Failed, error = ErrorKind.Offline))
        val vm = viewModel()
        vm.onDownloadClick()
        assertEquals(listOf(1L), downloads.retried)

        downloads.put(record(2, DownloadState.Missing))
        vm.onDownloadClick()
        assertEquals(1, downloads.started.size)
    }

    @Test
    fun `cancel asks the engine to cancel the current record`() = runTest {
        downloads.put(record(4, DownloadState.Running, total = 10))
        val vm = viewModel()

        vm.cancelDownload()

        assertEquals(listOf(4L), downloads.cancelled)
    }

    @Test
    fun `a start failure is reported`() = runTest {
        downloads.startFailure = BridgeException(ErrorKind.InsufficientSpace)
        val vm = viewModel()

        vm.onDownloadClick()

        assertEquals(DetailEvent.Failed(ErrorKind.InsufficientSpace), vm.nextEvent())
    }

    @Test
    fun `link actions use the platform adapters`() = runTest {
        val vm = viewModel()

        vm.openSource()
        vm.copyLink()

        assertEquals(listOf("https://provider.test/w/abc123"), links.opened)
        assertEquals(listOf("https://provider.test/w/abc123"), clipboard.copied)
        assertEquals(DetailEvent.LinkCopied, vm.nextEvent())
    }

    @Test
    fun `a browser that cannot open the link reports it`() = runTest {
        links.result = false
        val vm = viewModel()

        vm.openSource()

        assertEquals(DetailEvent.OpenSourceFailed, vm.nextEvent())
    }

    @Test
    fun `the first save asks for the explanation and saves nothing yet`() = runTest {
        preferences = FakePreferences(Preferences(downloadExplained = false))
        val vm = viewModel()

        vm.onDownloadClick()

        assertTrue(vm.state.value.showSaveExplanation)
        assertTrue(downloads.started.isEmpty())
    }

    @Test
    fun `confirming the explanation persists the flag and saves`() = runTest {
        preferences = FakePreferences(Preferences(downloadExplained = false))
        val vm = viewModel()
        vm.onDownloadClick()

        vm.confirmSaveExplanation()

        assertFalse(vm.state.value.showSaveExplanation)
        assertTrue(preferences.preferences.value.downloadExplained)
        assertEquals(1, downloads.started.size)
    }

    @Test
    fun `dismissing the explanation saves nothing and asks again next time`() = runTest {
        preferences = FakePreferences(Preferences(downloadExplained = false))
        val vm = viewModel()
        vm.onDownloadClick()

        vm.dismissSaveExplanation()

        assertFalse(vm.state.value.showSaveExplanation)
        assertFalse(preferences.preferences.value.downloadExplained)
        assertTrue(downloads.started.isEmpty())
        vm.onDownloadClick()
        assertTrue(vm.state.value.showSaveExplanation)
    }

    @Test
    fun `once explained a save goes straight through`() = runTest {
        val vm = viewModel()

        vm.onDownloadClick()

        assertFalse(vm.state.value.showSaveExplanation)
        assertEquals(1, downloads.started.size)
    }

    @Test
    fun `the original loads through the engine and a failure can be retried`() = runTest {
        repository.originalResult = { throw BridgeException(ErrorKind.Offline) }
        val vm = viewModel()
        assertEquals(OriginalState.Failed(ErrorKind.Offline), vm.state.value.original)

        repository.originalResult = { "/cache/o.jpg" }
        vm.loadOriginal()

        assertEquals(OriginalState.Ready("/cache/o.jpg"), vm.state.value.original)
        assertEquals(2, repository.originalCalls)
    }

    @Test
    fun `provider colours are used as they are and never re-estimated`() = runTest {
        val withColours = summary().copy(colors = listOf(0xFF0000))
        val vm = viewModel(withColours)

        assertEquals(listOf(0xFF0000), vm.state.value.colours)
        assertFalse(vm.state.value.coloursEstimated)
        assertEquals(0, repository.paletteCalls)
    }

    @Test
    fun `a wallpaper without colours gets an estimated palette`() = runTest {
        repository.paletteResult = { listOf(0x112233, 0x445566) }
        val vm = viewModel()

        assertEquals(listOf(0x112233, 0x445566), vm.state.value.colours)
        assertTrue(vm.state.value.coloursEstimated)
    }

    @Test
    fun `a palette failure leaves the colours row empty`() = runTest {
        repository.paletteResult = { throw BridgeException(ErrorKind.Unexpected) }
        val vm = viewModel()

        assertTrue(vm.state.value.colours.isEmpty())
        assertFalse(vm.state.value.coloursEstimated)
    }

    @Test
    fun `duplicate hints are exposed without touching the wallpaper`() = runTest {
        val other = summary("zzz999")
        repository.duplicatesResult = { listOf(DuplicateHint(other, DuplicateSource.Download)) }
        val vm = viewModel()

        assertEquals(listOf(DuplicateHint(other, DuplicateSource.Download)), vm.state.value.duplicates)
        assertEquals("abc123", vm.state.value.summary.key.externalId)
    }

    @Test
    fun `a duplicate lookup failure shows no notice`() = runTest {
        repository.duplicatesResult = { throw BridgeException(ErrorKind.DatabaseFailure) }
        val vm = viewModel()

        assertTrue(vm.state.value.duplicates.isEmpty())
    }

    @Test
    fun `swatches are not selectable while the provider cannot search by colour`() = runTest {
        val vm = viewModel(summary().copy(colors = listOf(0x112233, 0x445566)))
        assertEquals(0, vm.state.value.colourLimit)
        vm.toggleColourSelection(0x112233)
        assertTrue(vm.state.value.selectedColours.isEmpty())
    }

    @Test
    fun `a native colour filter selects one colour at a time`() = runTest {
        repository.providerInfo = io.github.bruno0416.app.features.explore.testProvider(
            caps = io.github.bruno0416.app.features.explore.testCapabilities()
                .copy(colorFilter = FilterSupport.Native, colorPalette = listOf(0x112233)),
        )
        val vm = viewModel(summary().copy(colors = listOf(0x112233, 0x445566)))
        assertEquals(1, vm.state.value.colourLimit)
        vm.toggleColourSelection(0x112233)
        vm.toggleColourSelection(0x445566)
        assertEquals(listOf(0x445566), vm.state.value.selectedColours)
    }

    @Test
    fun `a palette search selects up to five colours and ignores colours not in the palette`() = runTest {
        repository.providerInfo = io.github.bruno0416.app.features.explore.testProvider(
            caps = io.github.bruno0416.app.features.explore.testCapabilities()
                .copy(colorFilter = FilterSupport.LocalRefinement, paletteSearch = FilterSupport.LocalRefinement),
        )
        val colours = listOf(1, 2, 3, 4, 5, 6)
        val vm = viewModel(summary().copy(colors = colours))
        colours.forEach(vm::toggleColourSelection)
        assertEquals(listOf(1, 2, 3, 4, 5), vm.state.value.selectedColours)
        vm.toggleColourSelection(0x999999)
        vm.toggleColourSelection(3)
        assertEquals(listOf(1, 2, 4, 5), vm.state.value.selectedColours)
    }

    @Test
    fun `attribution and tones come from the summary or the detail call`() = runTest {
        val attribution = Attribution(
            title = "Aurora",
            author = "Jane Doe",
            credit = "Jane Doe, Example Observatory and Another Institute",
            license = LicenseInfo(LicenseKind.Unknown, ""),
        )
        repository.detailResult = {
            WallpaperDetail(summary().copy(attribution = attribution, tones = listOf(ToneClass.Dark, ToneClass.Cool)))
        }
        val vm = viewModel()
        assertEquals(attribution, vm.state.value.attribution)
        assertEquals(listOf(ToneClass.Dark, ToneClass.Cool), vm.state.value.tones)

        val own = attribution.copy(title = "From the summary")
        val fromSummary = viewModel(summary().copy(attribution = own, tones = listOf(ToneClass.Light)))
        repository.detailResult = { throw BridgeException(ErrorKind.Offline) }
        fromSummary.loadMetadata()
        assertEquals(own, fromSummary.state.value.attribution)
        assertEquals(listOf(ToneClass.Light), fromSummary.state.value.tones)
    }

    // Download authorisation (v0.4.0) ----------------------------------------------------------

    private fun providerWith(download: DownloadAuthorization) = io.github.bruno0416.app.features.explore.testProvider(
        id = "artpexels",
        caps = io.github.bruno0416.app.features.explore.testCapabilities().copy(download = download),
    )

    @Test
    fun `an authorised provider offers the download action`() = runTest {
        val vm = viewModel()
        assertEquals(DownloadAccess.Allowed, vm.state.value.downloadAccess)
        assertTrue(vm.state.value.showsDownloadAction)
    }

    @Test
    fun `a provider pending permission hides the download and never starts one`() = runTest {
        repository.providerInfo = providerWith(DownloadAuthorization.PendingPermission)
        val vm = viewModel()

        assertEquals(DownloadAccess.PendingPermission, vm.state.value.downloadAccess)
        assertFalse(vm.state.value.showsDownloadAction)
        assertEquals(R.string.details_download_pending_permission, downloadBlockedReasonRes(vm.state.value.downloadAccess))

        vm.onDownloadClick()
        vm.confirmSaveExplanation()
        assertTrue(downloads.started.isEmpty())
    }

    @Test
    fun `a display-only provider offers its page instead of a download`() = runTest {
        repository.providerInfo = providerWith(DownloadAuthorization.DisplayOnly)
        val vm = viewModel()

        assertEquals(DownloadAccess.DisplayOnly, vm.state.value.downloadAccess)
        assertFalse(vm.state.value.showsDownloadAction)
        assertEquals(R.string.details_download_display_only, downloadBlockedReasonRes(vm.state.value.downloadAccess))
        vm.onDownloadClick()
        assertTrue(downloads.started.isEmpty())

        // The alternative action opens the wallpaper's own page, never the provider's home page.
        vm.openSource()
        assertEquals(listOf(summary().pageUrl), links.opened)
    }

    @Test
    fun `a blocked provider does not retry a failed download`() = runTest {
        repository.providerInfo = providerWith(DownloadAuthorization.DisplayOnly)
        downloads.put(record(1, DownloadState.Failed, error = ErrorKind.DownloadNotAuthorized))
        val vm = viewModel()

        vm.onDownloadClick()

        assertTrue(downloads.retried.isEmpty())
        assertFalse(vm.state.value.showsDownloadAction)
    }

    @Test
    fun `favourite stays available when downloads are not allowed`() = runTest {
        repository.providerInfo = providerWith(DownloadAuthorization.PendingPermission)
        val vm = viewModel()

        vm.toggleFavourite()

        assertEquals(listOf(true), repository.favouriteCalls)
    }

    @Test
    fun `a retired provider keeps its name and its saved file but offers no new download`() = runTest {
        repository.providerInfo = null
        val vm = viewModel(summary().copy(key = WallpaperKey("calyxos", "abc123")))

        assertEquals("CalyxOS Wallpapers", vm.state.value.providerName)
        assertEquals(DownloadAccess.Unavailable, vm.state.value.downloadAccess)
        assertEquals(null, downloadBlockedReasonRes(vm.state.value.downloadAccess))
        vm.toggleFavourite()
        assertEquals(listOf(true), repository.favouriteCalls)
    }

    @Test
    fun `a retired provider with a saved download still opens the file`() = runTest {
        repository.providerInfo = null
        downloads.put(record(1, DownloadState.Completed, uri = "content://media/1"))
        val vm = viewModel()

        assertTrue(vm.state.value.showsDownloadAction)
        vm.onDownloadClick()

        assertEquals(listOf(1L), downloads.opened)
        assertTrue(downloads.started.isEmpty())
    }

    @Test
    fun `a retired provider without a name falls back to its id`() = runTest {
        repository.providerInfo = null
        repository.providerNames = emptyMap()
        val vm = viewModel(summary().copy(key = WallpaperKey("gone-provider", "x")))

        assertEquals("Gone-provider", vm.state.value.providerName)
        assertFalse(vm.state.value.showsDownloadAction)
    }

    @Test
    fun `an unknown size evaluates no fit and is flagged`() = runTest {
        val vm = viewModel(summary(width = 0, height = 0))

        assertFalse(vm.state.value.hasKnownSize)
        assertEquals(null, vm.state.value.fit)
        assertEquals(0, repository.fitCalls)

        viewModel(summary())
        assertEquals(1, repository.fitCalls)
    }

    @Test
    fun `the tags section hides when the loaded detail has no tags`() = runTest {
        val vm = viewModel()
        assertTrue(vm.state.value.metadata is MetadataState.Loaded)
        assertFalse(vm.state.value.showsTags)

        val tag = io.github.bruno0416.app.core.model.Tag("1", "forest", rating = io.github.bruno0416.app.core.model.ContentRating.Safe)
        repository.detailResult = { WallpaperDetail(summary(), tags = listOf(tag)) }
        assertTrue(viewModel().state.value.showsTags)
    }

    @Test
    fun `the tags section stays while the metadata loads or failed`() {
        val state = io.github.bruno0416.app.features.details.presentation.state.DetailUiState(summary = summary())
        assertTrue(state.showsTags)
        assertTrue(state.copy(metadata = MetadataState.Failed(ErrorKind.Offline)).showsTags)
    }

    // Hidden tags (UX-08) -----------------------------------------------------------------------

    private val sunset = io.github.bruno0416.app.core.model.Tag(id = "37", name = "Sunset", rating = io.github.bruno0416.app.core.model.ContentRating.Safe)

    private fun providerWith(tagExclusion: FilterSupport) = io.github.bruno0416.app.features.explore.testProvider(
        caps = io.github.bruno0416.app.features.explore.testCapabilities().copy(tagExclusion = tagExclusion),
    )

    /** A wallpaper of a provider that excludes tags natively (Wallhaven-like). */
    private fun hidingViewModel(): DetailViewModel {
        repository.providerInfo = providerWith(FilterSupport.Native)
        return viewModel()
    }

    private fun hiddenTag(id: Long, name: String, providerId: String?) =
        io.github.bruno0416.app.core.model.HiddenTag(id, name, name.lowercase(), providerId, tagId = null, enabled = true, createdAt = 0L)

    @Test
    fun `hiding tags is offered only when the provider can exclude them`() {
        val base = io.github.bruno0416.app.features.details.presentation.state.DetailUiState(summary = summary())

        assertTrue(base.copy(provider = providerWith(FilterSupport.Native)).canHideTags)
        assertTrue("local refinement still hides", base.copy(provider = providerWith(FilterSupport.LocalRefinement)).canHideTags)
        assertFalse(base.copy(provider = providerWith(FilterSupport.Unsupported)).canHideTags)
        assertFalse("no provider, no hiding", base.canHideTags)
    }

    @Test
    fun `a provider that cannot exclude tags stores nothing when asked to hide`() = runTest {
        repository.providerInfo = providerWith(FilterSupport.Unsupported)
        val vm = viewModel()

        vm.hideTag(sunset)

        assertTrue(hiddenTags.drafts.isEmpty())
        assertTrue(hiddenTags.tags.isEmpty())
    }

    @Test
    fun `a tag already hidden everywhere is not hidden again for this provider`() = runTest {
        hiddenTags.tags += hiddenTag(1, "sunset", providerId = null)
        val vm = hidingViewModel()

        vm.hideTag(sunset.copy(name = "  SUNSET "))

        assertEquals(DetailEvent.TagAlreadyHidden("  SUNSET "), vm.nextEvent())
        assertTrue("no provider-scoped duplicate", hiddenTags.drafts.isEmpty())
        assertEquals(1, hiddenTags.tags.size)
    }

    @Test
    fun `a tag hidden only for another provider is still hidden for this one`() = runTest {
        hiddenTags.tags += hiddenTag(1, "sunset", providerId = "other")
        val vm = hidingViewModel()

        vm.hideTag(sunset)

        assertTrue(vm.nextEvent() is DetailEvent.TagHidden)
        assertEquals("wallhaven", hiddenTags.drafts.single().providerId)
    }

    @Test
    fun `hiding a tag stores it for this provider with its id and offers undo`() = runTest {
        val vm = hidingViewModel()

        vm.hideTag(sunset)

        val event = vm.nextEvent()
        assertTrue(event is DetailEvent.TagHidden)
        assertEquals(
            listOf(io.github.bruno0416.app.core.model.HiddenTagDraft(name = "Sunset", providerId = "wallhaven", tagId = "37")),
            hiddenTags.drafts,
        )
        val hidden = (event as DetailEvent.TagHidden).hidden
        assertEquals("Sunset", hidden.name)

        vm.undoHideTag(hidden)

        assertEquals(listOf(hidden.id), hiddenTags.deleted)
        assertTrue("undo shows the tag again", hiddenTags.tags.isEmpty())
    }

    @Test
    fun `a tag without a provider id is hidden by name only`() = runTest {
        val vm = hidingViewModel()

        vm.hideTag(sunset.copy(id = ""))

        assertTrue(vm.nextEvent() is DetailEvent.TagHidden)
        assertEquals(null, hiddenTags.drafts.single().tagId)
    }

    @Test
    fun `hiding a tag that is already hidden says so`() = runTest {
        val vm = hidingViewModel()
        vm.hideTag(sunset)
        assertTrue(vm.nextEvent() is DetailEvent.TagHidden)

        vm.hideTag(sunset)

        assertEquals(DetailEvent.TagAlreadyHidden("Sunset"), vm.nextEvent())
        assertEquals(1, hiddenTags.tags.size)
    }

    @Test
    fun `a failed hide is reported, never swallowed`() = runTest {
        hiddenTags.addFailure = BridgeException(ErrorKind.DatabaseFailure)
        val vm = hidingViewModel()

        vm.hideTag(sunset)

        assertEquals(DetailEvent.TagHideFailed(ErrorKind.DatabaseFailure), vm.nextEvent())
        assertTrue(hiddenTags.tags.isEmpty())
    }

    @Test
    fun `a failed undo is reported`() = runTest {
        val vm = hidingViewModel()
        vm.hideTag(sunset)
        val hidden = (vm.nextEvent() as DetailEvent.TagHidden).hidden
        hiddenTags.deleteFailure = BridgeException(ErrorKind.DatabaseFailure)

        vm.undoHideTag(hidden)

        assertEquals(DetailEvent.TagHideFailed(ErrorKind.DatabaseFailure), vm.nextEvent())
        assertEquals(1, hiddenTags.tags.size)
    }

    @Test
    fun `tags are searchable by name or by provider tag id`() {
        val base = io.github.bruno0416.app.features.details.presentation.state.DetailUiState(summary = summary())
        val caps = io.github.bruno0416.app.features.explore.testCapabilities()
        fun stateWith(tagFilters: Boolean, tagIdFilter: Boolean) = base.copy(
            provider = io.github.bruno0416.app.features.explore.testProvider(caps = caps.copy(tagFilters = tagFilters, tagIdFilter = tagIdFilter)),
        )

        assertTrue(stateWith(tagFilters = true, tagIdFilter = false).canSearchTags)
        assertTrue("Alpha Coders: tag id search only", stateWith(tagFilters = false, tagIdFilter = true).canSearchTags)
        assertFalse(stateWith(tagFilters = false, tagIdFilter = false).canSearchTags)
        assertFalse("no provider, no search", base.canSearchTags)
    }
}
