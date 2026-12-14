package io.github.bruno0416.app.features.hiddentags.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * [HiddenTagsRepository] over the engine bridge. One instance per process (composition root). The
 * master switch goes through the shared [preferences] so no screen writes a stale copy back.
 */
class EngineHiddenTagsRepository(
    private val engine: suspend () -> EngineApi,
    private val preferences: PreferencesRepository,
) : HiddenTagsRepository {
    private val changes = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = changes.asStateFlow()

    private inline fun <T> changed(result: T): T = result.also { changes.update { it + 1 } }

    override suspend fun list(): List<HiddenTag> = engine().hiddenTagsList()

    override suspend fun add(draft: HiddenTagDraft): HiddenTag = changed(engine().hiddenTagAdd(draft))

    override suspend fun update(id: Long, draft: HiddenTagDraft): HiddenTag =
        changed(engine().hiddenTagUpdate(id, draft))

    override suspend fun delete(id: Long): HiddenTag = changed(engine().hiddenTagDelete(id))

    override suspend fun restore(tag: HiddenTag): HiddenTag =
        add(HiddenTagDraft(tag.name, tag.providerId, tag.tagId, tag.enabled))

    override suspend fun clear(): Int = changed(engine().hiddenTagsClear())

    override suspend fun isEnabled(): Boolean {
        if (!preferences.loaded.value) preferences.load()
        return preferences.preferences.value.hiddenTagsEnabled
    }

    override suspend fun setEnabled(enabled: Boolean) {
        if (preferences.preferences.value.hiddenTagsEnabled == enabled) return
        preferences.update { it.copy(hiddenTagsEnabled = enabled) }
        changes.update { it + 1 }
    }
}
