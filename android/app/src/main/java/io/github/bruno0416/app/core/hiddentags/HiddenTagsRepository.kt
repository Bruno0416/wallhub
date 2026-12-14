package io.github.bruno0416.app.core.hiddentags

import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import kotlinx.coroutines.flow.StateFlow

/**
 * The user's hidden tags, stored by the engine in SQLite. The engine applies them when a feed is
 * opened; [revision] increases after every change (list or master switch) so open feeds can be
 * reopened. Every suspend function throws `BridgeException` on an engine error.
 */
interface HiddenTagsRepository {
    /** Increases after each successful change; feeds reload when it moves. */
    val revision: StateFlow<Long>

    /** Oldest first. */
    suspend fun list(): List<HiddenTag>

    /** Fails with `AlreadyExists` when the same tag is already hidden in that scope. */
    suspend fun add(draft: HiddenTagDraft): HiddenTag

    suspend fun update(id: Long, draft: HiddenTagDraft): HiddenTag

    /** Returns the removed tag so the removal can be undone with [restore]. */
    suspend fun delete(id: Long): HiddenTag

    /** Re-adds a tag removed by [delete] (undo). */
    suspend fun restore(tag: HiddenTag): HiddenTag

    /** Removes every hidden tag; returns how many there were. */
    suspend fun clear(): Int

    /** Master switch, stored in the engine preferences. */
    suspend fun isEnabled(): Boolean

    suspend fun setEnabled(enabled: Boolean)
}
