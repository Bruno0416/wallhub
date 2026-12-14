package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The empty state with its expressive artwork stays usable when space is short and reads cleanly to TalkBack. */
class EmptyStateTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun actionIsReachableByScrollingInAShortContainerWithLargeText() {
        var clicks = 0
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                AppTheme {
                    Box(Modifier.height(260.dp)) {
                        EmptyState(
                            icon = AppIcons.Download,
                            art = StateArt.Downloads,
                            title = "No downloads yet",
                            body = "Wallpapers you download appear here, whatever their provider.",
                            action = { Button(onClick = { clicks++ }) { Text("Explore wallpapers") } },
                        )
                    }
                }
            }
        }
        rule.onNodeWithText("Explore wallpapers").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun rendersInsideALazyListWhenNotScrollable() {
        rule.setContent {
            AppTheme {
                LazyColumn {
                    item { EmptyState(icon = AppIcons.Tag, title = "No hidden tags", body = "Body", scrollable = false) }
                }
            }
        }
        rule.onNodeWithText("No hidden tags").assertIsDisplayed()
    }

    @Test
    fun artworkAddsNoSemanticsOfItsOwn() {
        rule.setContent {
            AppTheme {
                EmptyState(icon = AppIcons.Favourite, art = StateArt.Favourites, title = "No favourites yet", body = "Tap the heart.")
            }
        }
        // Only the title and body speak: no content description anywhere, one heading.
        val nodes = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode().let { root ->
            buildList { fun walk(n: androidx.compose.ui.semantics.SemanticsNode) { add(n); n.children.forEach(::walk) }; walk(root) }
        }
        assertTrue(nodes.none { it.config.contains(SemanticsProperties.ContentDescription) })
        assertEquals(1, nodes.count { it.config.contains(SemanticsProperties.Heading) })
        assertEquals(1, rule.onAllNodesWithText("Tap the heart.").fetchSemanticsNodes().size)
    }
}
