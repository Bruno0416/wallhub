package io.github.bruno0416.app.features.hiddentags

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAGS_MAX
import io.github.bruno0416.app.core.hiddentags.HiddenTagError
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagEditor
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagScope
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsLoad
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsUiState
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagDialogTags
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagEditorActions
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagEditorDialog
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsList
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsListActions
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsListTags
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.hiddenTagScopeLabel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HiddenTagsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val scopes = listOf(
        HiddenTagScope("wallhaven", "Wallhaven", native = true),
        HiddenTagScope("alphacoders", "Alpha Coders", native = false),
    )
    private val people = HiddenTag(1, "people", "people", providerId = null, enabled = true, createdAt = 1)
    private val anime = HiddenTag(2, "anime", "anime", providerId = "wallhaven", enabled = false, createdAt = 2)
    private val actions = mutableListOf<String>()

    private fun show(state: HiddenTagsUiState) {
        rule.setContent {
            AppTheme {
                HiddenTagsList(
                    state = state,
                    actions = HiddenTagsListActions(
                        onMasterSwitch = { actions += "master:$it" },
                        onEdit = { actions += "edit:${it.name}" },
                        onToggle = { tag, on -> actions += "toggle:${tag.name}:$on" },
                        onDelete = { actions += "delete:${it.name}" },
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
    }

    private fun ready(vararg tags: HiddenTag) = HiddenTagsUiState(load = HiddenTagsLoad.Ready, tags = tags.toList(), scopes = scopes)

    @Test
    fun emptyStateExplainsExactMatchingWithExamples() {
        show(ready())
        rule.onNodeWithText("No hidden tags").assertIsDisplayed()
        rule.onNodeWithText("“anime”", substring = true).assertIsDisplayed()
        rule.onNodeWithText("never hidden", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Hide wallpapers with these tags").assertIsDisplayed()
    }

    @Test
    fun rowsShowTheScopeAndReportTheirActions() {
        show(ready(people, anime))
        rule.onNodeWithText("All providers").assertIsDisplayed()
        rule.onNodeWithText("Wallhaven · Paused").assertIsDisplayed()
        rule.onNodeWithContentDescription("Delete “people”").performClick()
        rule.onNodeWithContentDescription("Hide “anime”").performClick()
        rule.onNodeWithText("people").performClick()
        rule.onNodeWithTag(HiddenTagsListTags.MasterSwitch).performClick()
        assertEquals(listOf("delete:people", "toggle:anime:true", "edit:people", "master:false"), actions)
    }

    @Test
    fun privacyNoteNamesWhichProvidersReceiveTheTags() {
        show(ready(people))
        rule.onNodeWithTag(HiddenTagsListTags.List).performScrollToNode(hasText("Never sent to Alpha Coders"))
        rule.onNodeWithText("Sent to Wallhaven with your searches").assertIsDisplayed()
        rule.onNodeWithText("Never sent to Alpha Coders").assertIsDisplayed()
    }

    @Test
    fun fullListShowsTheLimit() {
        val many = (1..HIDDEN_TAGS_MAX).map { HiddenTag(it.toLong(), "tag $it", "tag $it", enabled = true, createdAt = it.toLong()) }
        show(ready(*many.toTypedArray()))
        rule.onNodeWithTag(HiddenTagsListTags.FullNote).assertIsDisplayed()
    }

    @Test
    fun editorShowsAlreadyHiddenAndBlocksSave() {
        val state = ready(people)
        rule.setContent {
            AppTheme {
                HiddenTagEditorDialog(
                    editor = HiddenTagEditor(name = "People", error = HiddenTagError.Duplicate, touched = true),
                    scopes = scopes,
                    scopeLabel = { hiddenTagScopeLabel(it, state) },
                    actions = HiddenTagEditorActions(onName = {}, onScope = {}, onSave = {}, onDismiss = {}),
                )
            }
        }
        rule.onNodeWithText("Already hidden").assertIsDisplayed()
        rule.onNodeWithTag(HiddenTagDialogTags.Save).assertIsNotEnabled()
    }
}
