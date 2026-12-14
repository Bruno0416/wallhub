package io.github.bruno0416.app.app.navigation.drawer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.SortKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppDrawerContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun caps() = Capabilities(
        textSearch = true, tagFilters = true, uploaderFilter = false, tagIdFilter = false, similar = false,
        fileTypes = emptyList(), categories = emptyList(), defaultCategories = emptyList(), ratings = emptyList(),
        sorts = listOf(SortKey.DateAdded), defaultSort = SortKey.DateAdded, sortOrder = false, timeRanges = emptyList(),
        seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
        orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
        pagination = PaginationKind.Page, pageSize = 24,
    )

    private fun info(id: String, name: String, auth: AuthMode) = ProviderInfo(
        ProviderDescriptor(id = id, displayName = name, websiteUrl = "https://example.org", auth = auth, capabilities = caps()),
        hasCredential = false,
    )

    private val wallhaven = info("wallhaven", "Wallhaven", AuthMode.OptionalApiKey)
    private val alpha = info("alpha_coders", "Alpha Coders", AuthMode.RequiredApiKey)

    private fun show(actions: DrawerActions) = compose.setContent {
        AppTheme {
            AppDrawerContent(
                state = DrawerUiState(provider = wallhaven, providers = listOf(wallhaven, alpha), counts = LibraryCounts(1, 2, 3)),
                actions = actions,
            )
        }
    }

    private fun actions(onSelect: (String) -> Unit = {}, onSettings: (String) -> Unit = {}) =
        DrawerActions({ onSettings(it) }, {}, {}, {}, {}, {}, onSelect)

    @Test
    fun listsEveryProviderWithSelectionAndStatus() {
        show(actions())
        compose.onNode(isSelectable() and hasText("Wallhaven", substring = true)).assertIsSelected()
        compose.onNode(isSelectable() and hasText("Alpha Coders", substring = true)).assertIsNotSelected()
        compose.onNodeWithText("Active").assertIsDisplayed()
        compose.onNodeWithText("API key required").assertIsDisplayed()
    }

    @Test
    fun tappingAProviderSelectsItEvenWithoutItsKey() {
        var selected: String? = null
        show(actions(onSelect = { selected = it }))
        compose.onNode(isSelectable() and hasText("Alpha Coders", substring = true)).performClick()
        assertEquals("alpha_coders", selected)
    }

    @Test
    fun settingsButtonOpensThatProvidersSettings() {
        var opened: String? = null
        show(actions(onSettings = { opened = it }))
        compose.onNodeWithContentDescription("Alpha Coders settings").performClick()
        assertEquals("alpha_coders", opened)
    }
}
