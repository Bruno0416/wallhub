package io.github.bruno0416.app.shared.colorpicker

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ColorWheelStateTest {
    @Test fun opensWithInitialColour() {
        val s = ColorWheelState(0xEC679C)
        assertEquals(0xEC679C, s.rgb)
        assertTrue(s.hasSelection)
        assertFalse(s.isModified)
    }

    @Test fun noInitialHasNoSelectionUntilTouched() {
        val s = ColorWheelState(null)
        assertFalse(s.hasSelection)
        s.updateHue(10f)
        assertTrue(s.hasSelection)
    }

    @Test fun squareDragClampsAndReachesWhiteAndBlack() {
        val s = ColorWheelState(0xFF0000)
        s.updateSaturationAndValue(-3f, 9f)
        assertEquals(0xFFFFFF, s.rgb)
        s.updateSaturationAndValue(0.5f, -1f)
        assertEquals(0x000000, s.rgb)
    }

    @Test fun hueIsKeptThroughBlackAndGrey() {
        val s = ColorWheelState(0x0000FF)
        s.updateValue(0f)
        s.updateValue(1f)
        assertEquals(0x0000FF, s.rgb)
        s.updateRgb(0x808080)
        assertEquals(240f, s.hue, 0.5f)
        assertEquals(0x808080, s.rgb)
    }

    @Test fun updateRgbDrivesWheel() {
        val s = ColorWheelState(0xFF0000)
        s.updateRgb(0x00FF00)
        assertEquals(120f, s.hue, 0.01f)
        assertEquals(1f, s.saturation, 0f)
        assertEquals(1f, s.value, 0f)
    }

    @Test fun resetRestoresInitial() {
        val s = ColorWheelState(0x336699)
        s.updateHue(10f)
        assertTrue(s.isModified)
        s.reset()
        assertEquals(0x336699, s.rgb)
        assertFalse(s.isModified)
    }

    @Test fun resetWithoutInitialMeansNoColour() {
        val s = ColorWheelState(null)
        s.updateRgb(0x123456)
        assertTrue(s.hasSelection)
        s.reset()
        assertFalse(s.hasSelection)
        assertFalse(s.isModified)
    }

    @Test fun stepsWrapAndClamp() {
        val s = ColorWheelState(0xFF0000)
        s.stepHue(-10f)
        assertEquals(350f, s.hue, 0.01f)
        s.stepSaturation(5f)
        assertEquals(1f, s.saturation, 0f)
    }

    @Test fun resolverOnlySeesLastValueOfABurst() = runTest {
        val s = ColorWheelState(0xFF0000)
        val calls = mutableListOf<Int>()
        val job = launch { s.trackNearest({ calls += it; it and 0xF0F0F0 }, 120) }
        runCurrent()
        assertEquals(listOf(0xFF0000), calls) // first match is immediate
        s.updateHue(10f); advanceTimeBy(50)
        s.updateHue(20f); advanceTimeBy(50)
        s.updateHue(30f); advanceTimeBy(50)
        assertEquals(1, calls.size)
        advanceTimeBy(121)
        assertEquals(2, calls.size)
        assertEquals(s.rgb, calls.last())
        assertEquals(s.rgb and 0xF0F0F0, s.nearest)
        job.cancel()
    }

    @Test fun previousMatchStaysUntilNewOneArrives() = runTest {
        val s = ColorWheelState(0xFF0000)
        val job = launch { s.trackNearest({ delay(500); 0x111111 + it }, 120) }
        advanceTimeBy(600)
        val first = s.nearest
        assertEquals(0x111111 + 0xFF0000, first)
        s.updateHue(40f)
        advanceTimeBy(300) // debounced, resolver still running
        assertEquals(first, s.nearest)
        advanceTimeBy(400)
        assertEquals(0x111111 + s.rgb, s.nearest)
        job.cancel()
    }

    @Test fun resolverFailureKeepsPreviousMatch() = runTest {
        val s = ColorWheelState(0xFF0000)
        var fail = false
        val job = launch { s.trackNearest({ if (fail) error("boom") else 7 }, 10) }
        runCurrent()
        assertEquals(7, s.nearest)
        fail = true
        s.updateHue(100f)
        advanceTimeBy(50)
        assertEquals(7, s.nearest)
        job.cancel()
    }

    @Test fun noResolveWithoutSelection() = runTest {
        val s = ColorWheelState(null)
        var calls = 0
        val job = launch { s.trackNearest({ calls++; 1 }, 10) }
        advanceTimeBy(100)
        assertEquals(0, calls)
        assertNull(s.nearest)
        job.cancel()
    }

    @Test fun hexRoundTripThroughState() {
        val s = ColorWheelState(0xEC679C)
        assertEquals("#EC679C", ColorMath.formatHex(s.rgb))
    }
}
