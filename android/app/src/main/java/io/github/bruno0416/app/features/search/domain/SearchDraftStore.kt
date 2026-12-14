package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.ProviderId

/**
 * Process-lifetime holder of the Search drafts. Back pops the Search entry and its ViewModel (and
 * its `SavedStateHandle`) with it; this keeps the drafts so reopening Search restores them. After
 * process death the `SavedStateHandle` restore takes over. Owned by the composition root.
 *
 * Drafts are kept **per provider** (ADR-0003): [draftFor] returns only the draft written for that
 * provider, so switching provider never carries filters of another provider's capabilities over,
 * and switching back finds that provider's draft again.
 */
class SearchDraftStore {
    private val drafts = mutableMapOf<ProviderId?, SearchDraft>()

    /** Provider of the last saved draft (answers [draftFor] while the provider is not known yet). */
    @Volatile
    private var lastProviderId: ProviderId? = null

    @Synchronized
    fun save(providerId: ProviderId?, draft: SearchDraft) {
        drafts[providerId] = draft
        lastProviderId = providerId
    }

    /** The kept draft of [providerId]; null [providerId] (not known yet) means the last saved one. */
    @Synchronized
    fun draftFor(providerId: ProviderId?): SearchDraft? = drafts[providerId ?: lastProviderId]

    /** Drops the draft of [providerId] (a submitted search), or every draft when null. */
    @Synchronized
    fun clear(providerId: ProviderId? = null) {
        if (providerId == null) drafts.clear() else drafts.remove(providerId)
    }
}
