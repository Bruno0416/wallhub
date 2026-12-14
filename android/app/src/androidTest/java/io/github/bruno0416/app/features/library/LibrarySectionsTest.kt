package io.github.bruno0416.app.features.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.features.library.presentation.screens.LibrarySections
import io.github.bruno0416.app.features.library.presentation.screens.LibraryTab
import io.github.bruno0416.app.features.library.presentation.screens.LibraryTags
import io.github.bruno0416.motion.LocalReducedMotion
import io.github.bruno0416.app.features.library.presentation.screens.LibraryTabRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibrarySectionsTest {
    @get:Rule val rule = createComposeRule()

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val labels = mapOf(
        LibraryTab.Favourites to R.string.library_tab_favourites,
        LibraryTab.Collections to R.string.library_tab_collections,
        LibraryTab.Downloads to R.string.library_tab_downloads,
    )

    private fun tab(tab: LibraryTab) = rule.onNode(isSelectable() and hasText(str(labels.getValue(tab))))

    private fun page(tab: LibraryTab) = rule.onNodeWithTag("page_${tab.name}")

    private fun assertShowing(expected: LibraryTab) {
        LibraryTab.entries.forEach { t ->
            if (t == expected) {
                tab(t).assertIsSelected()
                page(t).assertIsDisplayed()
            } else {
                tab(t).assertIsNotSelected()
                page(t).assertIsNotDisplayed()
            }
        }
    }

    /** Each page: a tagged, vertically scrollable list, so swipes and scroll restore can be checked. */
    private fun setContent(initialTab: () -> LibraryTab, reducedMotion: Boolean? = null) {
        rule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                AppTheme {
                    LibrarySections(initialTab = initialTab()) { t ->
                        LazyColumn(Modifier.fillMaxSize().testTag("page_${t.name}"), state = rememberLazyListState()) {
                            items(100) { i -> Text("${t.name} row $i") }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun tabsAreTabsAndInitialTabIsHonoured() {
        setContent({ LibraryTab.Collections })
        assertShowing(LibraryTab.Collections)
        LibraryTab.entries.forEach { tab(it).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)) }
    }

    @Test
    fun aPendingSectionRequestAppliesOnFirstCompositionAndIsConsumed() {
        // Regression: a drawer shortcut taken from Explore composes the Library for the first time
        // with the request already pending; it must still open the requested section, once.
        val handled = mutableListOf<Long>()
        var request by mutableStateOf<LibraryTabRequest?>(LibraryTabRequest(LibraryTab.Downloads, 1L))
        rule.setContent {
            AppTheme {
                LibrarySections(
                    initialTab = LibraryTab.Favourites,
                    tabRequest = request,
                    onTabRequestHandled = { id -> handled += id; if (request?.id == id) request = null },
                ) { t ->
                    LazyColumn(Modifier.fillMaxSize().testTag("page_${t.name}")) { items(5) { i -> Text("${t.name} row $i") } }
                }
            }
        }
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
        assertEquals(listOf(1L), handled)

        // The user swipes away; nothing replays the consumed request.
        rule.onNodeWithTag(LibraryTags.Pager).performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)

        // A new request for the same section the entry started with still applies.
        request = LibraryTabRequest(LibraryTab.Downloads, 2L)
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
        assertEquals(listOf(1L, 2L), handled)
    }

    @Test
    fun tappingATabMovesThePagerAndTheSelection() {
        setContent({ LibraryTab.Favourites })
        tab(LibraryTab.Downloads).performClick()
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
        tab(LibraryTab.Collections).performClick()
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)
    }

    @Test
    fun swipingChangesTheSelectedTab() {
        setContent({ LibraryTab.Favourites })
        rule.onNodeWithTag(LibraryTags.Pager).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)
        rule.onNodeWithTag(LibraryTags.Pager).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
        rule.onNodeWithTag(LibraryTags.Pager).performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)
    }

    @Test
    fun verticalScrollInsideAPageDoesNotChangeTheTab() {
        setContent({ LibraryTab.Collections })
        page(LibraryTab.Collections).performTouchInput { swipeUp() }
        rule.waitForIdle()
        page(LibraryTab.Collections).performTouchInput { swipeDown() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)
    }

    @Test
    fun aNewInitialTabAnimatesToIt() {
        var initial by mutableStateOf(LibraryTab.Favourites)
        setContent({ initial })
        assertShowing(LibraryTab.Favourites)
        initial = LibraryTab.Downloads
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
    }

    @Test
    fun switchingTabsKeepsTheScrollPositionOfEachSection() {
        setContent({ LibraryTab.Favourites })
        page(LibraryTab.Favourites).performScrollToIndex(60)
        rule.onNodeWithText("Favourites row 60").assertIsDisplayed()
        tab(LibraryTab.Downloads).performClick()
        rule.waitForIdle()
        tab(LibraryTab.Favourites).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Favourites row 60").assertIsDisplayed()
    }

    @Test
    fun selectedTabSurvivesStateRestoration() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            AppTheme {
                LibrarySections(initialTab = LibraryTab.Favourites) { t ->
                    Box(Modifier.fillMaxSize().testTag("page_${t.name}")) { Text(t.name) }
                }
            }
        }
        tab(LibraryTab.Downloads).performClick()
        rule.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        assertShowing(LibraryTab.Downloads)
    }

    @Test
    fun reducedMotionStillSelects() {
        setContent({ LibraryTab.Favourites }, reducedMotion = true)
        tab(LibraryTab.Collections).performClick()
        rule.waitForIdle()
        assertShowing(LibraryTab.Collections)
        rule.onNodeWithTag(LibraryTags.Pager).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertShowing(LibraryTab.Downloads)
    }

    @Test
    fun pageContentIsComposedOncePerSectionNotPerSwitch() {
        // ViewModels and repositories of the sections are created in their composables: the pager
        // must not dispose and recreate a section when switching.
        val starts = mutableMapOf<LibraryTab, Int>()
        rule.setContent {
            AppTheme {
                LibrarySections(initialTab = LibraryTab.Favourites) { t ->
                    remember { starts[t] = (starts[t] ?: 0) + 1; mutableIntStateOf(0) }
                    Column(Modifier.fillMaxSize().testTag("page_${t.name}")) { Text(t.name) }
                }
            }
        }
        tab(LibraryTab.Downloads).performClick()
        rule.waitForIdle()
        tab(LibraryTab.Favourites).performClick()
        rule.waitForIdle()
        tab(LibraryTab.Collections).performClick()
        rule.waitForIdle()
        assertEquals(mapOf(LibraryTab.Favourites to 1, LibraryTab.Collections to 1, LibraryTab.Downloads to 1), starts)
    }
}
