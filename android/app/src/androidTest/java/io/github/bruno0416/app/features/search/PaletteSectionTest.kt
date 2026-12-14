package io.github.bruno0416.app.features.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.features.search.presentation.widgets.PaletteSelection
import io.github.bruno0416.app.features.search.presentation.widgets.SearchPaletteTags
import io.github.bruno0416.app.shared.colorpicker.SelectedColoursTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PaletteSectionTest {
    @get:Rule val rule = createComposeRule()

    private fun str(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    @Test fun twoColoursShowTheModeToggleAndChipsRemoveColours() {
        var colours by mutableStateOf(listOf(0xCC0000, 0x0099CC))
        var match by mutableStateOf(PaletteMatch.Any)
        rule.setContent {
            AppTheme {
                PaletteSelection(
                    selected = colours,
                    match = match,
                    onRemove = { colours = colours - it },
                    onAdd = {},
                    onMatch = { match = it },
                )
            }
        }
        rule.onNodeWithTag(SearchPaletteTags.ModeExplanation)
            .assertTextEquals(str(R.string.search_palette_mode_any_explanation))
        rule.onNodeWithText(str(R.string.search_palette_mode_all)).performClick()
        assertEquals(PaletteMatch.All, match)
        rule.onNodeWithText(str(R.string.search_palette_mode_all)).assertIsSelected()

        // The chip is announced with the colour family and HEX.
        val red = str(R.string.colors_description, str(R.string.colors_family_red), "#CC0000")
        rule.onNodeWithContentDescription(str(R.string.colors_remove_cd, red)).performClick()
        assertEquals(listOf(0x0099CC), colours)
        rule.onNodeWithTag(SearchPaletteTags.Mode).assertDoesNotExist()
        rule.onNodeWithTag(SelectedColoursTags.Add).assertExists()
    }
}
