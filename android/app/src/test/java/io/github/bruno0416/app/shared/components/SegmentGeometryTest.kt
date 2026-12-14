package io.github.bruno0416.app.shared.components

import io.github.bruno0416.motion.SelectionMotion
import io.github.bruno0416.motion.SelectionSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentGeometryTest {
    // Three 100-wide pills with 10 between them: 320 in total.
    private val geometry = SegmentGeometry(count = 3, segmentWidth = 100f, gap = 10f)

    private fun indicator(position: Float, stretch: Float = 0f) =
        SelectionMotion.span(position, 3, stretch, geometry::start, geometry::end)

    @Test
    fun segmentsAreEqualAndSeparatedByTheGap() {
        assertEquals(320f, geometry.total, 0f)
        assertEquals(110f, geometry.start(1), 0f)
        assertEquals(320f, geometry.end(2), 0f)
        val fromTotal = SegmentGeometry.fromTotal(count = 3, total = 320f, gap = 10f)
        assertEquals(100f, fromTotal.segmentWidth, 0f)
    }

    @Test
    fun physicalStartMirrorsInRightToLeft() {
        assertEquals(110f, geometry.physicalStart(110f, 210f, rtl = false), 0f)
        assertEquals(110f, geometry.physicalStart(110f, 210f, rtl = true), 0f)
        assertEquals(220f, geometry.physicalStart(0f, 100f, rtl = true), 0f)
    }

    @Test
    fun selectedPillIsFullyCoveredAndTheOthersNot() {
        val span = indicator(1f)
        assertEquals(0f..100f, geometry.localSpan(1, span, rtl = false))
        assertEmpty(geometry.localSpan(0, span, rtl = false))
        assertEmpty(geometry.localSpan(2, span, rtl = false))
    }

    @Test
    fun midwayEachPillIsCoveredOnTheSideFacingTheOther() {
        val span = indicator(0.5f) // translation only: 55..155
        assertEquals(SelectionSpan(55f, 155f), span)
        assertEquals(55f..100f, geometry.localSpan(0, span, rtl = false))
        assertEquals(0f..45f, geometry.localSpan(1, span, rtl = false))
        // Right to left the first pill sits on the right, so its covered part is on its left.
        assertEquals(0f..45f, geometry.localSpan(0, span, rtl = true))
        assertEquals(55f..100f, geometry.localSpan(1, span, rtl = true))
    }

    @Test
    fun stretchedIndicatorCoversMoreOfBothPills() {
        val plain = indicator(0.5f, stretch = 0f)
        val stretched = indicator(0.5f, stretch = SelectionMotion.IndicatorStretch)
        val plainCover = geometry.localSpan(0, plain, rtl = false).let { it.endInclusive - it.start }
        val stretchedCover = geometry.localSpan(0, stretched, rtl = false).let { it.endInclusive - it.start }
        assertTrue(stretchedCover > plainCover)
    }

    private fun assertEmpty(range: ClosedFloatingPointRange<Float>) = assertEquals(0f, range.endInclusive - range.start, 0f)
}
