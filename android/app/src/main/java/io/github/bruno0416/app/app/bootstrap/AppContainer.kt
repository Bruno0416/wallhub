package io.github.bruno0416.app.app.bootstrap

import android.content.Context
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import io.github.bruno0416.app.BuildConfig
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.EngineClient
import io.github.bruno0416.app.core.bridge.NativeEngineClient
import io.github.bruno0416.app.core.model.EngineConfig
import io.github.bruno0416.app.core.platform.FixtureEndpoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Composition root: the only place that wires `data` implementations to `domain` contracts.
 * Feature ViewModels receive their dependencies from here (manual DI, no framework).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * OAuth clients from project.toml [deviantart]; the engine registers the provider only when
     * enabled. Declared before anything that can start work: `init` launches background jobs
     * that may build the engine (and read this) before the constructor has finished.
     */
    private val deviantartClient = io.github.bruno0416.app.core.model.OAuthClientConfig(
        clientId = BuildConfig.DEVIANTART_CLIENT_ID,
        licenceGateOpen = BuildConfig.DEVIANTART_LICENCE_GATE_OPEN,
        redirectUri = BuildConfig.DEVIANTART_REDIRECT_URI,
        // Gradle sets this only for debug and review builds, never for a release build.
        accountTesting = BuildConfig.DEVIANTART_ACCOUNT_TESTING,
    )

    /** The resumed activity (registered by [App]); the authorization tab is launched from it. */
    val foregroundActivity = ForegroundActivity()

    /** Raw bridge to the Rust engine. Prefer [engineApi]. */
    /** Sessions a detail viewer pages through, by id (main thread only). */
    val sequences = io.github.bruno0416.app.shared.sequence.WallpaperSequenceRegistry()

    val engineClient: EngineClient by lazy { NativeEngineClient(scope = appScope) }

    private val engineMutex = Mutex()

    @Volatile
    private var engine: EngineApi? = null

    /**
     * Typed engine access. The first call opens the engine (`nativeInit`) on the IO dispatcher;
     * later calls return the same instance. A failed start is retried by the next call.
     */
    suspend fun engineApi(): EngineApi =
        engine ?: engineMutex.withLock {
            engine ?: openEngine().also { engine = it }
        }

    // Explore & navigation wiring -------------------------------------------------------------

    /** The app's only image loader: images come from the engine cache (see `core/image`). */
    val imageLoader: coil3.ImageLoader by lazy {
        io.github.bruno0416.app.core.image.buildEngineImageLoader(appContext, ::engineApi)
    }

    fun exploreViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel(
                    repository = exploreRepository,
                    closeScope = appScope,
                    savedState = createSavedStateHandle(),
                    hiddenTagsRevision = hiddenTagsRepository.revision,
                )
            }
        }

    private val exploreRepository: io.github.bruno0416.app.features.explore.domain.ExploreRepository by lazy {
        io.github.bruno0416.app.features.explore.data.EngineExploreRepository(
            ::engineApi,
            activeProviderStore,
            preferencesRepository,
            screenSpecProvider,
        )
    }

    /** ViewModel factory of a Results screen: the fixed [query] of [providerId]. */
    /**
     * The query behind a "see more like this" tap on a wallpaper of [providerId], built from that
     * provider's capabilities and the user's query defaults; null when the provider cannot answer it.
     */
    suspend fun resultsQuery(
        providerId: io.github.bruno0416.app.core.model.ProviderId,
        request: io.github.bruno0416.app.features.explore.domain.ResultsRequest,
    ): io.github.bruno0416.app.core.model.SearchQuery? {
        val caps = engineApi().listProviders().firstOrNull { it.descriptor.id == providerId }
            ?.descriptor?.capabilities ?: return null
        return io.github.bruno0416.app.features.explore.domain.resolveResultsQuery(
            caps,
            exploreRepository.queryDefaults(),
            request,
            nearest = exploreRepository::nearestColour,
        )
    }

    fun resultsViewModelFactory(
        providerId: io.github.bruno0416.app.core.model.ProviderId,
        query: io.github.bruno0416.app.core.model.SearchQuery,
    ): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel(
                    repository = exploreRepository,
                    providerId = providerId,
                    query = query,
                    closeScope = appScope,
                    savedState = createSavedStateHandle(),
                    hiddenTagsRevision = hiddenTagsRepository.revision,
                )
            }
        }

    // Hidden tags wiring -------------------------------------------------------------------------

    /** ViewModel factory of Settings → Hidden tags; scopes are the providers that declare tag exclusion. */
    fun hiddenTagsViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsViewModel.factory(
            repository = hiddenTagsRepository,
            scopes = {
                io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsViewModel.scopesOf(
                    activeProviderStore.providers().map { it.descriptor },
                )
            },
        )

    // Saved palettes wiring ----------------------------------------------------------------------

    /** ViewModel factory of the saved-palettes sheet (opened from the Search colour section). */
    fun savedPalettesViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        io.github.bruno0416.app.features.palettes.presentation.state.SavedPalettesViewModel.factory(
            io.github.bruno0416.app.features.palettes.data.EngineSavedPalettesRepository(::engineApi),
        )

    fun drawerViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        io.github.bruno0416.app.app.navigation.drawer.DrawerViewModel.Factory(
            io.github.bruno0416.app.app.navigation.drawer.EngineDrawerRepository(::engineApi),
            activeProviderStore,
        )

    // Downloads & detail wiring -----------------------------------------------------------------

    val mediaStorePublisher: io.github.bruno0416.app.core.platform.MediaStorePublisher by lazy {
        io.github.bruno0416.app.core.platform.AndroidMediaStorePublisher(appContext, BuildConfig.PRODUCT_NAME)
    }

    // `externalLinks` is declared in the settings wiring below and shared.

    val clipboardHelper: io.github.bruno0416.app.core.platform.ClipboardHelper by lazy {
        io.github.bruno0416.app.core.platform.AndroidClipboardHelper(appContext)
    }

    val screenSpecProvider: io.github.bruno0416.app.core.platform.ScreenSpecProvider by lazy {
        io.github.bruno0416.app.core.platform.AndroidScreenSpecProvider(appContext)
    }

    /** One live downloads store for the process: the list, the detail button and the committer share it. */
    val downloadsRepository: io.github.bruno0416.app.features.downloads.data.EngineDownloadsRepository by lazy {
        io.github.bruno0416.app.features.downloads.data.EngineDownloadsRepository(
            engine = ::engineApi,
            events = engineClient.events,
            publisher = mediaStorePublisher,
        ).also { it.attach(appScope) }
    }

    /** Publishes verified downloads and recovers interrupted commits. Started once, at process start. */
    val downloadCommitter: io.github.bruno0416.app.features.downloads.data.DownloadCommitter by lazy {
        io.github.bruno0416.app.features.downloads.data.DownloadCommitter(downloadsRepository, mediaStorePublisher, appScope)
    }

    init {
        downloadCommitter.start()
    }

    fun downloadsViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.downloads.presentation.state.DownloadsViewModel(
                    downloadsRepository,
                    io.github.bruno0416.app.features.downloads.data.EngineDownloadFavourites(::engineApi),
                    providerNames,
                    io.github.bruno0416.app.features.downloads.data.EngineDownloadPermissions(::engineApi),
                )
            }
        }

    fun detailViewModelFactory(
        summary: io.github.bruno0416.app.core.model.WallpaperSummary,
    ): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.details.presentation.state.DetailViewModel(
                    summary = summary,
                    repository = io.github.bruno0416.app.features.details.data.EngineDetailRepository(
                        ::engineApi,
                        screenSpecProvider,
                    ),
                    downloads = downloadsRepository,
                    links = externalLinks,
                    clipboard = clipboardHelper,
                    saveGate = io.github.bruno0416.app.shared.components.menu.FirstSaveGate(preferencesRepository),
                    hiddenTags = hiddenTagsRepository,
                )
            }
        }

    /** Wallpaper context menu host (long press on a tile). */
    fun wallpaperMenuViewModelFactory(): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.app.navigation.menu.WallpaperMenuViewModel(
                    downloads = downloadsRepository,
                    saveGate = io.github.bruno0416.app.shared.components.menu.FirstSaveGate(preferencesRepository),
                    links = externalLinks,
                    clipboard = clipboardHelper,
                    providerNames = providerNames,
                    permissions = io.github.bruno0416.app.features.downloads.data.EngineDownloadPermissions(::engineApi),
                )
            }
        }

    // Library, collections & settings wiring ----------------------------------------------------

    val versionName: String get() = BuildConfig.VERSION_NAME
    val productName: String get() = BuildConfig.PRODUCT_NAME

    /** Keystore-backed storage of provider API keys. */
    val secretStore: io.github.bruno0416.app.core.platform.SecretStore by lazy {
        io.github.bruno0416.app.core.platform.KeystoreSecretStore(
            appContext,
            io.github.bruno0416.app.core.platform.FlutterSecureStorageLegacySource(appContext),
        )
    }
    val localeController: io.github.bruno0416.app.core.platform.LocaleController by lazy {
        io.github.bruno0416.app.core.platform.AndroidLocaleController(appContext)
    }
    val externalLinks: io.github.bruno0416.app.core.platform.ExternalLinks by lazy {
        io.github.bruno0416.app.core.platform.AndroidExternalLinks(appContext)
    }
    val systemSettings: io.github.bruno0416.app.core.platform.SystemSettings by lazy {
        io.github.bruno0416.app.core.platform.AndroidSystemSettings(appContext)
    }

    /** Open-source inventory and licence texts bundled in the assets (About > licences). */
    val licenceRepository: io.github.bruno0416.app.features.settings.domain.LicenceRepository by lazy {
        io.github.bruno0416.app.features.settings.data.AssetLicenceRepository(appContext.assets, productName)
    }

    /** App-wide preferences; the root theme, the language and the settings screens read it. */
    val preferencesRepository: io.github.bruno0416.app.core.preferences.PreferencesRepository by lazy {
        io.github.bruno0416.app.features.settings.data.EnginePreferencesRepository(::engineApi)
    }
    /** Hidden tags; feeds reopen when its revision moves (one instance per process). */
    val hiddenTagsRepository: io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository by lazy {
        io.github.bruno0416.app.features.hiddentags.data.EngineHiddenTagsRepository(::engineApi, preferencesRepository)
    }
    val providerSettingsRepository: io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository by lazy {
        io.github.bruno0416.app.features.settings.data.EngineProviderSettingsRepository(::engineApi, secretStore)
    }
    val storageRepository: io.github.bruno0416.app.features.settings.domain.StorageRepository by lazy {
        io.github.bruno0416.app.features.settings.data.EngineStorageRepository(::engineApi)
    }
    val favoritesRepository: io.github.bruno0416.app.features.library.domain.FavoritesRepository by lazy {
        io.github.bruno0416.app.features.library.data.EngineFavoritesRepository(::engineApi)
    }
    /** The provider being explored; shared by Explore, Search, the drawer and settings. */
    val activeProviderStore: io.github.bruno0416.app.core.providers.ActiveProviderStore by lazy {
        io.github.bruno0416.app.core.providers.EngineActiveProviderStore(::engineApi, preferencesRepository)
    }
    val providerNames: io.github.bruno0416.app.core.providers.ProviderNameSource by lazy {
        io.github.bruno0416.app.features.library.data.EngineProviderNames(::engineApi)
    }
    val collectionsRepository: io.github.bruno0416.app.features.collections.domain.CollectionsRepository by lazy {
        io.github.bruno0416.app.features.collections.data.EngineCollectionsRepository(::engineApi)
    }

    // Provider accounts (OAuth, ADR-0027) ---------------------------------------------------------

    val providerAccountRepository: io.github.bruno0416.app.features.settings.domain.ProviderAccountRepository by lazy {
        io.github.bruno0416.app.features.settings.data.EngineProviderAccountRepository(
            engine = ::engineApi,
            secrets = secretStore,
            receiver = OAuthRedirectReceiver(appContext),
        )
    }

    /** Redirects delivered by `OAuthRedirectActivity`; only enabled providers' redirect URIs are accepted. */
    val authorizationCallbacks: io.github.bruno0416.app.features.settings.domain.AuthorizationCallbacks by lazy {
        io.github.bruno0416.app.features.settings.domain.AuthorizationCallbacks(
            scope = appScope,
            repository = providerAccountRepository,
            redirects = buildMap {
                if (deviantartClient.accountEnabled) put("deviantart", deviantartClient.redirectUri)
            },
        )
    }

    fun providerAccountViewModelFactory(
        providerId: io.github.bruno0416.app.core.model.ProviderId,
        onAccountChanged: () -> Unit,
    ): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.settings.presentation.state.ProviderAccountViewModel(
                    providerId = providerId,
                    repository = providerAccountRepository,
                    callbacks = authorizationCallbacks,
                    browser = io.github.bruno0416.app.features.settings.data.CustomTabsAuthorizationBrowser(
                        appContext,
                        foregroundActivity::get,
                    ),
                    onAccountChanged = onAccountChanged,
                )
            }
        }

    /**
     * Stores a grant as soon as the engine changes it (a background refresh may rotate a
     * single-use refresh token: waiting would leave a dead one in storage), and again when the
     * app goes to the background as a safety net. Nothing happens while no account exists.
     */
    private fun watchAccountPersistence() {
        if (!deviantartClient.accountEnabled) return
        appScope.launch {
            // Conflated: persistChanged reads the current revision, so skipped events lose nothing,
            // and a persist waiting on a sign-in never holds back the shared download events.
            engineClient.accountEvents.conflate().collect {
                try {
                    providerAccountRepository.persistChanged()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    android.util.Log.w("AppContainer", "account persist failed: ${e.javaClass.simpleName}")
                }
            }
        }
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                    appScope.launch {
                        try {
                            providerAccountRepository.persistChanged()
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            android.util.Log.w("AppContainer", "account persist failed: ${e.javaClass.simpleName}")
                        }
                    }
                }
            },
        )
    }

    private val settingsStarted = java.util.concurrent.atomic.AtomicBoolean(false)
    private val settingsReadyState = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** True once the start-up load of preferences finished (successfully or not). */
    val settingsReady: kotlinx.coroutines.flow.StateFlow<Boolean> get() = settingsReadyState

    /**
     * Loads the stored preferences and hands the stored API keys to the engine. Call once at
     * process start; later calls do nothing. A failure keeps the defaults and is logged without
     * any payload.
     */
    fun startSettingsSync() {
        if (!settingsStarted.compareAndSet(false, true)) return
        appScope.launch {
            try {
                preferencesRepository.load()
            } catch (e: Exception) {
                android.util.Log.w("AppContainer", "preferences load failed: ${e.javaClass.simpleName}")
            }
            // Ready only after the stored keys reached the engine, so the first Explore/Search
            // never reports "API key required" for a provider that has a key. Failures stay
            // non-blocking.
            try {
                providerSettingsRepository.restoreCredentials()
                if (deviantartClient.accountEnabled) providerAccountRepository.restoreAll()
            } catch (e: Exception) {
                android.util.Log.w("AppContainer", "credential restore failed: ${e.javaClass.simpleName}")
            } finally {
                settingsReadyState.value = true
            }
        }
        watchAccountPersistence()
    }

    // Search wiring -----------------------------------------------------------------------------

    private val searchDraftStore = io.github.bruno0416.app.features.search.domain.SearchDraftStore()

    /** Answered tag-suggestion terms, shared by every Search screen (quota protection). */
    private val tagSuggestionCache = io.github.bruno0416.app.features.search.domain.TagSuggestionCache()

    /**
     * ViewModel factory of the Search screen. The draft lives in the ViewModel's `SavedStateHandle`;
     * [initialQuery] seeds it only when nothing was saved ([initialTagName] names its exact tag).
     */
    fun searchViewModelFactory(
        initialQuery: io.github.bruno0416.app.core.model.SearchQuery?,
        initialTagName: String? = null,
    ): androidx.lifecycle.ViewModelProvider.Factory =
        androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                io.github.bruno0416.app.features.search.presentation.state.SearchViewModel(
                    repository = io.github.bruno0416.app.features.search.data.EngineSearchRepository(
                        ::engineApi,
                        screenSpecProvider,
                        activeProviderStore,
                    ),
                    history = io.github.bruno0416.app.features.search.data.EngineSearchHistoryRepository(::engineApi),
                    savedState = createSavedStateHandle(),
                    initialQuery = initialQuery,
                    appScope = appScope,
                    draftStore = searchDraftStore,
                    initialTagName = initialTagName,
                    suggestionCache = tagSuggestionCache,
                )
            }
        }

    private suspend fun openEngine(): EngineApi {
        engineClient.init(
            EngineConfig(
                dataDir = appContext.filesDir.absolutePath,
                cacheDir = appContext.cacheDir.absolutePath,
                userAgent = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME} (Android)",
                debugBaseUrls = FixtureEndpoints.baseUrls(appContext),
                deviantart = deviantartClient,
            ),
        )
        return EngineApi(engineClient)
    }
}
