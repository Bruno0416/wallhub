package io.github.bruno0416.app.features.details

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** In-memory hidden tags with the engine's duplicate rule (same normalized name in the same scope). */
class FakeHiddenTagsRepository : HiddenTagsRepository {
    val tags = mutableListOf<HiddenTag>()
    val drafts = mutableListOf<HiddenTagDraft>()
    val deleted = mutableListOf<Long>()

    /** Thrown by the next [add] (then cleared). */
    var addFailure: BridgeException? = null

    /** Thrown by every [delete] while set. */
    var deleteFailure: BridgeException? = null

    private val mutableRevision = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = mutableRevision
    private var nextId = 1L

    override suspend fun list(): List<HiddenTag> = tags.toList()

    override suspend fun add(draft: HiddenTagDraft): HiddenTag {
        drafts += draft
        addFailure?.let {
            addFailure = null
            throw it
        }
        val normalized = draft.name.trim().lowercase()
        if (tags.any { it.normalized == normalized && it.providerId == draft.providerId }) {
            throw BridgeException(ErrorKind.AlreadyExists)
        }
        val tag = HiddenTag(nextId++, draft.name, normalized, draft.providerId, draft.tagId, draft.enabled, createdAt = 0L)
        tags += tag
        mutableRevision.value++
        return tag
    }

    override suspend fun update(id: Long, draft: HiddenTagDraft): HiddenTag = error("not used")

    override suspend fun delete(id: Long): HiddenTag {
        deleteFailure?.let { throw it }
        val tag = tags.first { it.id == id }
        tags.remove(tag)
        deleted += id
        mutableRevision.value++
        return tag
    }

    override suspend fun restore(tag: HiddenTag): HiddenTag = tag.also { tags += it }

    override suspend fun clear(): Int = tags.size.also { tags.clear() }

    override suspend fun isEnabled(): Boolean = true

    override suspend fun setEnabled(enabled: Boolean) = Unit
}
