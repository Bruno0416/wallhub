package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Handle of an open feed. A page request is valid only for the [generation] it was opened with. */
@Serializable
data class FeedHandle(
    @SerialName("feed_id") val feedId: Long,
    val generation: Long,
)

/** Progress of local refinement (filters applied on loaded results) for the last request. */
@Serializable
data class RefinementStatus(
    /** Remote pages fetched to produce this result. */
    @SerialName("pages_scanned") val pagesScanned: Int,
    /** Items dropped by local filters in those pages. */
    @SerialName("items_discarded") val itemsDiscarded: Int,
    /** True when the automatic look-ahead budget ran out; the user may continue manually. */
    @SerialName("budget_exhausted") val budgetExhausted: Boolean,
)

/** One page of a feed. */
@Serializable
data class FeedPage(
    val generation: Long,
    /** New, deduplicated items in display order. */
    val items: List<WallpaperSummary>,
    /** Last remote page fetched. */
    val page: Int,
    @SerialName("last_page") val lastPage: Int? = null,
    val total: Long? = null,
    @SerialName("end_reached") val endReached: Boolean,
    val refinement: RefinementStatus? = null,
    /** The provider's page cap stopped the feed; more items exist beyond it. */
    @SerialName("page_cap_reached") val pageCapReached: Boolean = false,
    /** How the user's hidden tags applied to this feed; null when none applies. */
    val exclusions: ExclusionStatus? = null,
)

/** How hidden tags are honoured by a feed. */
@Serializable
enum class ExclusionMode {
    /** The provider excluded them from the whole catalogue. */
    Native,

    /** Filtered from each loaded page using the tags it carries (bounded look-ahead). */
    LocalRefinement,

    /** Only the first part of the list reached the provider (term limit). */
    Partial,

    /** This search cannot combine exclusions (exact tag) or the provider cannot exclude. */
    NotApplicable,
}

/** Hidden-tag report of a feed page. */
@Serializable
data class ExclusionStatus(
    /** Hidden tags applicable to the provider. */
    val active: Int,
    val mode: ExclusionMode,
    /** Normalised hidden tags not applied because the user searched for them explicitly. */
    val lifted: List<String> = emptyList(),
)
