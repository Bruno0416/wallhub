package io.github.bruno0416.app.features.details.presentation.widgets

import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** The fit card only reads the engine's result: tone from class and flags, crop as a whole percentage. */
class FitCardRulesTest {
    private fun fit(fitClass: FitClass, crop: Double = 0.0, upscaling: Boolean = false) =
        FitResult(scale = 1.0, cropFraction = crop, requiresUpscaling = upscaling, fitClass = fitClass)

    @Test
    fun strictClassesReadAsGood() {
        assertEquals(FitTone.Good, fitTone(fit(FitClass.Perfect)))
        assertEquals(FitTone.Good, fitTone(fit(FitClass.Excellent, crop = 0.08)))
    }

    @Test
    fun croppingClassesReadAsCropped() {
        assertEquals(FitTone.Cropped, fitTone(fit(FitClass.Compatible, crop = 0.2)))
        assertEquals(FitTone.Cropped, fitTone(fit(FitClass.Flexible, crop = 0.35)))
    }

    @Test
    fun theLoosestClassAndAnyUpscalingReadAsCaution() {
        assertEquals(FitTone.Caution, fitTone(fit(FitClass.Any, crop = 0.6)))
        assertEquals("upscaling wins over a perfect crop", FitTone.Caution, fitTone(fit(FitClass.Perfect, upscaling = true)))
    }

    @Test
    fun cropIsAWholePercentageWithinBounds() {
        assertEquals(0, fitCropPercent(fit(FitClass.Perfect, crop = 0.0)))
        assertEquals(0, fitCropPercent(fit(FitClass.Perfect, crop = 0.004)))
        assertEquals(23, fitCropPercent(fit(FitClass.Compatible, crop = 0.234)))
        assertEquals(100, fitCropPercent(fit(FitClass.Any, crop = 1.2)))
        assertEquals(0, fitCropPercent(fit(FitClass.Any, crop = -0.1)))
    }
}
