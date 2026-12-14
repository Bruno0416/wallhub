package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import io.github.bruno0416.app.app.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ColorPickerContentTest {
    @get:Rule val rule = createComposeRule()

    private var applied: Int? = null
    private var cancelled = false
    private val resolved = mutableListOf<Int>()

    private fun show(initial: Int?) {
        rule.setContent {
            AppTheme {
                ColorPickerContent(
                    initial = initial,
                    resolver = { resolved += it; it and 0xF0F0F0 },
                    onApply = { applied = it },
                    onCancel = { cancelled = true },
                )
            }
        }
    }

    private fun SemanticsNodeInteraction.stateText(): String =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription).orEmpty()

    private fun yours() = rule.onNodeWithTag(ColorPickerTags.YourColour).stateText()

    @Test fun draggingSquareChangesPreview() {
        show(0xFF0000)
        assertEquals("#FF0000", yours())
        rule.onNodeWithTag(ColorPickerTags.Square).performTouchInput {
            swipe(Offset(width * 0.9f, height * 0.1f), Offset(width * 0.2f, height * 0.7f), durationMillis = 300)
        }
        rule.waitForIdle()
        assertNotEquals("#FF0000", yours())
        // Square and slider semantics follow the drag.
        val square = rule.onNodeWithTag(ColorPickerTags.Square).stateText()
        assertTrue(square, square.contains("20") || square.contains("2"))
    }

    @Test fun ringDragChangesHue() {
        show(0xFF0000)
        rule.onNodeWithTag(ColorPickerTags.Ring).performTouchInput {
            // Press on the ring at 6 o'clock: hue 90 (yellow-green).
            swipe(Offset(width / 2f, height - 10f), Offset(width / 2f, height - 12f), durationMillis = 100)
        }
        rule.waitForIdle()
        val hex = yours()
        val hsv = ColorMath.rgbToHsv(ColorMath.parseHex(hex)!!)
        assertEquals(90f, hsv.hue, 6f)
    }

    @Test fun ringSetProgressAdjustsHue() {
        show(0xFF0000)
        rule.onNodeWithTag(ColorPickerTags.Ring).performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        rule.waitForIdle()
        assertEquals("#00FF00", yours())
    }

    @Test fun cancelDoesNotApply() {
        show(0x336699)
        rule.onNodeWithTag(ColorPickerTags.Square).performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
        rule.onNodeWithTag(ColorPickerTags.Cancel).performScrollTo().performClick()
        assertTrue(cancelled)
        assertNull(applied)
    }

    @Test fun applyReturnsChosenColour() {
        show(0x336699)
        rule.onNodeWithTag(ColorPickerTags.Ring).performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        rule.waitForIdle()
        val expected = ColorMath.parseHex(yours())
        rule.onNodeWithTag(ColorPickerTags.Apply).performScrollTo().performClick()
        assertEquals(expected, applied)
        assertNotEquals(0x336699, applied)
    }

    @Test fun invalidHexKeepsPreviousColour() {
        show(0x336699)
        rule.onNodeWithTag(ColorPickerTags.HexRow).performScrollTo().performClick()
        rule.onNodeWithTag(ColorPickerTags.HexField).performTextReplacement("#ZZ12")
        rule.waitForIdle()
        rule.onNodeWithText("Enter 6 hex digits, like #EC679C").assertExists()
        assertEquals("#336699", yours())
        rule.onNodeWithTag(ColorPickerTags.Apply).performScrollTo().assertIsEnabled()

        rule.onNodeWithTag(ColorPickerTags.HexField).performTextReplacement("#00ff00")
        rule.waitForIdle()
        assertEquals("#00FF00", yours())
    }

    @Test fun resetRestoresInitialAndDisablesItself() {
        show(0x336699)
        rule.onNodeWithTag(ColorPickerTags.Reset).assertIsNotEnabled()
        rule.onNodeWithTag(ColorPickerTags.Ring).performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        rule.waitForIdle()
        rule.onNodeWithTag(ColorPickerTags.Reset).assertIsEnabled().performClick()
        rule.waitForIdle()
        assertEquals("#336699", yours())
    }

    @Test fun noInitialColourDisablesApplyUntilPicked() {
        show(null)
        rule.onNodeWithTag(ColorPickerTags.Apply).performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag(ColorPickerTags.Square).performTouchInput { click(center) }
        rule.waitForIdle()
        rule.onNodeWithTag(ColorPickerTags.Apply).assertIsEnabled()
    }

    @Test fun nearestColourShownAfterDebounce() {
        show(0xFF0000)
        rule.waitUntil(3_000) { rule.onNodeWithTag(ColorPickerTags.SearchUses).stateText() == "#F00000" }
        assertTrue(resolved.isNotEmpty())
    }
}
