package io.github.bruno0416.app.features.explore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilterActions
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilters
import io.github.bruno0416.app.features.search.testCaps
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * RC-03: every control of the Explore filter row (dropdown anchors, colour chip, category chips)
 * has the same visible surface: same height, top, bottom and centre, in both selection states and at
 * larger font scales. The visible surface is measured on the rendered pixels (the pill against a
 * backdrop colour no pill uses), the touch target on the semantics bounds.
 */
class FilterRowGeometryTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var fontScale by mutableFloatStateOf(1f)
    private var query by mutableStateOf(SearchQuery(categories = listOf(WallpaperCategory.General)))

    private fun show() {
        rule.setContent {
            // Density 1: the whole row fits in the window, so every control can be captured.
            CompositionLocalProvider(LocalDensity provides Density(TestDensity, fontScale)) {
                AppTheme {
                    // Wide enough that the lazy row lays out every control at once.
                    Box(Modifier.requiredWidth(1080.dp).background(Backdrop).testTag(Row)) {
                        QuickFilters(
                            query = query,
                            capabilities = testCaps(),
                            hasScreen = true,
                            actions = QuickFilterActions(
                                onSort = {},
                                onTimeRange = {},
                                onCategory = { c ->
                                    query = query.copy(
                                        categories = if (c in query.categories) query.categories - c else query.categories + c,
                                    )
                                },
                            ),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun everyControlOfTheRowSharesOneVisibleHeightTopAndBottom() {
        show()
        val surfaces = measure()
        assertUniform(surfaces, expectedHeightPx = px(Dimens.chipHeight.value))
    }

    @Test
    fun selectingAChipKeepsTheGeometryOfTheRow() {
        show()
        val before = measure()
        rule.onNodeWithText("Anime").performClick()
        rule.onNodeWithText("General").performClick()
        rule.waitForIdle()
        val after = measure()
        assertUniform(after, expectedHeightPx = px(Dimens.chipHeight.value))
        // The visible pill is 36 dp; the layout reserves the 48 dp touch target around it.
        val row = rule.onNodeWithTag(Row).fetchSemanticsNode().boundsInRoot
        assertTrue("row ${row.height}", row.height >= px(Dimens.touchTarget.value) - 1)
        assertEquals("top", before.first().top, after.first().top)
        assertEquals("bottom", before.first().bottom, after.first().bottom)
    }

    @Test
    fun aTouchJustOutsideTheVisiblePillStillHitsIt() {
        show()
        // 4 dp above the visible pill: inside the 48 dp touch target, outside the 36 dp surface.
        rule.onNodeWithText("Anime").performTouchInput { click(Offset(centerX, -px(Dimens.space4.value))) }
        rule.waitForIdle()
        assertTrue(WallpaperCategory.Anime in query.categories)
    }

    @Test
    fun largerFontsGrowEveryControlTogether() {
        show()
        for (scale in listOf(1.3f, 2f)) {
            fontScale = scale
            rule.waitForIdle()
            val surfaces = measure()
            val height = surfaces.first().height
            assertTrue("height at $scale: $height", height >= px(Dimens.chipHeight.value) - 1)
            assertUniform(surfaces, expectedHeightPx = height.toFloat())
            report("fontScale $scale", surfaces)
        }
    }

    private data class Surface(val label: String, val touch: Rect, val top: Int, val bottom: Int) {
        val height get() = bottom - top + 1
        val centre get() = (top + bottom) / 2f
    }

    /** Visible surfaces (pixel spans) of every clickable control of the row. */
    private fun measure(): List<Surface> {
        val image: ImageBitmap = rule.onNodeWithTag(Row).captureToImage()
        val pixels = image.toPixelMap()
        val rowBounds = rule.onNodeWithTag(Row).fetchSemanticsNode().boundsInRoot
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filter { it.boundsInRoot.right <= rowBounds.left + image.width }
        assertTrue("controls found: ${nodes.size}", nodes.size >= MinControls)
        return nodes.map { node ->
            val b = node.boundsInRoot
            // A column one corner radius inside the start of the pill: the full height of its body.
            val x = (b.left - rowBounds.left + px(Dimens.chipHeight.value) / 2 + 1).roundToInt().coerceIn(0, image.width - 1)
            val y0 = (b.top - rowBounds.top).roundToInt().coerceAtLeast(0)
            val y1 = (b.bottom - rowBounds.top).roundToInt().coerceAtMost(image.height - 1)
            var top = -1
            var bottom = -1
            for (y in y0..y1) {
                if (!isBackdrop(pixels[x, y])) {
                    if (top < 0) top = y
                    bottom = y
                }
            }
            val label = node.config.toString().take(60)
            assertTrue("no visible surface for $label", top >= 0)
            Surface(label, b, top, bottom)
        }.also { report("measured", it) }
    }

    private fun assertUniform(surfaces: List<Surface>, expectedHeightPx: Float) {
        surfaces.forEach { s ->
            assertTrue("${s.label}: height ${s.height} vs $expectedHeightPx", abs(s.height - expectedHeightPx) <= TolerancePx)
            assertTrue("${s.label}: top ${s.top} vs ${surfaces.first().top}", abs(s.top - surfaces.first().top) <= TolerancePx)
            assertTrue("${s.label}: bottom ${s.bottom} vs ${surfaces.first().bottom}", abs(s.bottom - surfaces.first().bottom) <= TolerancePx)
            assertTrue("${s.label}: centre ${s.centre}", abs(s.centre - surfaces.first().centre) <= TolerancePx)
        }
    }

    private fun report(title: String, surfaces: List<Surface>) {
        val density = TestDensity
        android.util.Log.i(
            "FilterRowGeometry",
            "$title: " + surfaces.joinToString { "h=%.1fdp top=%d bottom=%d touch=%.1fdp".format(it.height / density, it.top, it.bottom, it.touch.height / density) },
        )
    }

    private fun px(dp: Float): Float = dp * TestDensity

    private fun isBackdrop(c: Color): Boolean =
        abs(c.red - Backdrop.red) < 0.06f && abs(c.green - Backdrop.green) < 0.06f && abs(c.blue - Backdrop.blue) < 0.06f

    private companion object {
        const val Row = "filter-row-host"
        val Backdrop = Color(0xFFFF00FF)
        const val TolerancePx = 1f
        const val TestDensity = 1f
        const val MinControls = 4
    }
}
