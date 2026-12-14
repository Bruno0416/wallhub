package io.github.bruno0416.app.features.explore.presentation.state

import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.shared.sequence.SequencePaging
import io.github.bruno0416.app.shared.sequence.SequenceSnapshot
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.shared.sequence.distinctByKey
import io.github.bruno0416.app.shared.sequence.wallpaperSequenceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** How the viewer sees the feed's paging: a paused refinement still has a next page to ask for. */
internal fun PagingStatus.toSequencePaging(): SequencePaging = when (this) {
    PagingStatus.Idle, PagingStatus.RefinementPaused -> SequencePaging.Idle
    PagingStatus.LoadingFirst, PagingStatus.LoadingMore, PagingStatus.Scanning -> SequencePaging.Loading
    is PagingStatus.Error -> SequencePaging.Failed
    PagingStatus.EndReached, PagingStatus.PageCapReached -> SequencePaging.End
}

/**
 * The sequence of a feed (Explore or Results) over its own state. [reveal] asks the screen to
 * scroll to the item's grid index (the route scrolls only when it is not fully visible).
 */
internal fun feedSequence(
    state: StateFlow<ExploreUiState>,
    scope: CoroutineScope,
    loadMore: () -> Unit,
    retry: () -> Unit,
    scrollTo: (Int) -> Unit,
): WallpaperSequence = wallpaperSequenceOf(
    source = state,
    scope = scope,
    project = { SequenceSnapshot(it.items.distinctByKey(), it.paging.toSequencePaging()) },
    loadMore = loadMore,
    retry = retry,
    reveal = { key: WallpaperKey ->
        val index = state.value.items.indexOfFirst { it.key == key }
        if (index >= 0) scrollTo(index)
    },
)
