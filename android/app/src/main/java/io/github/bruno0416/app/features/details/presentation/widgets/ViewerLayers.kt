package io.github.bruno0416.app.features.details.presentation.widgets

import kotlin.math.min

/** The best image resource the viewer has on screen, from worst to best. */
enum class ViewerLayer { None, Thumbnail, Preview, Original }

/**
 * Pure rules of the viewer's two image surfaces:
 *
 * - the **stand-in**: a stack of fitted layers (thumbnail, preview, original decoded to the
 *   viewport size) that covers the screen until the zoomable layer draws. Each layer shows the
 *   best already-decoded resource as its placeholder (the grid thumbnail is in memory), and layers
 *   only stack upwards, so the visible resource never goes back to a worse one;
 * - the **zoomable layer** (Telephoto, region decoding of the original) that handles zoom and pan.
 */
object ViewerLayers {

    /** What the stand-in shows, given which layers finished loading. */
    fun visible(thumbnailLoaded: Boolean, previewLoaded: Boolean, originalLoaded: Boolean): ViewerLayer = when {
        originalLoaded -> ViewerLayer.Original
        previewLoaded -> ViewerLayer.Preview
        thumbnailLoaded -> ViewerLayer.Thumbnail
        else -> ViewerLayer.None
    }

    /**
     * Whether the thumbnail and preview layers stay composed. Once the original is on screen they
     * are dropped (memory), and the original never gives way to them again.
     */
    fun keepLowerLayers(originalLoaded: Boolean): Boolean = !originalLoaded

    /**
     * Whether the stand-in draws. It covers the screen only until the zoomable layer shows its
     * first frame (same fitted geometry and the same resources, so the hand-over is invisible);
     * afterwards it would be overdraw, and around a zoomed picture it would show at the fitted size.
     * Transitions never change it: the viewer flies as one surface (see `SharedImageFlight`), so the
     * picture on screen when a back gesture starts is the picture that moves.
     */
    fun standInVisible(zoomableDisplayed: Boolean): Boolean = !zoomableDisplayed

    /**
     * Whether the stand-in draws, including the preview -> original hand-over of the zoomable layer.
     *
     * When the original arrives, Telephoto swaps its preview painter for region decoding and learns
     * the full image size asynchronously; for one frame it can draw the sharp original at the wrong
     * scale and offset (measured 2026-12-12: about 1.15x, ~110 px lower, on a cold cache). The
     * stand-in, drawn above the zoomable layer with the image's own fitted geometry, therefore keeps
     * covering it while [handoverPending] (original requested, not yet settled in full quality).
     * A user zoom ([userZooming]) reveals the zoomable layer at once, so gestures always show.
     */
    fun coverVisible(zoomableDisplayed: Boolean, handoverPending: Boolean, userZooming: Boolean): Boolean =
        standInVisible(zoomableDisplayed) || (handoverPending && !userZooming)

    /**
     * Whether the zoomable layer is hidden (alpha 0, still laid out and decoding) during the
     * hand-over. Its wrong-scale frame can extend past the fitted rectangle into the letterbox
     * (measured 2026-12-12), where the cover cannot hide it; the cover shows the same picture, so
     * hiding the zoomable layer changes nothing on screen. Only when the cover has something to
     * show ([coverHasContent]) and the user is not zooming.
     */
    fun zoomableHidden(handoverPending: Boolean, userZooming: Boolean, coverHasContent: Boolean): Boolean =
        handoverPending && !userZooming && coverHasContent

    /**
     * The hand-over is settled once the zoomable layer decoded the original itself
     * ([originalDecoded]) and draws it in full quality; the caller then waits [SETTLE_FRAMES] more
     * frames so the region decoder's size change has been drawn under the cover.
     */
    fun handoverSettled(originalDecoded: Boolean, fullQuality: Boolean): Boolean = originalDecoded && fullQuality

    /** Frames the cover stays after [handoverSettled] first holds. */
    const val SETTLE_FRAMES: Int = 2

    /**
     * Which preview-stage resource placeholders the zoomable layer uses while its own request loads:
     * the preview when it is already decoded in memory, otherwise the grid thumbnail. Never a worse
     * image than what is on screen.
     */
    fun placeholderKey(previewInMemory: Boolean, previewKey: String, thumbnailKey: String): String =
        if (previewInMemory) previewKey else thumbnailKey

    /**
     * Size of an image of [imageWidth] x [imageHeight] fitted (letterboxed) into the viewport, in
     * the viewport's units. Unknown image dimensions fill the viewport.
     */
    fun fittedSize(viewportWidth: Float, viewportHeight: Float, imageWidth: Int, imageHeight: Int): Pair<Float, Float> {
        if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return viewportWidth to viewportHeight
        }
        val scale = min(viewportWidth / imageWidth, viewportHeight / imageHeight)
        return imageWidth * scale to imageHeight * scale
    }
}
