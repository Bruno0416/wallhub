package io.github.bruno0416.app.shared.components.menu

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MenuGeometryTest {

    // ---- Item corners ------------------------------------------------------------------------

    private fun corners(position: MenuItemPosition, selected: Boolean = false, hovered: Boolean = false, pressed: Boolean = false) =
        MenuShapeRules.itemCorners(position, selected, hovered, pressed)

    @Test
    fun outerCornersAreConcentricWithThePanel() {
        assertEquals(20f, MenuShapeRules.ITEM_OUTER, 0f)
        assertEquals(MenuShapeRules.PANEL_RADIUS - MenuShapeRules.PANEL_PADDING, MenuShapeRules.ITEM_OUTER, 0f)
    }

    @Test
    fun positionTableAtRest() {
        assertEquals(MenuItemCorners(20f, 20f, 6f, 6f), corners(MenuItemPosition.First))
        assertEquals(MenuItemCorners(6f, 6f, 6f, 6f), corners(MenuItemPosition.Middle))
        assertEquals(MenuItemCorners(6f, 6f, 20f, 20f), corners(MenuItemPosition.Last))
        assertEquals(MenuItemCorners(20f, 20f, 20f, 20f), corners(MenuItemPosition.Single))
    }

    @Test
    fun hoverRoundsInnerCornersTo8() {
        assertEquals(MenuItemCorners(20f, 20f, 8f, 8f), corners(MenuItemPosition.First, hovered = true))
        assertEquals(MenuItemCorners(8f, 8f, 8f, 8f), corners(MenuItemPosition.Middle, hovered = true))
        assertEquals(MenuItemCorners(8f, 8f, 20f, 20f), corners(MenuItemPosition.Last, hovered = true))
        assertEquals(MenuItemCorners(20f, 20f, 20f, 20f), corners(MenuItemPosition.Single, hovered = true))
    }

    @Test
    fun pressSharpensInnerCornersTo4AndWinsOverHover() {
        assertEquals(MenuItemCorners(20f, 20f, 4f, 4f), corners(MenuItemPosition.First, pressed = true))
        assertEquals(MenuItemCorners(4f, 4f, 4f, 4f), corners(MenuItemPosition.Middle, pressed = true, hovered = true))
        assertEquals(MenuItemCorners(4f, 4f, 20f, 20f), corners(MenuItemPosition.Last, pressed = true))
        assertEquals(MenuItemCorners(20f, 20f, 20f, 20f), corners(MenuItemPosition.Single, pressed = true))
    }

    @Test
    fun selectedItemIsFullyRoundedThenFollowsHoverAndPress() {
        for (position in MenuItemPosition.entries) {
            assertEquals(MenuItemCorners(20f, 20f, 20f, 20f), corners(position, selected = true))
        }
        assertEquals(MenuItemCorners(8f, 8f, 8f, 8f), corners(MenuItemPosition.Middle, selected = true, hovered = true))
        assertEquals(MenuItemCorners(4f, 4f, 4f, 4f), corners(MenuItemPosition.Middle, selected = true, pressed = true))
        assertEquals(MenuItemCorners(20f, 20f, 4f, 4f), corners(MenuItemPosition.First, selected = true, pressed = true))
    }

    @Test
    fun positionOfIndex() {
        assertEquals(MenuItemPosition.Single, MenuItemPosition.of(0, 1))
        assertEquals(MenuItemPosition.First, MenuItemPosition.of(0, 3))
        assertEquals(MenuItemPosition.Middle, MenuItemPosition.of(1, 3))
        assertEquals(MenuItemPosition.Last, MenuItemPosition.of(2, 3))
        assertEquals(MenuItemPosition.First, MenuItemPosition.of(0, 2))
        assertEquals(MenuItemPosition.Last, MenuItemPosition.of(1, 2))
    }

    // ---- Placement ---------------------------------------------------------------------------

    private val window = IntSize(1080, 2400)
    private val noInsets = IntRect(0, 0, 0, 0)
    private val area = IntRect(0, 0, 1080, 2400)
    private val maxHeight = 350
    private val gap = 8

    @Test
    fun areaSubtractsInsetsAndTheEdgeMargin() {
        // Status bar 100, navigation bar 50, cutout 30 on the left; 8 px margin.
        val insets = IntRect(30, 100, 0, 50)
        assertEquals(IntRect(38, 108, 1072, 2342), MenuPlacement.area(window, insets, edgeMargin = 8))
        // IME open: the bottom inset is the keyboard.
        assertEquals(IntRect(8, 108, 1072, 1492), MenuPlacement.area(window, IntRect(0, 100, 0, 900), edgeMargin = 8))
        assertNull(MenuPlacement.area(IntSize.Zero, noInsets, edgeMargin = 8))
    }

    @Test
    fun opensBelowWhenAFullPanelFits() {
        val anchor = IntRect(100, 1000, 300, 1100)
        assertEquals(MenuDirection.Below, MenuPlacement.direction(anchor, area, maxHeight))
    }

    @Test
    fun opensAboveOnlyWhenBelowIsShortAndAboveIsLarger() {
        // 200 px below, 2200 above.
        assertEquals(MenuDirection.Above, MenuPlacement.direction(IntRect(100, 2100, 300, 2200), area, maxHeight))
        // 300 px below (short) but only 100 above: stays below.
        val tallArea = IntRect(0, 0, 1080, 500)
        assertEquals(MenuDirection.Below, MenuPlacement.direction(IntRect(100, 100, 300, 200), tallArea, maxHeight))
        // Equal space: stays below.
        assertEquals(MenuDirection.Below, MenuPlacement.direction(IntRect(100, 200, 300, 300), tallArea, maxHeight))
    }

    @Test
    fun availableHeightIsCappedAndNeverNegative() {
        val anchor = IntRect(100, 1000, 300, 1100)
        assertEquals(350, MenuPlacement.availableHeight(anchor, area, MenuDirection.Below, gap, maxHeight))
        val low = IntRect(100, 2300, 300, 2380)
        assertEquals(12, MenuPlacement.availableHeight(low, area, MenuDirection.Below, gap, maxHeight))
        assertEquals(0, MenuPlacement.availableHeight(IntRect(0, 2399, 10, 2400), area, MenuDirection.Below, gap, maxHeight))
        assertEquals(292, MenuPlacement.availableHeight(IntRect(0, 300, 10, 400), area, MenuDirection.Above, gap, maxHeight))
    }

    @Test
    fun belowIsGapAwayAndStartAligned() {
        val anchor = IntRect(100, 1000, 300, 1100)
        val size = IntSize(400, 300)
        assertEquals(IntOffset(100, 1108), MenuPlacement.position(anchor, size, area, MenuDirection.Below, gap, LayoutDirection.Ltr))
        // RTL: the panel's right edge lines up with the anchor's right edge.
        val rtlAnchor = IntRect(700, 1000, 900, 1100)
        assertEquals(IntOffset(500, 1108), MenuPlacement.position(rtlAnchor, size, area, MenuDirection.Below, gap, LayoutDirection.Rtl))
    }

    @Test
    fun aboveIsGapAwayFromTheAnchorTop() {
        val anchor = IntRect(100, 2100, 300, 2200)
        val size = IntSize(400, 300)
        assertEquals(IntOffset(100, 2100 - 8 - 300), MenuPlacement.position(anchor, size, area, MenuDirection.Above, gap, LayoutDirection.Ltr))
    }

    @Test
    fun clampsInsideTheAreaRespectingInsets() {
        val insetArea = MenuPlacement.area(window, IntRect(0, 100, 0, 50), edgeMargin = 8)!!
        // Overflow button at the right edge: the panel shifts left to stay inside.
        val overflow = IntRect(980, 120, 1070, 210)
        val size = IntSize(560, 250)
        val pos = MenuPlacement.position(overflow, size, insetArea, MenuDirection.Below, gap, LayoutDirection.Ltr)
        assertEquals(IntOffset(1072 - 560, 218), pos)
        // Too low for the panel: clamped above the navigation bar inset.
        val low = IntRect(100, 2200, 300, 2300)
        val lowPos = MenuPlacement.position(low, size, insetArea, MenuDirection.Below, gap, LayoutDirection.Ltr)
        assertEquals(2342 - 250, lowPos.y)
        // Above near the status bar: clamped below it.
        val high = IntRect(100, 150, 300, 200)
        assertEquals(108, MenuPlacement.position(high, size, insetArea, MenuDirection.Above, gap, LayoutDirection.Ltr).y)
    }

    @Test
    fun aPanelLargerThanTheAreaIsPinnedToItsTopLeft() {
        val small = IntRect(8, 8, 208, 108)
        val pos = MenuPlacement.position(IntRect(50, 20, 60, 30), IntSize(400, 300), small, MenuDirection.Below, gap, LayoutDirection.Ltr)
        assertEquals(IntOffset(8, 8), pos)
    }
}
