package io.github.bruno0416.app.features.collections.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.domain.CollectionsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddToCollectionUiState(
    val loading: Boolean = true,
    val collections: List<Folder> = emptyList(),
    /** Ids of the collections that contain the wallpaper. */
    val memberOf: Set<Long> = emptySet(),
    val error: ErrorKind? = null,
    /** Inline "new collection" field; null while collapsed. */
    val form: NameForm? = null,
)

sealed interface AddToCollectionEvent {
    data class Failed(val kind: ErrorKind) : AddToCollectionEvent
}

/** Toggles the membership of one wallpaper in the user's collections. */
class AddToCollectionViewModel(
    private val summary: WallpaperSummary,
    private val repository: CollectionsRepository,
) : ViewModel() {
    private val mutable = MutableStateFlow(AddToCollectionUiState())
    val state: StateFlow<AddToCollectionUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<AddToCollectionEvent>(Channel.BUFFERED)
    val events: Flow<AddToCollectionEvent> = eventChannel.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        mutable.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val folders = repository.collections()
                val member = repository.containing(summary.key).toSet()
                mutable.update { it.copy(loading = false, collections = folders, memberOf = member) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(loading = false, error = e.kind) }
            }
        }
    }

    fun toggle(folder: Folder) {
        val wasMember = folder.id in mutable.value.memberOf
        setMembership(folder.id, !wasMember)
        viewModelScope.launch {
            try {
                if (wasMember) repository.remove(folder.id, summary.key) else repository.add(folder.id, summary)
                adjustCount(folder.id, if (wasMember) -1 else 1)
            } catch (e: BridgeException) {
                setMembership(folder.id, wasMember)
                eventChannel.send(AddToCollectionEvent.Failed(e.kind))
            }
        }
    }

    fun startCreate() = mutable.update { it.copy(form = NameForm()) }

    fun editName(text: String) = mutable.update { state -> state.copy(form = state.form?.edited(text)) }

    fun cancelCreate() = mutable.update { it.copy(form = null) }

    /** Creates the collection and puts the wallpaper in it. */
    fun submitCreate() {
        val form = mutable.value.form ?: return
        if (!form.canSubmit) return
        mutable.update { it.copy(form = form.copy(submitting = true, error = null)) }
        viewModelScope.launch {
            try {
                val folder = repository.create(form.text)
                repository.add(folder.id, summary)
                mutable.update {
                    it.copy(
                        form = null,
                        collections = listOf(folder.copy(itemCount = folder.itemCount + 1)) + it.collections,
                        memberOf = it.memberOf + folder.id,
                    )
                }
            } catch (e: BridgeException) {
                mutable.update { it.copy(form = form.copy(submitting = false, error = e.kind.toNameError())) }
            }
        }
    }

    private fun setMembership(id: Long, member: Boolean) = mutable.update {
        it.copy(memberOf = if (member) it.memberOf + id else it.memberOf - id)
    }

    private fun adjustCount(id: Long, delta: Int) = mutable.update { state ->
        state.copy(collections = state.collections.map { if (it.id == id) it.copy(itemCount = maxOf(0, it.itemCount + delta)) else it })
    }
}
