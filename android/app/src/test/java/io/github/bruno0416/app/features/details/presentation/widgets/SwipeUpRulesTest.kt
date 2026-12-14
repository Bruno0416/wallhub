package io.github.bruno0416.app.features.details.presentation.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeUpRulesTest {
    private fun open(distance: Float, velocity: Float) =
        SwipeUpRules.shouldOpen(distance, velocity, distanceThresholdPx = 100f, velocityThresholdPx = 1000f)

    @Test fun opensPastDistance() = assertTrue(open(120f, 0f))

    @Test fun opensOnFastFlingBelowDistance() = assertTrue(open(30f, 2000f))

    @Test fun staysClosedBelowThresholds() = assertFalse(open(50f, 300f))

    @Test fun downwardDragNeverOpens() {
        assertFalse(open(-200f, -3000f))
        assertFalse(open(-200f, 3000f))
    }

    @Test fun zeroTravelNeverOpens() = assertFalse(open(0f, 5000f))

    @Test fun feedbackHasResistanceAndCap() {
        assertEquals(25f, SwipeUpRules.feedbackPx(100f, 48f), 0.001f)
        assertEquals(48f, SwipeUpRules.feedbackPx(1000f, 48f), 0.001f)
        assertEquals(0f, SwipeUpRules.feedbackPx(-50f, 48f), 0.001f)
    }
}
