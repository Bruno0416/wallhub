package io.github.bruno0416.app.features.details.presentation.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerLayersTest {

    @Test fun visibleLayerIsTheBestLoaded() {
        assertEquals(ViewerLayer.None, ViewerLayers.visible(false, false, false))
        assertEquals(ViewerLayer.Thumbnail, ViewerLayers.visible(true, false, false))
        assertEquals(ViewerLayer.Preview, ViewerLayers.visible(true, true, false))
        assertEquals(ViewerLayer.Original, ViewerLayers.visible(false, false, true))
        assertEquals(ViewerLayer.Original, ViewerLayers.visible(true, true, true))
    }

    @Test fun lowerLayersAreDroppedOnceTheOriginalShows() {
        assertTrue(ViewerLayers.keepLowerLayers(originalLoaded = false))
        assertFalse(ViewerLayers.keepLowerLayers(originalLoaded = true))
    }

    @Test fun standInCoversOnlyUntilTheZoomableLayerDraws() {
        assertTrue(ViewerLayers.standInVisible(zoomableDisplayed = false))
        assertFalse(ViewerLayers.standInVisible(zoomableDisplayed = true))
    }

    @Test fun zoomablePlaceholderIsNeverWorseThanWhatIsInMemory() {
        assertEquals("p", ViewerLayers.placeholderKey(previewInMemory = true, previewKey = "p", thumbnailKey = "t"))
        assertEquals("t", ViewerLayers.placeholderKey(previewInMemory = false, previewKey = "p", thumbnailKey = "t"))
    }

    @Test fun fittedSizeLetterboxesWithoutCropping() {
        // Portrait 1080x2400 viewport, landscape 3840x2160 image: full width, letterboxed height.
        val (w, h) = ViewerLayers.fittedSize(1080f, 2400f, 3840, 2160)
        assertEquals(1080f, w, 0.01f)
        assertEquals(607.5f, h, 0.01f)
        // Tall image: full height.
        val (w2, h2) = ViewerLayers.fittedSize(1080f, 2400f, 1000, 4000)
        assertEquals(600f, w2, 0.01f)
        assertEquals(2400f, h2, 0.01f)
    }

    @Test fun unknownDimensionsFillTheViewport() {
        assertEquals(1080f to 2400f, ViewerLayers.fittedSize(1080f, 2400f, 0, 0))
    }

    @Test fun coverHoldsThroughTheOriginalHandOverUnlessTheUserZooms() {
        // Before the zoomable layer draws: always covered.
        assertTrue(ViewerLayers.coverVisible(zoomableDisplayed = false, handoverPending = false, userZooming = false))
        // Original requested, zoomable layer still settling: covered, so its one-frame size change
        // (preview size -> full image size) is never on screen.
        assertTrue(ViewerLayers.coverVisible(zoomableDisplayed = true, handoverPending = true, userZooming = false))
        // A user zoom reveals the zoomable layer immediately.
        assertFalse(ViewerLayers.coverVisible(zoomableDisplayed = true, handoverPending = true, userZooming = true))
        // Settled: no overdraw.
        assertFalse(ViewerLayers.coverVisible(zoomableDisplayed = true, handoverPending = false, userZooming = false))
    }

    @Test fun handOverSettlesOnlyOnTheZoomableLayersOwnFullQualityOriginal() {
        // The preview painter reports full quality too: not enough without the original decode.
        assertFalse(ViewerLayers.handoverSettled(originalDecoded = false, fullQuality = true))
        assertFalse(ViewerLayers.handoverSettled(originalDecoded = true, fullQuality = false))
        assertTrue(ViewerLayers.handoverSettled(originalDecoded = true, fullQuality = true))
        assertTrue(ViewerLayers.SETTLE_FRAMES >= 1)
    }

    @Test fun zoomableLayerHidesDuringHandOverOnlyBehindAPictureAndNeverWhileZooming() {
        assertTrue(ViewerLayers.zoomableHidden(handoverPending = true, userZooming = false, coverHasContent = true))
        assertFalse(ViewerLayers.zoomableHidden(handoverPending = true, userZooming = true, coverHasContent = true))
        assertFalse(ViewerLayers.zoomableHidden(handoverPending = true, userZooming = false, coverHasContent = false))
        assertFalse(ViewerLayers.zoomableHidden(handoverPending = false, userZooming = false, coverHasContent = true))
    }
}
