package io.github.bruno0416.app.features.collections

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.features.collections.presentation.state.NameError
import io.github.bruno0416.app.features.collections.presentation.state.NameForm
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionNameDialog
import io.github.bruno0416.app.features.collections.presentation.widgets.DeleteCollectionDialog
import io.github.bruno0416.app.features.collections.presentation.widgets.NameFieldTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CollectionNameDialogTest {
    @get:Rule val rule = createComposeRule()

    private val submitted = mutableListOf<String>()

    /** Mimics the view model: the engine rejects "Taken" as a duplicate and long names as invalid. */
    private fun show(initial: NameForm = NameForm()) {
        submitted.clear()
        rule.setContent {
            var form by remember { mutableStateOf(initial) }
            AppTheme {
                CollectionNameDialog(
                    form = form,
                    onTextChange = { form = form.edited(it) },
                    onConfirm = {
                        submitted += form.text
                        form = form.copy(
                            error = when {
                                form.text.length > 40 -> NameError.Invalid
                                form.text.equals("taken", ignoreCase = true) -> NameError.AlreadyExists
                                else -> null
                            },
                        )
                    },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun showsTheTitleAndTheLengthHint() {
        show()
        rule.onNodeWithText("New collection").assertIsDisplayed()
        rule.onNodeWithText("Up to 40 characters").assertIsDisplayed()
    }

    @Test
    fun createIsDisabledUntilANameIsTyped() {
        show()
        rule.onNodeWithText("Create").assertIsNotEnabled()
        rule.onNodeWithTag(NameFieldTag).performTextInput("Lock screen")
        rule.onNodeWithText("Create").assertIsEnabled()
        rule.onNodeWithTag(NameFieldTag).performTextClearance()
        rule.onNodeWithText("Create").assertIsNotEnabled()
    }

    @Test
    fun aDuplicateNameShowsTheInlineErrorAndTypingClearsIt() {
        show()
        rule.onNodeWithTag(NameFieldTag).performTextInput("Taken")
        rule.onNodeWithText("Create").performClick()
        assertEquals(listOf("Taken"), submitted)
        rule.onNodeWithText("A collection with this name already exists.").assertIsDisplayed()
        rule.onNodeWithTag(NameFieldTag).performTextInput("2")
        rule.onNodeWithText("Up to 40 characters").assertIsDisplayed()
    }

    @Test
    fun anInvalidNameShowsTheInvalidMessage() {
        show()
        rule.onNodeWithTag(NameFieldTag).performTextInput("x".repeat(41))
        rule.onNodeWithText("Create").performClick()
        rule.onNodeWithText("Enter a name of up to 40 characters.").assertIsDisplayed()
    }

    @Test
    fun renameDialogIsPrefilledAndUsesRenameWording() {
        show(NameForm(targetId = 7, text = "Greens"))
        rule.onNodeWithText("Rename collection").assertIsDisplayed()
        rule.onNodeWithText("Greens").assertIsDisplayed()
        rule.onNodeWithText("Rename").assertIsEnabled()
        assertTrue(submitted.isEmpty())
    }

    @Test
    fun deleteDialogExplainsThatWallpapersStay() {
        rule.setContent {
            AppTheme { DeleteCollectionDialog(name = "Night skies", itemCount = 24, onConfirm = {}, onDismiss = {}) }
        }
        rule.onNodeWithText("Delete \"Night skies\"?").assertIsDisplayed()
        rule.onNodeWithText("The collection is removed. Its 24 wallpapers stay in Favourites and Downloads.").assertIsDisplayed()
    }
}
