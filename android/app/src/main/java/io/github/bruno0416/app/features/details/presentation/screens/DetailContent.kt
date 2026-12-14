package io.github.bruno0416.app.features.details.presentation.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerLayers
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerStatus
import io.github.bruno0416.app.features.details.presentation.widgets.WallpaperPager
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.motion.LocalHeroVisibilityScope
import io.github.bruno0416.motion.LocalSharedImageRegistry
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.isReducedMotion
import io.github.bruno0416.motion.rememberMotionSpec
import io.github.bruno0416.motion.rememberViewerTransitionProgress
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.github.bruno0416.motion.sharedImageFlight
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.shared.components.menu.SaveExplanationSheet
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.widgets.BottomScrim
import io.github.bruno0416.app.features.details.presentation.widgets.DetailBottomChrome
import io.github.bruno0416.app.features.details.presentation.widgets.DetailInfoActions
import io.github.bruno0416.app.features.details.presentation.widgets.DetailInfoContent
import io.github.bruno0416.app.features.details.presentation.widgets.DetailTags
import io.github.bruno0416.app.features.details.presentation.widgets.DetailSnackbar
import io.github.bruno0416.app.features.details.presentation.widgets.DetailPrimaryAction
import io.github.bruno0416.app.features.details.presentation.widgets.DetailToolbarActions
import io.github.bruno0416.app.features.details.presentation.widgets.DetailTopBar
import io.github.bruno0416.app.features.details.presentation.widgets.TopScrim
import io.github.bruno0416.app.features.details.presentation.widgets.rememberSwipeUpState
import io.github.bruno0416.app.features.details.presentation.widgets.swipeUpToOpen
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerImageState
import io.github.bruno0416.app.features.details.presentation.widgets.labelRes
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerFailureState
import io.github.bruno0416.app.features.details.presentation.widgets.viewerFailureOf
import io.github.bruno0416.app.shared.formatting.formatResolution

/** Everything the detail screen can ask for; implemented by the ViewModel in the route. */
class DetailCallbacks(
    val onBack: () -> Unit,
    /** Returns whether the tap was accepted (false while an earlier change is still saving). */
    val onToggleFavourite: () -> Boolean,
    val onDownloadClick: () -> Unit,
    val onCancelDownload: () -> Unit,
    /** Opens the provider page when the argument is null, otherwise that link. */
    val onOpenSource: (String?) -> Unit,
    val onCopyLink: () -> Unit,
    val onRetryMetadata: () -> Unit,
    val onOpenTag: ((Tag) -> Unit)?,
    val onRetryOriginal: () -> Unit = {},
    val onConfirmSaveExplanation: () -> Unit = {},
    val onDismissSaveExplanation: () -> Unit = {},
    /** Searches the provider by the selected colours (`0xRRGGBB`); null hides the action. */
    val onFindColours: ((List<Int>) -> Unit)? = null,
    /** Selects or deselects a palette swatch. */
    val onToggleColour: (Int) -> Unit = {},
    /** Opens wallpapers similar to this one; null hides the action. */
    val onOpenSimilar: (() -> Unit)? = null,
    /** Opens a library wallpaper from a duplicate hint. */
    val onOpenWallpaper: (WallpaperSummary) -> Unit = {},
    /** Hides a tag from the provider's feeds (long press or accessibility action on a tag). */
    val onHideTag: ((Tag) -> Unit)? = null,
)

/**
 * The result session the viewer pages through. Null means a single wallpaper (the summary of
 * the state). [current] is the settled page: the page whose metadata, original and actions the
 * state describes.
 */
class DetailPages(
    val items: List<WallpaperSummary>,
    val state: PagerState,
    val current: WallpaperKey,
    /** The next remote page failed while the user is at the end: offer a retry. */
    val loadMoreFailed: Boolean = false,
    val onRetryLoadMore: () -> Unit = {},
)

/**
 * Stateless detail screen: the image is the protagonist and the controls float over it on scrims.
 * One tap on the image hides or shows the chrome and the system bars. Horizontal swipes page
 * through [pages]; the flight to and from the source tile ([heroOrigin]) is a transform of the
 * viewer itself driven by the navigation transition (`SharedImageFlight`): during a predictive
 * back it follows the gesture progress, and a cancelled gesture returns to the same viewer.
 *
 * @param collectionSheet slot for the add-to-collection sheet (owned by the library feature).
 */
