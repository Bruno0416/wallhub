package io.github.bruno0416.app.shared.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ExpressiveDropdownTest {
    @get:Rule
    val compose = createComposeRule()

    private val options = listOf("Relevance", "Newest", "Most viewed")

    @Test
    fun opensSelectsAndCloses() {
        var chosen: String? = null
        compose.setContent {
            AppTheme {
                var selected by remember { mutableStateOf<String?>(null) }
                ExpressiveDropdown(
                    options = options,
                    selected = selected,
                    onSelect = { selected = it; chosen = it },
                    label = { it },
                    placeholder = "Pick one",
                    modifier = Modifier.testTag("dropdown"),
                )
            }
        }
        compose.onNodeWithText("Newest").assertDoesNotExist()
        compose.onNodeWithText("Pick one").performClick()
        compose.onNodeWithText("Newest").assertIsDisplayed()
        compose.onNodeWithText("Newest").performClick()
        compose.waitForIdle()
        assertEquals("Newest", chosen)
        compose.waitUntil(3_000) { compose.onAllNodesWithTextCount("Relevance") == 0 }
    }

    @Test
    fun aClosedDropdownNeverComposesItsPopupNotEvenForOneFrame() {
        // Regression (v0.7.0 RC-02): a closed menu composed a focusable popup for one frame when it
        // entered composition. The popup took window focus and Android aborted a system back
        // gesture in progress (the screen behind the viewer is composed during the gesture).
        compose.mainClock.autoAdvance = false
        compose.setContent {
            AppTheme {
                androidx.compose.foundation.layout.Row {
                    ExpressiveDropdownChip(options, "Relevance", onSelect = {}, label = { it })
                    ExpressiveDropdown(options, null, onSelect = {}, label = { it }, placeholder = "Pick one")
                }
            }
        }
        repeat(12) {
            assertEquals("frame $it", 0, compose.onAllNodes(androidx.compose.ui.test.isPopup()).fetchSemanticsNodes().size)
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test
    fun theSelectedOptionIsMarkedSelected() {
        compose.setContent {
            AppTheme { ExpressiveDropdown(options, "Newest", onSelect = {}, label = { it }, placeholder = "Pick one") }
        }
        compose.onNode(hasText("Newest")).performClick()
        compose.onNode(isSelectable() and hasText("Newest")).assertIsSelected()
    }

    @Test
    fun optionsReadAsRadioButtonsAndActionsHaveNoRole() {
        compose.setContent {
            AppTheme {
                androidx.compose.foundation.layout.Column {
                    ExpressiveMenuItem("Newest", onClick = {}, position = MenuItemPosition.First, selected = true)
                    ExpressiveMenuItem("Delete", onClick = {}, position = MenuItemPosition.Last)
                }
            }
        }
        compose.onNodeWithText("Newest").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithText("Delete").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
    }

    @Test
    fun backClosesWithoutSelecting() {
        var chosen: String? = null
        compose.setContent {
            AppTheme { ExpressiveDropdown(options, null, onSelect = { chosen = it }, label = { it }, placeholder = "Pick one") }
        }
        compose.onNodeWithText("Pick one").performClick()
        compose.onNodeWithText("Relevance").assertIsDisplayed()
        Espresso.pressBack()
        compose.waitUntil(3_000) { compose.onAllNodesWithTextCount("Relevance") == 0 }
        assertEquals(null, chosen)
    }

    @Test
    fun disabledDoesNotOpen() {
        compose.setContent {
            AppTheme { ExpressiveDropdown(options, "Newest", onSelect = {}, label = { it }, enabled = false) }
        }
        compose.onNodeWithText("Newest").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Relevance").assertDoesNotExist()
    }

    @Test
    fun errorShowsSupportingText() {
        compose.setContent {
            AppTheme {
                ExpressiveDropdown(options, null, onSelect = {}, label = { it }, isError = true, supportingText = "Choose one")
            }
        }
        compose.onNodeWithText("Choose one").assertIsDisplayed()
    }

    @Test
    fun chipOpensAndSelects() {
        var chosen: String? = null
        compose.setContent {
            AppTheme {
                var selected by remember { mutableStateOf<String?>("Relevance") }
                ExpressiveDropdownChip(options, selected, onSelect = { selected = it; chosen = it }, label = { it })
            }
        }
        compose.onNodeWithText("Relevance").performClick()
        compose.onNodeWithText("Most viewed").performClick()
        compose.waitForIdle()
        assertEquals("Most viewed", chosen)
    }

    @Test
    fun longListsScrollInsideTheMenu() {
        val many = (1..40).map { "Option $it" }
        compose.setContent { AppTheme { ExpressiveDropdown(many, null, onSelect = {}, label = { it }, placeholder = "Pick one") } }
        compose.onNodeWithText("Pick one").performClick()
        compose.onNodeWithText("Option 1").assertIsDisplayed()
        // The tail is clipped by the menu's own scroll area.
        compose.onNodeWithText("Option 40").assertIsNotDisplayed()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(hasText(text)).fetchSemanticsNodes().size
}
