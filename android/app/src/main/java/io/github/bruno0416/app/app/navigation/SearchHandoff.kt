package io.github.bruno0416.app.app.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.bruno0416.app.core.model.SearchQuery

/**
 * Carries queries between Explore and Search without coupling the two features.
 *
 * Explore hands its current query to Search when the search bar opens ([seed]); Search hands the
 * submitted query back ([pending]) and pops itself, and Explore consumes it once. An exact tag
 * search carries only the tag id in its query, so its display name travels alongside
 * ([seedTagName], [pendingTagName]).
 */
@Stable
class SearchHandoff {
    /** Query Explore was showing when Search opened; seeds the form when nothing was saved. */
    var seed: SearchQuery? by mutableStateOf(null)

    /** Display name of [seed]'s exact tag, when it has one. */
    var seedTagName: String? by mutableStateOf(null)

    /** Query submitted by Search and not yet applied by Explore. */
    var pending: SearchQuery? by mutableStateOf(null)
        private set

    /** Display name of [pending]'s exact tag, when it has one. */
    var pendingTagName: String? by mutableStateOf(null)
        private set

    fun open(current: SearchQuery, tagName: String?) {
        seed = current
        seedTagName = tagName
    }

    fun submit(query: SearchQuery, tagName: String? = null) {
        pendingTagName = tagName
        pending = query
    }

    fun consume() {
        pending = null
        pendingTagName = null
    }
}