@Composable
fun DetailContent(
    state: DetailUiState,
    callbacks: DetailCallbacks,
    snackbarHostState: SnackbarHostState,
    collectionSheet: @Composable (WallpaperSummary, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    heroOrigin: String = "",
    pages: DetailPages? = null,
) {
    // The chrome and sheets use the active app scheme (approved palette or Material You, light or
    // dark). Only the on-image text and scrims keep fixed on-image roles (`AppTheme.colors`).
    val single = rememberPagerState { 1 }
    val resolved = pages ?: DetailPages(listOf(state.summary), single, state.summary.key)
    DetailBody(state, callbacks, snackbarHostState, collectionSheet, modifier, heroOrigin, resolved)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailBody(
    state: DetailUiState,
    callbacks: DetailCallbacks,
    snackbarHostState: SnackbarHostState,
    collectionSheet: @Composable (WallpaperSummary, () -> Unit) -> Unit,
    modifier: Modifier,
    heroOrigin: String,
    pages: DetailPages,
) {
    val context = LocalContext.current
    val summary = state.summary
    val scope = rememberCoroutineScope()
    var immersive by rememberSaveable { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var showCollection by rememberSaveable { mutableStateOf(false) }
    // A retry reloads the page it was pressed on; a new page starts clean.
    var reloadKey by remember(pages.current) { mutableIntStateOf(0) }
    var imageState by remember { mutableStateOf(ViewerImageState(previewLoading = true, failed = false)) }
    // Screen-reader users cannot tap the image to bring the controls back: keep them visible.
    val touchExploration = remember { context.touchExplorationEnabled() }
    val chromeVisible = !immersive || touchExploration

    DetailSystemBars(immersive = immersive && !touchExploration)

    // Flight to and from the source tile: 0 = open, 1 = at the tile. Read in layer blocks only.
    // A held predictive back gesture drives the flight directly: the dispatcher reports its progress.
    val backTransition = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher?.transitionState?.collectAsState()
    val flight = rememberViewerTransitionProgress(
        visibilityScope = LocalHeroVisibilityScope.current,
        gestureProgress = { (backTransition?.value as? NavigationEventTransitionState.InProgress)?.latestEvent?.progress },
    )
    val atRest by remember(flight) { derivedStateOf { flight.value <= 0f } }
    val registry = LocalSharedImageRegistry.current
    val heroKey = HeroKeys.wallpaper(summary.key, heroOrigin)
    // The source tile hides while its wallpaper is away from it (in flight), so the picture is never
    // drawn twice; it shows again when the flight ends at rest or when the viewer leaves.
    LaunchedEffect(registry, heroKey) {
        snapshotFlow { flight.value > 0f }.collect { away -> registry?.inFlight = if (away) heroKey else null }
    }
    DisposableEffect(registry, heroKey) { onDispose { if (registry?.inFlight == heroKey) registry.inFlight = null } }
    var viewerOrigin by remember { mutableStateOf(Offset.Zero) }
    var viewerSize by remember { mutableStateOf(IntSize.Zero) }
    val fittedInRoot: () -> Rect = {
        val (w, h) = ViewerLayers.fittedSize(viewerSize.width.toFloat(), viewerSize.height.toFloat(), summary.width, summary.height)
        val left = viewerOrigin.x + (viewerSize.width - w) / 2f
        val top = viewerOrigin.y + (viewerSize.height - h) / 2f
        Rect(left, top, left + w, top + h)
    }
    val reduced = isReducedMotion()
    // Chrome show/hide: the library's effects tween (shorter under reduced motion), never a spring.
    val chromeMotion = rememberMotionSpec(MotionPreset.Smooth)
    val chromeEnter = fadeIn(chromeMotion.effects())
    val chromeExit = fadeOut(chromeMotion.effects())

    val caption = captionOf(summary)
    val hazeState = rememberHazeState()
    var zoomed by remember { mutableStateOf(false) }
    val swipeState = rememberSwipeUpState()
    val showDetailsLabel = stringResource(R.string.details_show_details_action)
    val previousLabel = stringResource(R.string.details_previous_wallpaper)
    val nextLabel = stringResource(R.string.details_next_wallpaper)
    val pagerState = pages.state
    val actions = buildList {
        add(CustomAccessibilityAction(showDetailsLabel) { showInfo = true; true })
        if (pagerState.currentPage > 0) {
            add(CustomAccessibilityAction(previousLabel) { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }; true })
        }
        if (pagerState.currentPage < pages.items.lastIndex) {
            add(CustomAccessibilityAction(nextLabel) { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }; true })
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        // The black stage fades with the flight so the source screen shows through it.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - flight.value }.background(Color.Black))
        WallpaperPager(
            items = pages.items,
            state = pagerState,
            current = pages.current,
            original = state.original,
            scrollEnabled = !zoomed && !showInfo && atRest,
            contentDescription = {
                // An unknown size and category leave no caption: read just "Wallpaper".
                captionOf(it).takeIf { c -> c.isNotBlank() }
                    ?.let { c -> stringResource(R.string.details_image_cd, c) }
                    ?: stringResource(R.string.common_cd_wallpaper_no_description)
            },
            onTap = { immersive = !immersive },
            onImageState = { imageState = it },
            onZoomChange = { zoomed = it },
            reloadKey = reloadKey,
            modifier = Modifier
                .onGloballyPositioned {
                    viewerOrigin = it.positionInRoot()
                    viewerSize = it.size
                }
                .sharedImageFlight(
                    fitted = fittedInRoot,
                    target = { registry?.boundsOf(heroKey) },
                    progress = { flight.value },
                    targetCornerRadius = Radii.lg,
                    crossfade = reduced,
                )
                .swipeUpToOpen(swipeState, enabled = !zoomed && !showInfo && atRest, onOpen = { showInfo = true })
                .testTag(DetailTags.Pager)
                .semantics { customActions = actions }
                .graphicsLayer { translationY = swipeState.translationPx }
                .hazeSource(hazeState),
        )
        // Controls fade out over the first 40 % of a flight (never all at once on the first pixel
        // of a gesture) and come back with a cancelled one.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((ChromeFadeEnd - flight.value) / ChromeFadeEnd).coerceIn(0f, 1f) }) {
            ViewerStatus(image = imageState, original = state.original, onRetryOriginal = callbacks.onRetryOriginal)
            AnimatedVisibility(
                visible = chromeVisible,
                enter = chromeEnter,
                exit = chromeExit,
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box {
                    TopScrim()
                    DetailTopBar(
                        hazeState = hazeState,
                        providerName = state.providerName,
                        onBack = callbacks.onBack,
                        onOpenSource = { callbacks.onOpenSource(null) },
                        onCopyLink = callbacks.onCopyLink,
                    )
                }
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = chromeEnter,
                exit = chromeExit,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box {
                    BottomScrim(Modifier.align(Alignment.BottomCenter))
                    DetailBottomChrome(
                        caption = caption,
                        favourite = state.favourite,
                        download = state.download,
                        actions = DetailToolbarActions(
                            onShowInfo = { showInfo = true },
                            onToggleFavourite = callbacks.onToggleFavourite,
                            onAddToCollection = { showCollection = true },
                            onDownloadClick = callbacks.onDownloadClick,
                            onCancelDownload = callbacks.onCancelDownload,
                            onOpenSource = { callbacks.onOpenSource(null) },
                        ),
                        modifier = Modifier.align(Alignment.BottomCenter),
                        primary = DetailPrimaryAction(
                            showsDownload = state.showsDownloadAction,
                            access = state.downloadAccess,
                            providerName = state.providerName,
                        ),
                    )
                }
            }
            if (pages.loadMoreFailed && pagerState.currentPage == pages.items.lastIndex) {
                LoadMoreFailedChip(
                    onRetry = pages.onRetryLoadMore,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 112.dp),
                )
            }
            if (imageState.failed) {
                // A plain container, not a Surface: a Surface swallows every pointer event, and a
                // swipe that starts on this card must still page to the next wallpaper.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(Dimens.space24)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .testTag(DetailTags.ImageError),
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        ViewerFailureState(
                            failure = viewerFailureOf(state.downloadAccess),
                            providerName = state.providerName,
                            onRetry = { reloadKey++ },
                        )
                    }
                }
            }
        }
        // While the info sheet is open its own host shows the messages (one host at a time).
        if (!showInfo) {
            DetailSnackbarHost(
                snackbarHostState,
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 112.dp),
            )
        }
    }

    if (showInfo) {
        val infoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        val infoActions = DetailInfoActions(
            onOpenSource = callbacks.onOpenSource,
            onCopyLink = callbacks.onCopyLink,
            onOpenTag = callbacks.onOpenTag?.let { open ->
                { tag ->
                    showInfo = false
                    open(tag)
                }
            },
            onRetryMetadata = callbacks.onRetryMetadata,
            // The sheet stays open: the confirmation and its Undo show inside it.
            onHideTag = callbacks.onHideTag?.let { hide ->
                { tag ->
                    scope.launch { infoSheetState.expand() }
                    hide(tag)
                }
            },
            onFindColours = callbacks.onFindColours?.let { open ->
                { colours ->
                    showInfo = false
                    open(colours)
                }
            },
            onToggleColour = callbacks.onToggleColour,
            onOpenSimilar = callbacks.onOpenSimilar?.let { open ->
                {
                    showInfo = false
                    open()
                }
            },
            onOpenWallpaper = { other ->
                showInfo = false
                callbacks.onOpenWallpaper(other)
            },
        )
        AppModalBottomSheet(onDismissRequest = { showInfo = false }, sheetState = infoSheetState) {
            // A modal sheet is its own window above the viewer: its messages show in it.
            Box {
                DetailInfoContent(state = state, actions = infoActions)
                DetailSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(bottom = Dimens.space16))
            }
        }
    }
    if (showCollection) collectionSheet(summary) { showCollection = false }
    if (state.showSaveExplanation) {
        SaveExplanationSheet(
            providerName = state.providerName,
            onConfirm = callbacks.onConfirmSaveExplanation,
            onDismiss = callbacks.onDismissSaveExplanation,
        )
    }
}

