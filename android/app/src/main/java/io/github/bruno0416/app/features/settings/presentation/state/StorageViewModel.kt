package io.github.bruno0416.app.features.settings.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.CacheStats
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.features.settings.domain.StorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StorageUiState(
    val loading: Boolean = true,
    val stats: CacheStats? = null,
    val confirmClear: Boolean = false,
    val historyCount: Int = 0,
    val confirmClearHistory: Boolean = false,
    val clearing: Boolean = false,
    val error: ErrorKind? = null,
    /** Set after a successful clear so the screen can say so once. */
    val cleared: Boolean = false,
)

class StorageViewModel(private val repository: StorageRepository) : ViewModel() {
    private val mutable = MutableStateFlow(StorageUiState())
    val state: StateFlow<StorageUiState> = mutable.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutable.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val stats = repository.cacheStats()
                val history = repository.historyCount()
                mutable.update { it.copy(loading = false, stats = stats, historyCount = history) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(loading = false, error = e.kind) }
            }
        }
    }

    fun askClear() = mutable.update { it.copy(confirmClear = true) }

    fun dismissClear() = mutable.update { it.copy(confirmClear = false) }

    fun confirmClear() {
        mutable.update { it.copy(confirmClear = false, clearing = true, error = null) }
        viewModelScope.launch {
            try {
                repository.clearCache()
                val stats = repository.cacheStats()
                mutable.update { it.copy(clearing = false, stats = stats, cleared = true) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(clearing = false, error = e.kind) }
            }
        }
    }

    fun askClearHistory() = mutable.update { it.copy(confirmClearHistory = true) }

    fun dismissClearHistory() = mutable.update { it.copy(confirmClearHistory = false) }

    fun confirmClearHistory() {
        mutable.update { it.copy(confirmClearHistory = false, error = null) }
        viewModelScope.launch {
            try {
                repository.clearHistory()
                mutable.update { it.copy(historyCount = 0, cleared = true) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(error = e.kind) }
            }
        }
    }

    fun clearedShown() = mutable.update { it.copy(cleared = false) }
}
