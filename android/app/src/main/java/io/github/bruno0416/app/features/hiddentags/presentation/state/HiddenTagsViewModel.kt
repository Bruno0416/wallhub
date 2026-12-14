package io.github.bruno0416.app.features.hiddentags.presentation.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAG_MAX_CHARS
import io.github.bruno0416.app.core.hiddentags.HiddenTagError
import io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository
import io.github.bruno0416.app.core.hiddentags.normalizeTag
import io.github.bruno0416.app.core.hiddentags.toHiddenTagError
import io.github.bruno0416.app.core.hiddentags.validateHiddenTag
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the hidden-tags screen: list, master switch, add/edit with live validation,
 * per-tag toggle, delete with undo and "Clear all". Changes are optimistic and rolled back with a
 * message when the engine refuses them; the engine (SQLite) stays the authority.
 *
 * @param scopes providers a tag can be scoped to (those that declare tag exclusion).
 */
class HiddenTagsViewModel(
    private val repository: HiddenTagsRepository,
    private val scopes: suspend () -> List<HiddenTagScope>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HiddenTagsUiState())
    val state: StateFlow<HiddenTagsUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<HiddenTagsEvent>(Channel.BUFFERED)
    val events: Flow<HiddenTagsEvent> = eventChannel.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = HiddenTagsLoad.Loading) }
        viewModelScope.launch {
            try {
                val tags = repository.list()
                val enabled = repository.isEnabled()
                val scopes = scopes()
                mutableState.update { it.copy(load = HiddenTagsLoad.Ready, tags = tags, enabled = enabled, scopes = scopes) }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Hidden tags failed to load: ${error.kind}")
                mutableState.update { it.copy(load = HiddenTagsLoad.Failed(error.kind)) }
            }
        }
    }

    // Master switch ----------------------------------------------------------------------------------

    fun setEnabled(enabled: Boolean) {
        val before = state.value.enabled
        if (before == enabled) return
        mutableState.update { it.copy(enabled = enabled) }
        viewModelScope.launch {
            try {
                repository.setEnabled(enabled)
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Hidden tags switch failed: ${error.kind}")
                mutableState.update { it.copy(enabled = before) }
                eventChannel.send(HiddenTagsEvent.Failed(HiddenTagError.Failed))
            }
        }
    }

    // Editor -----------------------------------------------------------------------------------------

    /** Opens an empty form, or says the list is full. */
    fun startAdd() {
        if (state.value.isFull) {
            eventChannel.trySend(HiddenTagsEvent.Failed(HiddenTagError.Full))
            return
        }
        mutableState.update { it.copy(editor = HiddenTagEditor(error = HiddenTagError.Empty)) }
    }

    fun startEdit(tag: HiddenTag) = mutableState.update {
        it.copy(
            editor = HiddenTagEditor(
                id = tag.id,
                name = tag.name,
                providerId = tag.providerId,
                enabled = tag.enabled,
                tagId = tag.tagId,
            ),
        )
    }

    /** Live validation: format first, then a duplicate in the same scope. */
    fun setName(name: String) = editEditor { it.copy(name = name.take(HIDDEN_TAG_MAX_CHARS * 2), touched = true) }

    fun setScope(providerId: ProviderId?) = editEditor { it.copy(providerId = providerId) }

    fun dismissEditor() = mutableState.update { it.copy(editor = null) }

    fun saveEditor() {
        val editor = state.value.editor ?: return
        if (editor.saving) return
        val error = validate(editor)
        if (error != null) {
            mutableState.update { it.copy(editor = editor.copy(error = error, touched = true)) }
            return
        }
        val original = editor.id?.let { id -> state.value.tags.firstOrNull { it.id == id } }
        if (original != null && original.name == editor.name.trim() && original.providerId == editor.providerId) {
            dismissEditor()
            return
        }
        val keepTagId = original != null &&
            original.normalized == normalizeTag(editor.name) && original.providerId == editor.providerId
        val draft = HiddenTagDraft(
            name = editor.name.trim(),
            providerId = editor.providerId,
            tagId = if (keepTagId) editor.tagId else null,
            enabled = editor.enabled,
        )
        mutableState.update { it.copy(editor = editor.copy(saving = true, error = null)) }
        viewModelScope.launch {
            try {
                val saved = if (editor.id == null) repository.add(draft) else repository.update(editor.id, draft)
                mutableState.update { s ->
                    s.copy(
                        tags = if (s.tags.any { it.id == saved.id }) s.tags.map { if (it.id == saved.id) saved else it } else s.tags + saved,
                        editor = null,
                    )
                }
            } catch (failure: BridgeException) {
                if (failure.kind == ErrorKind.Cancelled) throw failure
                Log.w(TAG, "Saving a hidden tag failed: ${failure.kind}")
                val mapped = errorOf(failure, adding = editor.id == null)
                mutableState.update { s -> s.copy(editor = s.editor?.copy(saving = false, error = mapped, touched = true)) }
                // Deleted elsewhere: refresh so the stale row disappears.
                if (failure.kind == ErrorKind.NotFound) reload()
            }
        }
    }

    // Per-tag toggle ---------------------------------------------------------------------------------

    fun setTagEnabled(tag: HiddenTag, enabled: Boolean) {
        if (tag.enabled == enabled) return
        replace(tag.copy(enabled = enabled))
        viewModelScope.launch {
            try {
                replace(repository.update(tag.id, HiddenTagDraft(tag.name, tag.providerId, tag.tagId, enabled)))
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Toggling a hidden tag failed: ${error.kind}")
                replace(tag)
                eventChannel.send(HiddenTagsEvent.Failed(error.kind.toHiddenTagError()))
                if (error.kind == ErrorKind.NotFound) reload()
            }
        }
    }

    // Delete and undo --------------------------------------------------------------------------------

    fun delete(tag: HiddenTag) {
        mutableState.update { s -> s.copy(tags = s.tags.filterNot { it.id == tag.id }) }
        viewModelScope.launch {
            try {
                eventChannel.send(HiddenTagsEvent.Deleted(repository.delete(tag.id)))
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Deleting a hidden tag failed: ${error.kind}")
                // Gone already is the wanted outcome; anything else restores the list from the engine.
                if (error.kind != ErrorKind.NotFound) eventChannel.send(HiddenTagsEvent.Failed(error.kind.toHiddenTagError()))
                reload()
            }
        }
    }

    /** Puts back a tag removed by [delete]; it goes last, as the engine orders it (oldest first). */
    fun undoDelete(tag: HiddenTag) {
        viewModelScope.launch {
            try {
                val restored = repository.restore(tag)
                mutableState.update { s -> s.copy(tags = s.tags.filterNot { it.id == restored.id } + restored) }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Restoring a hidden tag failed: ${error.kind}")
                eventChannel.send(HiddenTagsEvent.Failed(errorOf(error, adding = true)))
            }
        }
    }

    // Clear all --------------------------------------------------------------------------------------

    fun requestClear() {
        if (state.value.tags.isNotEmpty()) mutableState.update { it.copy(confirmClear = true) }
    }

    fun dismissClear() = mutableState.update { it.copy(confirmClear = false) }

    fun confirmClear() {
        if (!state.value.confirmClear) return
        mutableState.update { it.copy(confirmClear = false) }
        viewModelScope.launch {
            try {
                val removed = repository.clear()
                mutableState.update { it.copy(tags = emptyList()) }
                eventChannel.send(HiddenTagsEvent.Cleared(removed))
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Clearing hidden tags failed: ${error.kind}")
                eventChannel.send(HiddenTagsEvent.Failed(error.kind.toHiddenTagError()))
                reload()
            }
        }
    }

    // Internals --------------------------------------------------------------------------------------

    private fun validate(editor: HiddenTagEditor): HiddenTagError? {
        validateHiddenTag(editor.name)?.let { return it }
        val normalized = normalizeTag(editor.name)
        val duplicate = state.value.tags.any {
            it.id != editor.id && it.normalized == normalized && it.providerId == editor.providerId
        }
        return if (duplicate) HiddenTagError.Duplicate else null
    }

    private fun editEditor(transform: (HiddenTagEditor) -> HiddenTagEditor) = mutableState.update { s ->
        val editor = s.editor ?: return@update s
        val next = transform(editor)
        s.copy(editor = next.copy(error = validate(next)))
    }

    private fun replace(tag: HiddenTag) = mutableState.update { s ->
        s.copy(tags = s.tags.map { if (it.id == tag.id) tag else it })
    }

    /**
     * The engine reports a full list as invalid input. The form was validated already, so an
     * invalid add re-reads the list (it may have grown elsewhere) to tell the limit apart.
     */
    private suspend fun errorOf(failure: BridgeException, adding: Boolean): HiddenTagError {
        if (adding && failure.kind == ErrorKind.InvalidInput) {
            reload()
            if (state.value.isFull) return HiddenTagError.Full
        }
        return failure.kind.toHiddenTagError()
    }

    private suspend fun reload() {
        try {
            val tags = repository.list()
            mutableState.update { it.copy(tags = tags, load = HiddenTagsLoad.Ready) }
        } catch (error: BridgeException) {
            if (error.kind == ErrorKind.Cancelled) throw error
            Log.w(TAG, "Reloading hidden tags failed: ${error.kind}")
            eventChannel.send(HiddenTagsEvent.Failed(HiddenTagError.Failed))
        }
    }

    companion object {
        private const val TAG = "HiddenTags"

        /** Factory for the composition root: `HiddenTagsViewModel.factory(repository, scopes)`. */
        fun factory(
            repository: HiddenTagsRepository,
            scopes: suspend () -> List<HiddenTagScope>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HiddenTagsViewModel(repository, scopes) }
        }

        /** The scopes [descriptors] offer, in registry order; providers that cannot exclude tags are left out. */
        fun scopesOf(descriptors: List<ProviderDescriptor>): List<HiddenTagScope> = descriptors.mapNotNull { it.toHiddenTagScope() }
    }
}

/** The scope this provider offers to hidden tags, or null when it cannot exclude tags. */
fun ProviderDescriptor.toHiddenTagScope(): HiddenTagScope? = when (capabilities.tagExclusion) {
    FilterSupport.Native -> HiddenTagScope(id, displayName, native = true)
    FilterSupport.LocalRefinement -> HiddenTagScope(id, displayName, native = false)
    FilterSupport.Unsupported -> null
}