@Composable
private fun DetailSnackbarHost(state: SnackbarHostState, modifier: Modifier) {
    SnackbarHost(
        hostState = state,
        snackbar = { DetailSnackbar(it) },
        modifier = modifier.padding(horizontal = Dimens.screenMargin),
    )
}

/** Progress of a flight at which the controls are fully faded out. */
private const val ChromeFadeEnd = 0.4f

/** "3840 × 2160 · General"; an unknown size (0 x 0) leaves the category alone, or nothing. */
@Composable
private fun captionOf(summary: WallpaperSummary): String {
    val resolution = if (summary.width > 0 && summary.height > 0) formatResolution(summary.width, summary.height) else null
    val category = summary.category?.let { stringResource(it.labelRes()) }
    return when {
        resolution != null && category != null -> stringResource(R.string.details_caption, resolution, category)
        else -> resolution ?: category.orEmpty()
    }
}

@Composable
private fun LoadMoreFailedChip(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = onRetry,
        label = { Text(stringResource(R.string.details_more_failed) + " " + stringResource(R.string.details_more_retry)) },
        leadingIcon = { Icon(AppIcons.Retry.regular, contentDescription = null, modifier = Modifier.size(18.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = AppTheme.colors.imageScrim.copy(alpha = 0.6f),
            labelColor = AppTheme.colors.onImage,
            leadingIconContentColor = AppTheme.colors.onImage,
        ),
        border = BorderStroke(1.dp, AppTheme.colors.onImage.copy(alpha = 0.3f)),
        modifier = modifier.testTag(DetailTags.LoadMoreRetry),
    )
}

private fun Context.touchExplorationEnabled(): Boolean =
    getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

/**
 * Light status and navigation bar icons over the image, and immersive mode while the chrome is
 * hidden. The previous appearance and visibility are restored when the screen leaves (the Flutter
 * app once left the bars hidden or dark after the viewer closed).
 */
@Composable
private fun DetailSystemBars(immersive: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = view.context.hostActivity()?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val previousStatus = controller.isAppearanceLightStatusBars
        val previousNavigation = controller.isAppearanceLightNavigationBars
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = previousStatus
            controller.isAppearanceLightNavigationBars = previousNavigation
        }
    }
    // A side effect, not a one-off: it runs after the theme's own system bar side effect, which
    // would otherwise leave dark icons over the black stage in the light theme.
    SideEffect {
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }
    DisposableEffect(controller, immersive) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (immersive) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        onDispose {}
    }
}

private tailrec fun Context.hostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> null
}
