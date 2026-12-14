package io.github.bruno0416.app.features.details

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.ui.test.click
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.features.details.presentation.widgets.rememberSwipeUpState
import io.github.bruno0416.app.features.details.presentation.widgets.swipeUpToOpen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SwipeUpGestureTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var opened by mutableIntStateOf(0)
    private var enabled by mutableStateOf(true)
    private var taps by mutableIntStateOf(0)

    /** The stage has a clickable child, like the viewer's zoomable layer, which consumes the down. */
    private fun setUp() {
        rule.setContent {
            AppTheme {
                val state = rememberSwipeUpState()
                Box(Modifier.fillMaxSize().swipeUpToOpen(state, enabled) { opened++ }.testTag("stage")) {
                    Box(Modifier.fillMaxSize().clickable { taps++ })
                }
            }
        }
    }

    @Test
    fun tapsStillReachTheChild() {
        setUp()
        rule.onNodeWithTag("stage").performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, taps)
        assertEquals(0, opened)
    }

    @Test
    fun fastShortFlingOpensBelowTheDistance() {
        setUp()
        rule.onNodeWithTag("stage").performTouchInput {
            swipe(center, center - Offset(0f, 60.dp.toPx()), durationMillis = 30)
        }
        rule.waitForIdle()
        assertEquals(1, opened)
    }

    @Test
    fun swipeUpOpens() {
        setUp()
        rule.onNodeWithTag("stage").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(1, opened)
    }

    @Test
    fun shortSlowSwipeDoesNotOpen() {
        setUp()
        rule.onNodeWithTag("stage").performTouchInput {
            swipe(center, center - Offset(0f, 30.dp.toPx()), durationMillis = 600)
        }
        rule.waitForIdle()
        assertEquals(0, opened)
    }

    @Test
    fun swipeDownDoesNotOpen() {
        setUp()
        rule.onNodeWithTag("stage").performTouchInput { swipeDown() }
        rule.waitForIdle()
        assertEquals(0, opened)
    }

    @Test
    fun disabledDoesNotOpen() {
        enabled = false
        setUp()
        rule.onNodeWithTag("stage").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(0, opened)
    }
}
