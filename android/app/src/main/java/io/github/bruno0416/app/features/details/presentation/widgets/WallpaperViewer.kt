package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Size
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.image.LocalEngineImageLoader
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.state.OriginalState
import io.github.bruno0416.motion.isReducedMotion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import java.io.File

/** Test tags of the viewer. */
object ViewerTags {
    const val Viewer = "detail-viewer"
    const val OriginalRetry = "detail-viewer-original-retry"
}

/** Current zoom factor of the viewer (1 = fitted), exposed to semantics for tests and a11y tools. */
val ViewerZoomKey = SemanticsPropertyKey<Float>("ViewerZoom")
var SemanticsPropertyReceiver.viewerZoom by ViewerZoomKey

/** True once the zoomable layer draws an image (zoom gestures apply from then on). */
val ViewerImageShownKey = SemanticsPropertyKey<Boolean>("ViewerImageShown")
var SemanticsPropertyReceiver.viewerImageShown by ViewerImageShownKey

/** The best resource the stand-in shows (see [ViewerLayers]), exposed for tests. */
val ViewerLayerKey = SemanticsPropertyKey<ViewerLayer>("ViewerLayer")
var SemanticsPropertyReceiver.viewerLayer by ViewerLayerKey


/** Loading state of the preview layers (the original reports through [OriginalState]). */
data class ViewerImageState(val previewLoading: Boolean, val failed: Boolean)

/** Highest zoom, as a multiple of the fitted size. */
private const val MaxZoom = 4f

/** Zoom of a double tap from the fitted state. */
private const val DoubleTapZoom = 2.5f

/** Above this zoom fraction the image counts as zoomed (Back resets it first). */
private const val ZoomedFraction = 0.01f

/** Zoom fraction above which a user gesture counts as zooming for the hand-over cover. */
private const val UserZoomEpsilon = 0.001f

/**
 * The wallpaper, edge to edge and FIT (letterboxed, never cropped), with pinch zoom, double-tap
 * zoom, pan and fling by Telephoto, and a single tap that calls [onTap].
 *
 * Two layers with one geometry (rules in [ViewerLayers]): a fitted stand-in (thumbnail, preview and
 * original decoded to the viewport size, each with the best already-decoded resource as its
 * placeholder; layers only stack up) that covers the screen until the Telephoto layer draws, and
 * the Telephoto layer, which zooms the full-resolution original with region (sub-sampled) decoding
 * so an 8K image never decodes at full size into memory. Navigation transitions never swap or hide
 * the layers: the whole viewer is transformed by its host (`SharedImageFlight`), so the picture
 * that is on screen when a back gesture starts is the picture that moves, and an original that
 * arrives mid-gesture replaces the preview inside the same fitted bounds.
 *
 * The zoom state belongs to the wallpaper: a different [WallpaperSummary.key] starts fitted, and a
 * page that stops being [active] in a pager returns to the fitted state.
 *
 * @param original state of the full-resolution original; null when it is not requested for this
 * wallpaper (a neighbouring page of the pager shows the preview only).
 * @param active whether this viewer is the page the user is looking at: only it handles Back for
 * zoom and reports zoom and image state.
 * @param reloadKey changing it reloads the preview layers (retry after a failure).
 */
@Composable
fun WallpaperViewer(
    summary: WallpaperSummary,
    contentDescription: String,
    onTap: () -> Unit,
    onState: (ViewerImageState) -> Unit,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
    original: OriginalState? = OriginalState.Loading,
    active: Boolean = true,
    onZoomChange: (zoomed: Boolean) -> Unit = {},
) {
    key(summary.key) {
        ViewerStage(summary, contentDescription, onTap, onState, modifier, reloadKey, original, active, onZoomChange)
    }
}

