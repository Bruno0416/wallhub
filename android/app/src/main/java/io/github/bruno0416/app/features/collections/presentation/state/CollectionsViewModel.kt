package io.github.bruno0416.app.features.collections.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.features.collections.domain.CollectionsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionsUiState(
    val loading: Boolean = true,
    val collections: List<Folder> = emptyList(),
    val error: ErrorKind? = null,
    /** Open create or rename dialog, null when closed. */
    val form: NameForm? = null,
    val deleting: Folder? = null,
)

sealed interface CollectionsEvent {
    data class Failed(val kind: ErrorKind) : CollectionsEvent
}

class CollectionsViewModel(private val repository: CollectionsRepository) : ViewModel() {
    private val mutable = MutableStateFlow(CollectionsUiState())
    val state: StateFlow<CollectionsUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<CollectionsEvent>(Channel.BUFFERED)
    val events: Flow<CollectionsEvent> = eventChannel.receiveAsFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                val list = repository.collections()
                mutable.update { it.copy(loading = false, collections = list, error = null) }
            } catch (e: BridgeException) {
                mutable.update { if (it.collections.isEmpty()) it.copy(loading = false, error = e.kind) else it.copy(loading = false) }
            }
        }
    }

    fun startCreate() = mutable.update { it.copy(form = NameForm()) }

    fun startRename(folder: Folder) = mutable.update { it.copy(form = NameForm(targetId = folder.id, text = folder.name)) }

    fun editName(text: String) = mutable.update { state -> state.copy(form = state.form?.edited(text)) }

    fun dismissForm() = mutable.update { it.copy(form = null) }

    fun submitForm() {
        val form = mutable.value.form ?: return
        if (!form.canSubmit) return
        mutable.update { it.copy(form = form.copy(submitting = true, error = null)) }
        viewModelScope.launch {
            try {
                val target = form.targetId
                if (target == null) repository.create(form.text) else repository.rename(target, form.text)
                mutable.update { it.copy(form = null) }
                refresh()
            } catch (e: BridgeException) {
                mutable.update { it.copy(form = form.copy(submitting = false, error = e.kind.toNameError())) }
            }
        }
    }

    fun askDelete(folder: Folder) = mutable.update { it.copy(deleting = folder) }

    fun dismissDelete() = mutable.update { it.copy(deleting = null) }

    fun confirmDelete() {
        val folder = mutable.value.deleting ?: return
        mutable.update { it.copy(deleting = null) }
        viewModelScope.launch {
            try {
                repository.delete(folder.id)
                mutable.update { state -> state.copy(collections = state.collections.filterNot { it.id == folder.id }) }
            } catch (e: BridgeException) {
                eventChannel.send(CollectionsEvent.Failed(e.kind))
            }
        }
    }
}
