package io.github.bruno0416.app.shared.components.menu

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/**
 * Pure geometry of the expressive menu: item corner shapes and panel placement. No Compose runtime,
 * so every rule is unit-tested on the JVM (`MenuGeometryTest`).
 */

/** Place of an item in its menu; decides which corners are outer (concentric with the panel) or inner. */
enum class MenuItemPosition {
    Single, First, Middle, Last;

    companion object {
        /** Position of the item at [index] among [count] items. */
        fun of(index: Int, count: Int): MenuItemPosition = when {
            count <= 1 -> Single
            index <= 0 -> First
            index >= count - 1 -> Last
            else -> Middle
        }
    }
}

/** Corner radii of a menu item, in dp, clockwise from the top start corner. */
data class MenuItemCorners(val topStart: Float, val topEnd: Float, val bottomEnd: Float, val bottomStart: Float) {
    companion object {
        fun vertical(top: Float, bottom: Float): MenuItemCorners = MenuItemCorners(top, top, bottom, bottom)
    }
}

/** Shape metrics of the panel and its items, in dp. */
object MenuShapeRules {
    /** Corner radius of the panel. */
    const val PANEL_RADIUS: Float = 28f

    /** Inner padding of the panel (it scrolls with the list). */
    const val PANEL_PADDING: Float = 8f

    /** Outer item corners: concentric with the panel (28 - 8). */
    const val ITEM_OUTER: Float = PANEL_RADIUS - PANEL_PADDING

    /** Inner item corners (between two items) at rest. */
    const val ITEM_INNER: Float = 6f

    /** Inner item corners while hovered or keyboard-focused. */
    const val ITEM_INNER_HOVERED: Float = 8f

    /** Inner item corners while pressed. */
    const val ITEM_INNER_PRESSED: Float = 4f

    /**
     * Corners of an item. Outer corners (the panel side of the first and last items, every corner of
     * a single item) stay [ITEM_OUTER]. Inner corners are [ITEM_INNER] at rest, [ITEM_INNER_HOVERED]
     * when hovered or focused and [ITEM_INNER_PRESSED] when pressed; a selected item rounds its inner
     * corners fully ([ITEM_OUTER]) at rest and follows the same hover and press values.
     */
    fun itemCorners(position: MenuItemPosition, selected: Boolean, hovered: Boolean, pressed: Boolean): MenuItemCorners {
        val inner = when {
            pressed -> ITEM_INNER_PRESSED
            hovered -> ITEM_INNER_HOVERED
            selected -> ITEM_OUTER
            else -> ITEM_INNER
        }
        return when (position) {
            MenuItemPosition.Single -> MenuItemCorners.vertical(ITEM_OUTER, ITEM_OUTER)
            MenuItemPosition.First -> MenuItemCorners.vertical(ITEM_OUTER, inner)
            MenuItemPosition.Middle -> MenuItemCorners.vertical(inner, inner)
            MenuItemPosition.Last -> MenuItemCorners.vertical(inner, ITEM_OUTER)
        }
    }
}

/** Side of the anchor the panel opens on. */
enum class MenuDirection { Below, Above }

/** Placement rules of the panel, in pixels of the window. */
object MenuPlacement {

    /**
     * The area the panel may occupy: the window minus the [insets] (system bars, display cutout, IME:
     * left, top, right, bottom) and an [edgeMargin] on every side. `null` when the window size is
     * unknown.
     */
    fun area(window: IntSize, insets: IntRect, edgeMargin: Int): IntRect? {
        if (window.width <= 0 || window.height <= 0) return null
        val left = insets.left + edgeMargin
        val top = insets.top + edgeMargin
        val right = (window.width - insets.right - edgeMargin).coerceAtLeast(left)
        val bottom = (window.height - insets.bottom - edgeMargin).coerceAtLeast(top)
        return IntRect(left, top, right, bottom)
    }

    /**
     * Opens above only when there is not enough room below for a full panel ([maxHeight]) and there
     * is more room above than below; otherwise below.
     */
    fun direction(anchor: IntRect, area: IntRect, maxHeight: Int): MenuDirection {
        val spaceBelow = area.bottom - anchor.bottom
        val spaceAbove = anchor.top - area.top
        return if (spaceBelow < maxHeight && spaceAbove > spaceBelow) MenuDirection.Above else MenuDirection.Below
    }

    /** Tallest the panel may be on the chosen side: at most [maxHeight], never negative. */
    fun availableHeight(anchor: IntRect, area: IntRect, direction: MenuDirection, gap: Int, maxHeight: Int): Int {
        val space = when (direction) {
            MenuDirection.Below -> area.bottom - anchor.bottom - gap
            MenuDirection.Above -> anchor.top - area.top - gap
        }
        return space.coerceIn(0, maxHeight)
    }

    /**
     * Top-left position of a panel of [size]: [gap] away from the anchor on the chosen side,
     * start-aligned with the anchor (left edge in LTR, right edge in RTL), then clamped inside
     * [area]. A panel larger than the area is pinned to the area's top-left corner.
     */
    fun position(
        anchor: IntRect,
        size: IntSize,
        area: IntRect,
        direction: MenuDirection,
        gap: Int,
        layoutDirection: LayoutDirection,
    ): IntOffset {
        val startX = if (layoutDirection == LayoutDirection.Ltr) anchor.left else anchor.right - size.width
        val y = when (direction) {
            MenuDirection.Below -> anchor.bottom + gap
            MenuDirection.Above -> anchor.top - gap - size.height
        }
        return IntOffset(clamp(startX, area.left, area.right - size.width), clamp(y, area.top, area.bottom - size.height))
    }

    private fun clamp(value: Int, min: Int, max: Int): Int = if (max < min) min else value.coerceIn(min, max)
}
