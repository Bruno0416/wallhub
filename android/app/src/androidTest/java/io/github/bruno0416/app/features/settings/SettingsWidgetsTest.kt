package io.github.bruno0416.app.features.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.ListSectionTitle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.features.settings.presentation.state.ApiKeyStage
import io.github.bruno0416.app.features.settings.presentation.state.DraftKey
import io.github.bruno0416.app.features.settings.presentation.widgets.ApiKeyActions
import io.github.bruno0416.app.features.settings.presentation.widgets.ApiKeyFieldTag
import io.github.bruno0416.app.features.settings.presentation.widgets.ApiKeyPanel
import io.github.bruno0416.app.features.settings.presentation.widgets.DeviceColorsRowTag
import io.github.bruno0416.app.features.settings.presentation.widgets.DevicePaletteTag
import io.github.bruno0416.app.features.settings.presentation.widgets.KeyPurpose
import io.github.bruno0416.app.features.settings.presentation.widgets.MaskedKey
import io.github.bruno0416.app.features.settings.presentation.widgets.ThemeSheetContent
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.settings.presentation.screens.ProviderSettingsContent
import io.github.bruno0416.app.features.settings.presentation.state.ProviderSettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsWidgetsTest {
    @get:Rule val rule = createComposeRule()

    private var theme = ThemePreference.System
    private var deviceColors = false

    private fun showThemeSheet(sdk: Int) {
        theme = ThemePreference.System
        deviceColors = false
        rule.setContent {
            var currentTheme by remember { mutableStateOf(theme) }
            var currentDevice by remember { mutableStateOf(deviceColors) }
            AppTheme {
                ThemeSheetContent(
                    theme = currentTheme,
                    deviceColors = currentDevice,
                    sdkInt = sdk,
                    onTheme = { currentTheme = it; theme = it },
                    onDeviceColors = { currentDevice = it; deviceColors = it },
                )
            }
        }
    }

    @Test
    fun themeCardsSelectTheMode() {
        showThemeSheet(sdk = 34)
        rule.onNodeWithTag("theme-card-System").assertIsSelected()
        rule.onNodeWithTag("theme-card-Dark").performClick()
        rule.onNodeWithTag("theme-card-Dark").assertIsSelected()
        assertEquals(ThemePreference.Dark, theme)
    }

    @Test
    fun deviceColoursSwitchTogglesAndShowsThePaletteWhenOn() {
        showThemeSheet(sdk = 34)
        rule.onNodeWithTag(DeviceColorsRowTag).assertIsDisplayed()
        rule.onNodeWithText("Use device colours").assertIsDisplayed()
        rule.onNodeWithTag(DevicePaletteTag).assertDoesNotExist()
        rule.onNodeWithText("Use device colours").performClick()
        assertTrue(deviceColors)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            rule.onNodeWithTag(DevicePaletteTag).assertIsDisplayed()
        }
        rule.onNodeWithText("Use device colours").performClick()
        assertEquals(false, deviceColors)
        rule.onNodeWithTag(DevicePaletteTag).assertDoesNotExist()
    }

    @Test
    fun deviceColoursRowIsHiddenBelowAndroid12() {
        showThemeSheet(sdk = 30)
        rule.onNodeWithTag(DeviceColorsRowTag).assertDoesNotExist()
        rule.onNodeWithText("Use device colours").assertDoesNotExist()
        rule.onNodeWithTag("theme-card-Light").assertIsDisplayed()
    }

    @Test
    fun deviceColoursRowAppearsFromAndroid12() {
        showThemeSheet(sdk = 31)
        rule.onNodeWithTag(DeviceColorsRowTag).assertIsDisplayed()
    }

    @Test
    fun apiKeyFieldHidesItsTextAndNeverEchoesTheKey() {
        var draft = DraftKey()
        var stage by mutableStateOf(ApiKeyStage.Entering)
        rule.setContent {
            var current by remember { mutableStateOf(draft) }
            AppTheme {
                ApiKeyPanel(
                    stage = stage,
                    draft = current,
                    failure = null,
                    providerName = "Wallhaven",
                    keySource = "wallhaven.cc",
                    actions = ApiKeyActions({}, { current = DraftKey(it); draft = current }, {}, {}, {}, {}, {}, {}),
                )
            }
        }
        rule.onNodeWithTag(ApiKeyFieldTag).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        rule.onNodeWithTag(ApiKeyFieldTag).performTextInput("abc123secret")
        assertEquals("abc123secret", draft.value)
        rule.onNodeWithTag(ApiKeyFieldTag).assert(
            SemanticsMatcher("shows masked text only") {
                val shown = it.config.getOrNull(SemanticsProperties.EditableText)?.text
                shown != null && shown.isNotEmpty() && !shown.contains("abc123secret")
            },
        )
    }

    private fun keyPanel(stage: ApiKeyStage, purpose: KeyPurpose, onHelp: () -> Unit = {}) = rule.setContent {
        AppTheme {
            ApiKeyPanel(
                stage = stage,
                draft = DraftKey(),
                failure = null,
                providerName = "Example",
                keySource = "example.org",
                actions = ApiKeyActions({}, {}, {}, {}, {}, {}, {}, onHelp),
                purpose = purpose,
            )
        }
    }

    @Test
    fun requiredKeyExplainsWhereTheKeyComesFromAndOpensTheHelpPage() {
        var opened = false
        keyPanel(ApiKeyStage.NoKey, KeyPurpose.Required) { opened = true }
        rule.onNodeWithText("Example needs your personal API key", substring = true).assertIsDisplayed()
        rule.onNodeWithText("example.org", substring = true).assertIsDisplayed()
        rule.onNodeWithText("How to get a key").performClick()
        assertTrue(opened)
    }

    @Test
    fun aSavedKeyIsShownOnlyAsAFixedMask() {
        keyPanel(ApiKeyStage.Valid, KeyPurpose.Optional)
        rule.onNodeWithText(MaskedKey, substring = true).assertIsDisplayed()
        rule.onNodeWithText("Replace key").assertIsDisplayed()
    }

    @Test
    fun providerScreenShowsStatusAndDownloadAuthorization() {
        val caps = Capabilities(
            textSearch = true, tagFilters = false, uploaderFilter = false, tagIdFilter = false, similar = false,
            fileTypes = emptyList(), categories = emptyList(), defaultCategories = emptyList(), ratings = emptyList(),
            sorts = listOf(SortKey.DateAdded), defaultSort = SortKey.DateAdded, sortOrder = false, timeRanges = emptyList(),
            seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
            orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
            pagination = PaginationKind.Page, pageSize = 24, download = DownloadAuthorization.DisplayOnly,
        )
        val info = ProviderInfo(
            ProviderDescriptor("example", "Example", "https://example.org", AuthMode.RequiredApiKey, caps, keyHelpUrl = "https://example.org/api"),
            hasCredential = false,
        )
        rule.setContent {
            AppTheme {
                ProviderSettingsContent(
                    state = ProviderSettingsUiState(loading = false, provider = info),
                    actions = ApiKeyActions({}, {}, {}, {}, {}, {}, {}, {}),
                    onToggleRating = {},
                )
            }
        }
        rule.onNodeWithText("API key required").assertIsDisplayed()
        rule.onNodeWithText("Viewing only", substring = true).assertIsDisplayed()
    }

    /** UX-01: a section title starts exactly on the start edge of the grouped surface below it. */
    @Test
    fun sectionTitlesStartOnTheEdgeOfTheirSurface() {
        rule.setContent {
            AppTheme {
                Column(Modifier.padding(horizontal = Dimens.screenMargin)) {
                    ExpressiveListSection(title = "Section") {
                        item(headline = "Row", modifier = Modifier.testTag("row"))
                    }
                    ListSectionTitle("Free", modifier = Modifier.testTag("free-title"))
                }
            }
        }
        val rowLeft = rule.onNodeWithTag("row").getUnclippedBoundsInRoot().left
        val titleLeft = rule.onNodeWithText("Section").getUnclippedBoundsInRoot().left
        val freeLeft = rule.onNodeWithTag("free-title").getUnclippedBoundsInRoot().left
        assertEquals(rowLeft, titleLeft)
        assertEquals(rowLeft, freeLeft)
        assertEquals(Dimens.screenMargin + Dimens.sectionHeaderInset, titleLeft)
    }
}
