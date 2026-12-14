package io.github.bruno0416.app.app.navigation

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.navigation.BackStackLogic.EntryRole
import io.github.bruno0416.app.features.collections.presentation.screens.AddToCollectionSheet
import io.github.bruno0416.app.features.collections.presentation.screens.CollectionDetailRoute
import io.github.bruno0416.app.features.collections.presentation.screens.CollectionsRoute
import io.github.bruno0416.app.features.details.presentation.screens.WallpaperDetailRoute
import io.github.bruno0416.app.features.downloads.presentation.screens.DownloadsSection
import io.github.bruno0416.app.features.explore.presentation.screen.ExploreRoute
import io.github.bruno0416.app.features.explore.presentation.screen.WallpaperResultsRoute
import io.github.bruno0416.app.features.hiddentags.presentation.screens.HiddenTagsRoute
import io.github.bruno0416.app.features.explore.presentation.component.HiddenTagsNoticeSlot
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsNotice
import io.github.bruno0416.app.features.library.presentation.screens.LibraryRoute
import io.github.bruno0416.app.features.library.presentation.screens.LibraryTab
import io.github.bruno0416.app.features.palettes.presentation.screens.SavedPalettesSheet
import io.github.bruno0416.app.features.search.presentation.screens.SavedPalettesSlot
import io.github.bruno0416.app.features.search.presentation.screens.SearchRoute
import io.github.bruno0416.app.features.settings.presentation.screens.AboutNavigation
import io.github.bruno0416.app.features.settings.presentation.screens.AboutRoute
import io.github.bruno0416.app.features.settings.presentation.screens.LicenceDetailRoute
import io.github.bruno0416.app.features.settings.presentation.screens.LicencesRoute
import io.github.bruno0416.app.features.settings.presentation.screens.PrivacyPolicyRoute
import io.github.bruno0416.app.features.settings.presentation.screens.ProviderSettingsRoute
import io.github.bruno0416.app.features.settings.presentation.screens.SettingsRoute
import io.github.bruno0416.app.features.settings.presentation.screens.StorageRoute
import io.github.bruno0416.app.features.explore.domain.ResultsRequest
import io.github.bruno0416.app.shared.components.HeroKeys
import kotlinx.coroutines.launch

/** Entry metadata key holding the [EntryRole] of a destination. */
internal const val ENTRY_ROLE = "entry-role"

private val TabRootRole = mapOf<String, Any>(ENTRY_ROLE to EntryRole.TabRoot)
private val HeroRole = mapOf<String, Any>(ENTRY_ROLE to EntryRole.Hero)

/** What the entries need from the host. */
class AppEntryEnvironment(
    val container: AppContainer,
    val navigator: AppNavigator,
    val searchHandoff: SearchHandoff,
    val openDrawer: () -> Unit,
)

/**
 * Space the bottom bar and the system navigation bar take on tab roots. A composition local, not a
 * field of [AppEntryEnvironment]: the navigation host keeps entry content alive, so a captured
 * value would go stale when the bar changes size (font scale, rotation).
 */
val LocalTabBottomInset = compositionLocalOf { 0.dp }

/**
 * THE mapping from route keys to screens. Each feature is plugged in with one `entry<Key> { ... }`
 * that calls its `XxxRoute(...)` and maps its callbacks to `navigator.push(...)` / `navigator.back()`.
 * Features never import each other: cross-feature composition (collections and downloads inside
 * Library, the collection sheet inside Detail) happens here through slots.
 */
