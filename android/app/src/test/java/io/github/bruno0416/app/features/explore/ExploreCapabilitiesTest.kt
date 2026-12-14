package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.pagingAfter
import io.github.bruno0416.app.shared.components.isKnownSize
import io.github.bruno0416.app.shared.components.wallpaperTileAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Explore states driven by the declared capabilities and the stored key. */
class ExploreCapabilitiesTest {
    /** A provider whose random sort serves one unpaged batch. */
    private fun singleBatchCaps() = testCapabilities().copy(
        sorts = listOf(SortKey.Relevance, SortKey.Random),
        defaultSort = SortKey.Relevance,
        randomSingleBatch = true,
    )

    @Test
    fun `random of a single batch provider ends with its batch and keeps the reshuffle`() {
        val caps = singleBatchCaps()
        val random = SearchQuery(sort = SortKey.Random)
        val state = ExploreUiState(provider = testProvider(caps = caps), query = random, items = listOf(testSummary("a")), paging = PagingStatus.EndReached)
        assertTrue(state.isSingleBatchRandom)
        assertEquals(PagingStatus.EndReached, pagingAfter(testPage(1, listOf("a")), caps, random))
        // Another sort pages normally.
        assertEquals(PagingStatus.Idle, pagingAfter(testPage(1, listOf("a")), caps, SearchQuery(sort = SortKey.Relevance)))
    }

    @Test
    fun `authentication required with nothing shown leads to the key setup`() {
        val error = PagingStatus.Error(ErrorKind.AuthenticationRequired, null, initial = true)
        assertTrue(ExploreUiState(provider = testProvider(auth = AuthMode.OptionalApiKey), paging = error).showsKeySetup)
        assertTrue(ExploreUiState(provider = testProvider(auth = AuthMode.RequiredApiKey)).showsKeySetup)
        assertFalse(
            ExploreUiState(provider = testProvider(auth = AuthMode.OptionalApiKey), paging = error.copy(initial = false)).showsKeySetup,
        )
    }

    @Test
    fun `other errors stay ordinary errors`() {
        val state = ExploreUiState(
            provider = testProvider(auth = AuthMode.OptionalApiKey),
            paging = PagingStatus.Error(ErrorKind.Offline, null, initial = true),
        )
        assertFalse(state.showsKeySetup)
    }

    @Test
    fun `unknown sizes are flagged and tiles keep a neutral portrait`() {
        assertFalse(isKnownSize(0, 0))
        assertTrue(isKnownSize(1080, 1920))
        assertEquals(0.75f, wallpaperTileAspectRatio(0, 0))
    }
}
