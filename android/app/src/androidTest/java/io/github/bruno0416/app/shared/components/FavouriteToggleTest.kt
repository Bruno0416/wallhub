package io.github.bruno0416.app.shared.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The on-image favourite toggle keeps one geometry in both states (node size, container, heart ink
 * bounds), never draws a smaller heart while it changes, exposes checkbox semantics under one
 * stable name, and gives haptic feedback only for taps the screen accepted.
 */
class FavouriteToggleTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var checked by mutableStateOf(false)
    private val changes = mutableListOf<Boolean>()
    private var offColour = Color.Unspecified
    private var onColour = Color.Unspecified
    private val haptics = object : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    /**
     * [followTaps]: the screen applies the change (an optimistic ViewModel). [accept]: what the
     * screen answers to a tap (false while an earlier change of the same wallpaper is saving).
     */
    private fun show(initial: Boolean, followTaps: Boolean = true, accept: Boolean = true) {
        checked = initial
        rule.setContent {
            AppTheme {
                offColour = MaterialTheme.colorScheme.onSurfaceVariant
                onColour = AppTheme.colors.favourite
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    // A dark, uniform "picture" so the frosted disc and the heart have stable colours.
                    Box(Modifier.size(120.dp)) {
                        val haze = rememberHazeState()
                        Box(Modifier.fillMaxSize().hazeSource(haze).background(Picture))
                        FavouriteToggle(
                            checked = checked,
                            onCheckedChange = { next ->
                                changes += next
                                if (followTaps && accept) checked = next
                                accept
                            },
                            hazeState = haze,
                            modifier = Modifier.align(Alignment.Center).testTag(Tag),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun bothStatesShareOneNodeSizeOfAtLeastTheTouchTarget() {
        show(initial = false)
        val off = rule.onNodeWithTag(Tag).getBoundsInRoot()
        checked = true
        rule.waitForIdle()
        val on = rule.onNodeWithTag(Tag).getBoundsInRoot()

        assertEquals(off, on)
        assertTrue("touch target ${off.width}", off.width >= 48.dp && off.height >= 48.dp)
    }

    @Test
    fun tapTogglesTheCheckboxStateUnderOneStableName() {
        show(initial = false)
        val node = rule.onNodeWithTag(Tag)
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
        node.assertIsOff().assertContentDescriptionEquals(str(R.string.common_cd_favourite))

        node.performClick()

        assertEquals(listOf(true), changes)
        node.assertIsOn().assertContentDescriptionEquals(str(R.string.common_cd_favourite))

        node.performClick()

        assertEquals(listOf(true, false), changes)
        node.assertIsOff().assertContentDescriptionEquals(str(R.string.common_cd_favourite))
    }

    @Test
    fun anAcceptedTapPlaysTheToggleHaptic() {
        show(initial = false)
        rule.onNodeWithTag(Tag).performClick()
        rule.onNodeWithTag(Tag).performClick()

        assertEquals(listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff), haptics.played)
    }

    @Test
    fun anIgnoredTapIsSilent() {
        // The ViewModel is still saving an earlier change of this wallpaper and ignores the tap.
        show(initial = false, accept = false)
        rule.onNodeWithTag(Tag).performClick()
        rule.waitForIdle()

        assertEquals(listOf(true), changes)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
        rule.onNodeWithTag(Tag).assertIsOff()
    }

    @Test
    fun aValueThatArrivesFromDataGivesNoHaptic() {
        // The stored state loads after the first frame (false -> true): no tap, so no feedback.
        show(initial = false)
        checked = true
        rule.waitForIdle()

        rule.onNodeWithTag(Tag).assertIsOn()
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
    }

    @Test
    fun aRejectedChangeShowsThePersistedStateAgain() {
        // The ViewModel refuses (or rolls back): the toggle reflects `checked`, never its own guess.
        show(initial = false, followTaps = false)
        rule.onNodeWithTag(Tag).performClick()
        rule.waitForIdle()

        assertEquals(listOf(true), changes)
        rule.onNodeWithTag(Tag).assertIsOff()
    }

    @Test
    fun heartInkBoundsAreTheSameInBothStates() {
        show(initial = false)
        rule.waitForIdle()
        val off = inkBounds(rule.onNodeWithTag(Tag).captureToImage())
        checked = true
        rule.waitForIdle()
        val on = inkBounds(rule.onNodeWithTag(Tag).captureToImage())

        assertTrue("off ink $off", off.width > 0 && off.height > 0)
        assertTrue("ink width off=${off.width} on=${on.width}", abs(off.width - on.width) <= InkTolerancePx)
        assertTrue("ink height off=${off.height} on=${on.height}", abs(off.height - on.height) <= InkTolerancePx)
        assertTrue("ink centre x off=${off.centerX} on=${on.centerX}", abs(off.centerX - on.centerX) <= InkTolerancePx)
        assertTrue("ink centre y off=${off.centerY} on=${on.centerY}", abs(off.centerY - on.centerY) <= InkTolerancePx)
    }

    @Test
    fun theHeartNeverShrinksWhileItChanges() {
        show(initial = false)
        rule.waitForIdle()
        val rest = inkBounds(rule.onNodeWithTag(Tag).captureToImage())
        rule.mainClock.autoAdvance = false
        checked = true
        repeat(FramesToWatch) {
            rule.mainClock.advanceTimeByFrame()
            val frame = inkBounds(rule.onNodeWithTag(Tag).captureToImage())
            assertTrue(
                "frame $it: ink ${frame.width}x${frame.height} smaller than rest ${rest.width}x${rest.height}",
                frame.width >= rest.width - InkTolerancePx && frame.height >= rest.height - InkTolerancePx,
            )
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val settled = inkBounds(rule.onNodeWithTag(Tag).captureToImage())
        assertTrue("settled ${settled.width} vs rest ${rest.width}", abs(settled.width - rest.width) <= InkTolerancePx)
    }

    @Test
    fun atRestOnlyTheGlyphOfTheCurrentStateIsComposed() {
        show(initial = false)
        rule.waitForIdle()
        assertGlyphs(outline = 1, filled = 0)
        rule.onNodeWithTag(Tag).performClick()
        rule.waitForIdle()
        assertGlyphs(outline = 0, filled = 1)
        // Fast taps: still exactly one glyph once the taps settle.
        repeat(5) { rule.onNodeWithTag(Tag).performClick() }
        rule.waitForIdle()
        assertGlyphs(outline = 1, filled = 0)
    }

    @Test
    fun theFilledHeartIsEntirelyFavouriteRedWithNoOutlineOfAnotherColour() {
        // RC-01: the on-image outline used to stay drawn around the red fill (a double stroke).
        show(initial = true)
        rule.waitForIdle()
        val image = rule.onNodeWithTag(Tag).captureToImage()
        val (disc, ink) = inkPixels(image)
        assertTrue("no ink", ink.isNotEmpty())
        // Every ink pixel is the red, or an antialiased blend of the red with the glass beneath.
        val worst = ink.maxOf { offBlendLine(it, disc, onColour) }
        assertTrue("a pixel is off the red/glass blend by $worst (outline of another colour)", worst <= BlendTolerance)
        val reddest = ink.minOf { distance(it, onColour) }
        assertTrue("the fill is not the favourite colour ($reddest)", reddest <= ColourTolerance)
    }

    @Test
    fun theOutlineHeartIsOnSurfaceVariant() {
        show(initial = false)
        rule.waitForIdle()
        val (disc, ink) = inkPixels(rule.onNodeWithTag(Tag).captureToImage())
        assertTrue("no ink", ink.isNotEmpty())
        val strongest = ink.maxBy { distance(it, disc) }
        assertTrue("outline $strongest vs onSurfaceVariant $offColour", distance(strongest, offColour) <= ColourTolerance)
        val worst = ink.maxOf { offBlendLine(it, disc, offColour) }
        assertTrue("off-blend $worst", worst <= BlendTolerance)
    }

    private fun assertGlyphs(outline: Int, filled: Int) {
        assertEquals("outline glyphs", outline, rule.onAllNodesWithTag(FavouriteTags.Outline, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("filled glyphs", filled, rule.onAllNodesWithTag(FavouriteTags.Filled, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** The disc colour and the heart's pixels (far from the disc) in the square around the centre. */
    private fun inkPixels(image: ImageBitmap): Pair<Color, List<Color>> {
        val pixels = image.toPixelMap()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val cx = image.width / 2
        val cy = image.height / 2
        val disc = pixels[cx, cy - (DiscSampleOffsetDp * density).roundToInt()]
        val half = (InkSearchHalfDp * density).roundToInt()
        val ink = buildList {
            for (y in (cy - half)..(cy + half)) for (x in (cx - half)..(cx + half)) {
                val p = pixels[x, y]
                if (distance(p, disc) > InkThreshold) add(p)
            }
        }
        return disc to ink
    }

    /** Distance of [p] from the segment [a]..[b] in RGB (0 when p is a blend of the two). */
    private fun offBlendLine(p: Color, a: Color, b: Color): Float {
        val d = floatArrayOf(b.red - a.red, b.green - a.green, b.blue - a.blue)
        val v = floatArrayOf(p.red - a.red, p.green - a.green, p.blue - a.blue)
        val len2 = d.indices.sumOf { (d[it] * d[it]).toDouble() }.toFloat()
        val t = if (len2 == 0f) 0f else (d.indices.sumOf { (d[it] * v[it]).toDouble() }.toFloat() / len2).coerceIn(0f, 1f)
        return d.indices.maxOf { abs(v[it] - t * d[it]) }
    }

    private data class Ink(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = if (right < left) 0 else right - left + 1
        val height get() = if (bottom < top) 0 else bottom - top + 1
        val centerX get() = (left + right) / 2f
        val centerY get() = (top + bottom) / 2f
    }

    /**
     * Bounding box of the heart: pixels inside a square around the centre (clear of the disc's
     * edge) whose colour is far from the disc colour, sampled between the heart and the rim.
     */
    private fun inkBounds(image: ImageBitmap): Ink {
        val pixels = image.toPixelMap()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val cx = image.width / 2
        val cy = image.height / 2
        val disc = pixels[cx, cy - (DiscSampleOffsetDp * density).roundToInt()]
        val half = (InkSearchHalfDp * density).roundToInt()
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = Int.MIN_VALUE
        var bottom = Int.MIN_VALUE
        for (y in (cy - half)..(cy + half)) {
            for (x in (cx - half)..(cx + half)) {
                if (distance(pixels[x, y], disc) > InkThreshold) {
                    left = minOf(left, x)
                    right = maxOf(right, x)
                    top = minOf(top, y)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        return Ink(left, top, right, bottom)
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    private companion object {
        const val Tag = "favourite-toggle"
        val Picture = Color(0xFF203040)
        const val InkTolerancePx = 2
        const val InkThreshold = 0.16f
        const val DiscSampleOffsetDp = 15f
        const val InkSearchHalfDp = 13f
        const val FramesToWatch = 30
        const val BlendTolerance = 0.09f
        const val ColourTolerance = 0.08f
    }
}
