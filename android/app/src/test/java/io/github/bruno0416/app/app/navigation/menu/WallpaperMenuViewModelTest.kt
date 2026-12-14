package io.github.bruno0416.app.app.navigation.menu

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ClipboardHelper
import io.github.bruno0416.app.core.platform.ExternalLinks
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.features.downloads.FakeDownloadsRepository
import io.github.bruno0416.app.features.downloads.domain.DownloadPermissions
import io.github.bruno0416.app.features.downloads.summary
import io.github.bruno0416.app.features.library.FakePreferences
import io.github.bruno0416.app.shared.components.menu.FirstSaveGate
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuTarget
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class RecordingLinks(var result: Boolean = true) : ExternalLinks {
    val opened = mutableListOf<String>()
    override fun open(url: String): Boolean {
        opened += url
        return result
    }
}

private class RecordingClipboard : ClipboardHelper {
    val copied = mutableListOf<String>()
    override fun copy(label: String, text: String): Boolean {
        copied += text
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WallpaperMenuViewModelTest {
    private val downloads = FakeDownloadsRepository(emptyList())
    private val links = RecordingLinks()
    private val clipboard = RecordingClipboard()
    private var preferences = FakePreferences(Preferences(downloadExplained = true))
    private val toggles = mutableListOf<String>()
    private val opens = mutableListOf<String>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(permissions: DownloadPermissions? = null) = WallpaperMenuViewModel(
        downloads = downloads,
        saveGate = FirstSaveGate(preferences),
        links = links,
        clipboard = clipboard,
        providerNames = ProviderNameSource { mapOf("wallhaven" to "Wallhaven") },
        permissions = permissions,
    )

    private fun target(withOpen: Boolean = true, summary: WallpaperSummary = summary()) = WallpaperMenuTarget(
        summary = summary,
        isFavourite = false,
        onToggleFavourite = { toggles += summary.key.externalId },
        onOpen = if (withOpen) ({ opens += "grid:${summary.key.externalId}" }) else null,
    )

    private suspend fun MenuHolder.nextEvent(): MenuEvent = withTimeout(2_000) { vm.events.first() }

    private class MenuHolder(val vm: WallpaperMenuViewModel)

    @Test
    fun `opening shows the target with the provider display name`() = runTest {
        val vm = viewModel()

        vm.open(target())

        assertNotNull(vm.state.value.target)
        assertEquals("Wallhaven", vm.state.value.providerName)
    }

    @Test
    fun `favourite calls back into the screen and closes the menu`() = runTest {
        val vm = viewModel()
        vm.open(target())

        vm.toggleFavourite()

        assertEquals(listOf("abc123"), toggles)
        assertNull(vm.state.value.target)
    }

    @Test
    fun `open prefers the grid's own open action over the host fallback`() = runTest {
        val vm = viewModel()
        vm.open(target(withOpen = true))
        vm.openWallpaper { opens += "host" }
        vm.open(target(withOpen = false))
        vm.openWallpaper { opens += "host" }

        assertEquals(listOf("grid:abc123", "host"), opens)
    }

    @Test
    fun `the first save explains instead of saving, confirm persists and saves`() = runTest {
        preferences = FakePreferences(Preferences(downloadExplained = false))
        val vm = viewModel()
        vm.open(target())

        vm.save()

        assertNotNull(vm.state.value.explainSave)
        assertNull(vm.state.value.target)
        assertTrue(downloads.started.isEmpty())

        vm.confirmSaveExplanation()

        assertTrue(preferences.preferences.value.downloadExplained)
        assertEquals(1, downloads.started.size)
        assertEquals(MenuEvent.SaveStarted, MenuHolder(vm).nextEvent())
    }

    @Test
    fun `dismissing the explanation saves nothing`() = runTest {
        preferences = FakePreferences(Preferences(downloadExplained = false))
        val vm = viewModel()
        vm.open(target())
        vm.save()

        vm.dismissSaveExplanation()

        assertNull(vm.state.value.explainSave)
        assertTrue(downloads.started.isEmpty())
        assertFalse(preferences.preferences.value.downloadExplained)
    }

    @Test
    fun `after the explanation a save goes straight to the download`() = runTest {
        val vm = viewModel()
        vm.open(target())

        vm.save()

        assertNull(vm.state.value.explainSave)
        assertEquals(1, downloads.started.size)
    }

    @Test
    fun `a failed start is reported`() = runTest {
        downloads.startFailure = BridgeException(ErrorKind.InsufficientSpace)
        val vm = viewModel()
        vm.open(target())

        vm.save()

        assertEquals(MenuEvent.SaveFailed(ErrorKind.InsufficientSpace), MenuHolder(vm).nextEvent())
    }

    @Test
    fun `copy and open on the site use the page url`() = runTest {
        val vm = viewModel()
        vm.open(target())
        vm.copyLink()
        vm.open(target())
        vm.openSite()

        assertEquals(listOf("https://provider.test/w/abc123"), clipboard.copied)
        assertEquals(listOf("https://provider.test/w/abc123"), links.opened)
        assertEquals(MenuEvent.LinkCopied, MenuHolder(vm).nextEvent())
    }

    @Test
    fun `a browser that cannot open the page reports it`() = runTest {
        links.result = false
        val vm = viewModel()
        vm.open(target())

        vm.openSite()

        assertEquals(MenuEvent.OpenSiteFailed, MenuHolder(vm).nextEvent())
    }

    @Test
    fun `share hands out the page link and closes the menu`() = runTest {
        val vm = viewModel()
        vm.open(target())

        assertEquals("https://provider.test/w/abc123", vm.takeShareLink())
        assertNull(vm.state.value.target)
        assertNull(vm.takeShareLink())
    }

    @Test
    fun `add to collection swaps the menu for the collection sheet`() = runTest {
        val vm = viewModel()
        vm.open(target())

        vm.addToCollection()

        assertNull(vm.state.value.target)
        assertEquals("abc123", vm.state.value.collectionFor?.key?.externalId)
        vm.dismissCollection()
        assertNull(vm.state.value.collectionFor)
    }

    @Test
    fun `save is offered only for providers whose terms authorise downloads`() = runTest {
        val allowed = viewModel(DownloadPermissions { setOf("wallhaven") })
        allowed.open(target())
        assertTrue(allowed.state.value.canSave)

        val refused = viewModel(DownloadPermissions { setOf("nasa-svs") })
        refused.open(target())
        assertFalse(refused.state.value.canSave)
        refused.save()
        assertTrue(downloads.started.isEmpty())
        assertNotNull("the menu stays open: nothing happened", refused.state.value.target)
    }

    @Test
    fun `save stays hidden when the permissions cannot be read`() = runTest {
        val vm = viewModel(DownloadPermissions { throw BridgeException(ErrorKind.Offline) })
        vm.open(target())
        assertFalse(vm.state.value.canSave)
    }
}