fun EntryProviderScope<NavKey>.appEntries(env: AppEntryEnvironment) {
    val navigator = env.navigator
    val container = env.container
    val handoff = env.searchHandoff
    fun openFrom(origin: String): (
        io.github.bruno0416.app.core.model.WallpaperSummary,
        io.github.bruno0416.app.shared.sequence.WallpaperSequence?,
    ) -> Unit = { summary, sequence ->
        navigator.push(WallpaperDetail(summary, origin, sequence?.let(container.sequences::register)))
    }

    // The hidden-tags notice of the feeds (Explore, Results), from the hidden-tags feature.
    val onManageHiddenTags: () -> Unit = { navigator.push(HiddenTags) }
    val hiddenTagsNotice = HiddenTagsNoticeSlot { status, onDismiss, modifier ->
        HiddenTagsNotice(status = status, onManage = onManageHiddenTags, modifier = modifier, onDismiss = onDismiss)
    }

    entry<Explore>(metadata = TabRootRole) {
        val factory = remember { container.exploreViewModelFactory() }
        val tabBottomInset = LocalTabBottomInset.current
        ExploreRoute(
            viewModelFactory = factory,
            onOpenDrawer = env.openDrawer,
            onOpenSearch = { current, tagName ->
                handoff.open(current, tagName)
                navigator.push(Search)
            },
            onOpenWallpaper = openFrom(HeroKeys.ORIGIN_EXPLORE),
            onOpenProviderSettings = { id -> navigator.push(ProviderSettings(id)) },
            bottomInset = tabBottomInset,
            pendingSearch = handoff.pending,
            pendingTagName = handoff.pendingTagName,
            onPendingSearchConsumed = handoff::consume,
            hiddenTagsNotice = hiddenTagsNotice,
            reselect = navigator.exploreReselect?.let { it.id to it.mayOpenSearch },
            onReselectHandled = navigator::consumeExploreReselect,
            onSearchActiveChanged = { navigator.exploreSearchActive = it },
        )
    }
    entry<Library>(metadata = TabRootRole) { key ->
        LibraryRoute(
            bottomInset = LocalTabBottomInset.current,
            container = container,
            onOpenMenu = env.openDrawer,
            onOpenWallpaper = openFrom(HeroKeys.ORIGIN_LIBRARY),
            collectionsContent = { padding ->
                CollectionsRoute(
                    container = container,
                    onOpenCollection = { id, name -> navigator.push(CollectionDetail(id, name)) },
                    contentPadding = padding,
                )
            },
            downloadsContent = { padding ->
                DownloadsSection(
                    contentPadding = padding,
                    onOpenWallpaper = openFrom(HeroKeys.ORIGIN_DOWNLOADS),
                    onExplore = { navigator.selectTab(TopLevelTab.Explore) },
                )
            },
            initialTab = key.section.toLibraryTab(),
            tabRequest = navigator.librarySectionRequest?.let { (section, id) ->
                io.github.bruno0416.app.features.library.presentation.screens.LibraryTabRequest(section.toLibraryTab(), id)
            },
            onTabRequestHandled = navigator::consumeLibrarySectionRequest,
        )
    }
    entry<Search>(metadata = HeroRole) {
        SearchRoute(
            focusRequest = navigator.searchFocusRequest,
            initialQuery = handoff.seed,
            initialTagName = handoff.seedTagName,
            onBack = navigator::back,
            onSubmit = { query ->
                handoff.submit(query)
                navigator.back()
            },
            onSubmitNamed = { query, tagName ->
                handoff.submit(query, tagName)
                navigator.back()
            },
            onOpenProviderSettings = { id -> navigator.push(ProviderSettings(id)) },
            savedPalettes = SavedPalettesSlot { colours, multi, onApply, onDismiss ->
                SavedPalettesSheet(
                    viewModelFactory = remember { container.savedPalettesViewModelFactory() },
                    currentColours = colours,
                    multiColour = multi,
                    onApply = onApply,
                    onDismiss = onDismiss,
                )
            },
        )
    }
    entry<WallpaperResults>(metadata = HeroRole) { key ->
        val factory = remember(key) { container.resultsViewModelFactory(key.providerId, key.query) }
        WallpaperResultsRoute(
            viewModelFactory = factory,
            title = key.title,
            onBack = navigator::back,
            onOpenWallpaper = openFrom(key.heroOrigin),
            onOpenProviderSettings = { navigator.push(ProviderSettings(key.providerId)) },
            heroOrigin = key.heroOrigin,
            hiddenTagsNotice = hiddenTagsNotice,
        )
    }
    entry<WallpaperDetail>(metadata = ViewerRole) { key ->
        // The session stays registered while this entry is on the back stack (also across tab
        // switches); the lease releases it when the entry is popped.
        val sequence = key.sequenceId?.let { id ->
            androidx.lifecycle.viewmodel.compose.viewModel(key = "sequence-lease:$id") { SequenceLease(container.sequences, id) }
            container.sequences.get(id)
        }
        val providerId = key.summary.key.providerId
        val similarTitle = androidx.compose.ui.res.stringResource(io.github.bruno0416.app.R.string.details_similar)
        val resources = androidx.compose.ui.platform.LocalResources.current
        val openResults = rememberResultsOpener(container, navigator, providerId)
        WallpaperDetailRoute(
            summary = key.summary,
            heroOrigin = key.origin,
            sequence = sequence,
            onBack = navigator::back,
            onOpenTag = { tag -> openResults(ResultsRequest.Tag(name = tag.name, id = tag.id.takeIf { it.isNotBlank() }), tag.name) },
            onFindColours = { colours ->
                if (colours.size == 1) {
                    val rgb = colours.single()
                    openResults(ResultsRequest.Colour(rgb), "#%06X".format(rgb and 0xFFFFFF))
                } else if (colours.size > 1) {
                    val title = resources.getQuantityString(io.github.bruno0416.app.R.plurals.catalog_results_palette_title, colours.size, colours.size)
                    openResults(ResultsRequest.Palette(colours), title)
                }
            },
            onOpenSimilar = { summary -> openResults(ResultsRequest.Similar(summary.key.externalId), similarTitle) },
            onOpenWallpaper = { summary -> navigator.push(WallpaperDetail(summary, key.origin)) },
            collectionSheet = { summary, dismiss ->
                AddToCollectionSheet(container = container, summary = summary, onDismiss = dismiss)
            },
        )
    }
    entry<CollectionDetail>(metadata = HeroRole) { key ->
        CollectionDetailRoute(
            container = container,
            folderId = key.folderId,
            name = key.name,
            onBack = navigator::back,
            onOpenWallpaper = openFrom(HeroKeys.originOfCollection(key.folderId)),
        )
    }
    entry<Settings> {
        SettingsRoute(
            container = container,
            onBack = navigator::back,
            onOpenProvider = { id -> navigator.push(ProviderSettings(id)) },
            onOpenStorage = { navigator.push(Storage) },
            onOpenAbout = { navigator.push(About) },
            onOpenHiddenTags = { navigator.push(HiddenTags) },
        )
    }
    entry<ProviderSettings> { key ->
        ProviderSettingsRoute(
            container = container,
            providerId = key.providerId,
            onBack = navigator::back,
        )
    }
    entry<About> {
        AboutRoute(
            container = container,
            onBack = navigator::back,
            navigation = AboutNavigation(
                onOpenPrivacyPolicy = { navigator.push(PrivacyPolicy) },
                onOpenLicences = { navigator.push(OpenSourceLicences) },
                onOpenStorage = { navigator.push(Storage) },
            ),
        )
    }
    entry<PrivacyPolicy> {
        PrivacyPolicyRoute(productName = container.productName, versionName = container.versionName, onBack = navigator::back)
    }
    entry<OpenSourceLicences> {
        LicencesRoute(
            repository = container.licenceRepository,
            productName = container.productName,
            onBack = navigator::back,
            onOpenComponent = { name, version -> navigator.push(LicenceDetail(name, version)) },
        )
    }
    entry<LicenceDetail> { key ->
        LicenceDetailRoute(
            repository = container.licenceRepository,
            name = key.name,
            version = key.version,
            onBack = navigator::back,
            onOpenLink = { url -> container.externalLinks.open(url) },
        )
    }
    entry<Storage> { StorageRoute(container = container, onBack = navigator::back) }
    entry<HiddenTags> { HiddenTagsRoute(factory = container.hiddenTagsViewModelFactory(), onBack = navigator::back) }
}

