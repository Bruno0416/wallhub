package io.github.bruno0416.app.shared.sequence

import androidx.compose.runtime.Immutable
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Paging status of a sequence as the viewer sees it. */
enum class SequencePaging { Idle, Loading, Failed, End }

/** The wallpapers of a sequence in on-screen order, without duplicates, and its paging status. */
@Immutable
data class SequenceSnapshot(val items: List<WallpaperSummary>, val paging: SequencePaging)

/**
 * The ordered wallpapers a detail viewer can page through: the session that opened it (the Explore
 * feed, a Results query, Favourites, a collection, Downloads). It never changes provider, query,
 * seed or page position of its source: it only observes it and asks for the next page.
 */
interface WallpaperSequence {
    val snapshot: StateFlow<SequenceSnapshot>

    /** Asks for the next page; a no-op while loading, at the end, or after a failure. */
    fun loadMore()

    /** Retries a failed next page. */
    fun retry()

    /** The viewer settled on [key]: the source may bring it into view for the return transition. */
    fun reveal(key: WallpaperKey)
}

/** A sequence of exactly one wallpaper: the fallback after process death or for sources without a list. */
fun singleWallpaperSequence(summary: WallpaperSummary): WallpaperSequence = object : WallpaperSequence {
    override val snapshot: StateFlow<SequenceSnapshot> =
        MutableStateFlow(SequenceSnapshot(listOf(summary), SequencePaging.End))

    override fun loadMore() = Unit

    override fun retry() = Unit

    override fun reveal(key: WallpaperKey) = Unit
}

/**
 * Builds a sequence that mirrors [source] through [project]. [loadMore], [retry] and [reveal] must
 * delegate to the source's own (idempotent) actions. The snapshot is shared eagerly in [scope], the
 * source ViewModel's scope, so it is current when a viewer subscribes late.
 */
fun <S> wallpaperSequenceOf(
    source: StateFlow<S>,
    scope: CoroutineScope,
    project: (S) -> SequenceSnapshot,
    loadMore: () -> Unit,
    retry: () -> Unit,
    reveal: (WallpaperKey) -> Unit,
): WallpaperSequence = object : WallpaperSequence {
    override val snapshot: StateFlow<SequenceSnapshot> =
        source.map(project).stateIn(scope, SharingStarted.Eagerly, project(source.value))

    override fun loadMore() = loadMore()

    override fun retry() = retry()

    override fun reveal(key: WallpaperKey) = reveal(key)
}

/** The summaries without repeated [WallpaperKey]s, first occurrence wins. */
fun List<WallpaperSummary>.distinctByKey(): List<WallpaperSummary> = distinctBy { it.key }