@Composable
private fun ViewerStage(
    summary: WallpaperSummary,
    contentDescription: String,
    onTap: () -> Unit,
    onState: (ViewerImageState) -> Unit,
    modifier: Modifier,
    reloadKey: Int,
    original: OriginalState?,
    active: Boolean,
    onZoomChange: (Boolean) -> Unit,
) {
    val reduced = isReducedMotion()
    val scope = rememberCoroutineScope()
    val zoomable = rememberZoomableState(ZoomSpec(maxZoomFactor = MaxZoom))
    val imageState = rememberZoomableImageState(zoomable)
    val animation: AnimationSpec<Float> = remember(reduced) {
        if (reduced) snap() else spring(stiffness = Spring.StiffnessMediumLow)
    }
    val doubleTap = remember(animation) {
        DoubleClickToZoomListener { state, centroid ->
            if (state.isZoomed()) {
                state.resetZoom(animation)
            } else {
                // zoomTo() is relative to the original size: scale the fitted size instead, so a
                // double tap means 2.5x of what is on screen for every resolution.
                val fitted = state.contentTransformation.scaleMetadata.initialScale.scaleX
                state.zoomTo(fitted * DoubleTapZoom, centroid, animation)
            }
        }
    }
    var thumbLoaded by remember(reloadKey) { mutableStateOf(false) }
    var thumbFailed by remember(reloadKey) { mutableStateOf(false) }
    var previewLoaded by remember(reloadKey) { mutableStateOf(false) }
    var previewFailed by remember(reloadKey) { mutableStateOf(false) }
    var previewLoading by remember(reloadKey) { mutableStateOf(true) }
    var originalLoaded by remember(reloadKey) { mutableStateOf(false) }

    // System Back first resets the zoom (animated unless reduced motion), a second Back leaves.
    // Derived, so a pinch or zoom animation does not recompose the stage on every frame.
    val zoomed by remember(zoomable) { derivedStateOf { (zoomable.zoomFraction ?: 0f) > ZoomedFraction } }
    BackHandler(enabled = zoomed && active) { scope.launch { zoomable.resetZoom(animation) } }
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)
    LaunchedEffect(zoomed, active) { if (active) currentOnZoomChange(zoomed) }
    // A page the user swiped away from comes back fitted.
    LaunchedEffect(active) { if (!active && zoomable.isZoomed()) zoomable.resetZoom(snap()) }

    // Read in composition (a semantics block does not observe state); rounded so a zoom
    // animation does not recompose the stage on every frame.
    val semanticsZoom by remember(zoomable) {
        derivedStateOf { kotlin.math.round(zoomable.userZoom() * 10f) / 10f }
    }

    // Preview -> original hand-over of the zoomable layer (see ViewerLayers.coverVisible).
    val originalPathForHandover = (original as? OriginalState.Ready)?.path
    var zoomOriginalDecoded by remember(reloadKey, originalPathForHandover) { mutableStateOf(false) }
    var handoverSettled by remember(reloadKey, originalPathForHandover) { mutableStateOf(false) }
    LaunchedEffect(reloadKey, originalPathForHandover) {
        if (originalPathForHandover == null) return@LaunchedEffect
        snapshotFlow { ViewerLayers.handoverSettled(zoomOriginalDecoded, imageState.isImageDisplayedInFullQuality) }
            .first { it }
        repeat(ViewerLayers.SETTLE_FRAMES) { withFrameNanos { } }
        handoverSettled = true
    }
    val handoverPending = originalPathForHandover != null && !handoverSettled
    // Any user zoom, however small, reveals the zoomable layer (derived: no recomposition per frame).
    val userZooming by remember(zoomable) { derivedStateOf { (zoomable.zoomFraction ?: 0f) > UserZoomEpsilon } }

    val imageShown = imageState.isImageDisplayed
    val visibleLayer = ViewerLayers.visible(thumbLoaded, previewLoaded, originalLoaded)
    val failed = previewFailed && thumbFailed && !originalLoaded
    if (active) LaunchedEffectState(previewLoading && !previewFailed && !originalLoaded, failed, onState)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag(ViewerTags.Viewer)
            .semantics {
                this.contentDescription = contentDescription
                viewerZoom = semanticsZoom
                viewerImageShown = imageShown
                viewerLayer = visibleLayer
            },
    ) {
        val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
        if (constraints.hasBoundedWidth && constraints.hasBoundedHeight && viewport.width > 0 && viewport.height > 0) {
            val context = LocalContext.current
            val density = LocalDensity.current
            val loader = LocalEngineImageLoader.current ?: SingletonImageLoader.get(context)
            val (fittedWidth, fittedHeight) = ViewerLayers.fittedSize(
                viewport.width.toFloat(),
                viewport.height.toFloat(),
                summary.width,
                summary.height,
            )
            val fitted = with(density) { DpSize(fittedWidth.toDp(), fittedHeight.toDp()) }
            val originalPath = (original as? OriginalState.Ready)?.path
            val originalKey = remember(summary.key) { "original:${summary.key.providerId}:${summary.key.externalId}" }
            val thumbnail = remember(summary) { EngineImage.thumbnailOf(summary) }
            val preview = remember(summary) { EngineImage.previewOf(summary) }

            // Zoomable layer: region decoding of the original (the preview until it is ready, so
            // zoom works at once). The request changes once, preview -> original, and always uses
            // the best decoded resource as placeholder, so the swap keeps the same fitted geometry.
            val request = remember(originalPath, reloadKey, context) {
                val builder = ImageRequest.Builder(context)
                val previewInMemory = loader.memoryCache?.get(MemoryCache.Key(preview.cacheKey)) != null
                if (originalPath != null) {
                    // Telephoto keeps the request's listener: its own decode of the original is
                    // the first condition of a settled hand-over.
                    builder.listener(onSuccess = { _, _ -> zoomOriginalDecoded = true })
                    builder.data(File(originalPath)).placeholderMemoryCacheKey(
                        if (loader.memoryCache?.get(MemoryCache.Key(originalKey)) != null) {
                            originalKey
                        } else {
                            ViewerLayers.placeholderKey(previewInMemory, preview.cacheKey, thumbnail.cacheKey)
                        },
                    )
                } else {
                    builder.data(preview).memoryCacheKey(preview.cacheKey)
                        .placeholderMemoryCacheKey(ViewerLayers.placeholderKey(previewInMemory, preview.cacheKey, thumbnail.cacheKey))
                }
                builder.build()
            }
            ZoomableAsyncImage(
                model = request,
                contentDescription = null,
                imageLoader = loader,
                state = imageState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (ViewerLayers.zoomableHidden(handoverPending, userZooming, visibleLayer != ViewerLayer.None)) 0f else 1f
                    },
                contentScale = ContentScale.Fit,
                // With nothing drawn there is nothing to zoom: leave drags to the pager, so a page
                // whose layers all failed (offline, uncached) never traps the user.
                gesturesEnabled = imageState.isImageDisplayed,
                onClick = { onTap() },
                onDoubleClick = doubleTap,
            )

            // Stand-in: the image's own fitted rectangle, drawn above the zoomable layer until that
            // layer shows and while it hands over from the preview to the original. It has no
            // pointer input, so gestures always reach the zoomable layer below.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(fitted)
                    .graphicsLayer {
                        alpha = if (ViewerLayers.coverVisible(imageState.isImageDisplayed, handoverPending, userZooming)) 1f else 0f
                    },
            ) {
                // Decoded at the viewport size: the stand-in is only ever drawn fitted. The grid's
                // decode of the thumbnail (smaller) is the placeholder, so it shows at once.
                val target = Size(Dimension(viewport.width), Dimension(viewport.height))
                if (ViewerLayers.keepLowerLayers(originalLoaded)) {
                    LayerImage(thumbnail, thumbnail.cacheKey, thumbnail.cacheKey, target, reloadKey, loader) { state ->
                        thumbLoaded = state is AsyncImagePainter.State.Success
                        thumbFailed = state is AsyncImagePainter.State.Error
                    }
                    LayerImage(preview, preview.cacheKey, thumbnail.cacheKey, target, reloadKey, loader) { state ->
                        previewLoaded = state is AsyncImagePainter.State.Success
                        previewFailed = state is AsyncImagePainter.State.Error
                        previewLoading = state is AsyncImagePainter.State.Loading || state is AsyncImagePainter.State.Empty
                    }
                }
                if (originalPath != null) {
                    LayerImage(File(originalPath), originalKey, preview.cacheKey, target, reloadKey, loader) { state ->
                        // Sticky: once the original is on screen it stays the visible resource.
                        if (state is AsyncImagePainter.State.Success) originalLoaded = true
                    }
                }
            }
        }
    }
}

private fun ZoomableState.isZoomed(): Boolean = (zoomFraction ?: 0f) > ZoomedFraction

/** Zoom as a multiple of the fitted size (1 = fitted); 1 while the content is not laid out yet. */
private fun ZoomableState.userZoom(): Float =
    if (contentTransformation.isSpecified) contentTransformation.scaleMetadata.userZoom else 1f

@Composable
private fun LayerImage(
    image: Any,
    cacheKey: String,
    placeholderKey: String,
    size: Size,
    reloadKey: Int,
    loader: coil3.ImageLoader,
    onState: (AsyncImagePainter.State) -> Unit,
) {
    val context = LocalContext.current
    val request = remember(image, cacheKey, placeholderKey, size, reloadKey, context) {
        ImageRequest.Builder(context)
            .data(image)
            .memoryCacheKey(cacheKey)
            .placeholderMemoryCacheKey(placeholderKey)
            .size(size)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
        onState = onState,
    )
}

/** Reports the image state to the host without recomposing it on unrelated changes. */
@Composable
private fun LaunchedEffectState(loading: Boolean, failed: Boolean, onState: (ViewerImageState) -> Unit) {
    LaunchedEffect(loading, failed) { onState(ViewerImageState(loading, failed)) }
}