/**
 * Opens the Results screen answering a request on [providerId] (a tag, colours, similar). The
 * query is built off the main thread from the provider's capabilities; a provider that cannot
 * answer opens nothing (screens offer only what the provider declares). One request at a time: a
 * double tap never opens two Results screens.
 */
@androidx.compose.runtime.Composable
private fun rememberResultsOpener(
    container: AppContainer,
    navigator: AppNavigator,
    providerId: io.github.bruno0416.app.core.model.ProviderId,
): (ResultsRequest, String) -> Unit {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val inFlight = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    return remember(providerId, scope) {
        { request, title ->
            if (inFlight.compareAndSet(false, true)) {
                scope.launch {
                    try {
                        runCatching { container.resultsQuery(providerId, request) }
                            .onSuccess { query -> query?.let { navigator.push(WallpaperResults(providerId, it, title)) } }
                            .onFailure { android.util.Log.w("Navigation", "results query failed: ${it.javaClass.simpleName}") }
                    } finally {
                        inFlight.set(false)
                    }
                }
            }
        }
    }
}

private fun LibrarySection.toLibraryTab(): LibraryTab = when (this) {
    LibrarySection.Favourites -> LibraryTab.Favourites
    LibrarySection.Collections -> LibraryTab.Collections
    LibrarySection.Downloads -> LibraryTab.Downloads
}
