package io.github.bruno0416.app.features.settings.presentation.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.features.settings.domain.LicenceComponent
import io.github.bruno0416.app.features.settings.domain.LicenceInventory
import io.github.bruno0416.app.features.settings.domain.LicenceRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the licence list shows. */
sealed interface LicencesUiState {
    data object Loading : LicencesUiState
    data object Failed : LicencesUiState
    data class Loaded(val inventory: LicenceInventory) : LicencesUiState
}

/** The open-source list (About > Open-source licences), read from the bundled inventory. */
class LicencesViewModel(private val repository: LicenceRepository) : ViewModel() {
    private val mutable = MutableStateFlow<LicencesUiState>(LicencesUiState.Loading)
    val state: StateFlow<LicencesUiState> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            mutable.value = try {
                LicencesUiState.Loaded(repository.inventory())
            } catch (error: IOException) {
                Log.w(TAG, "Licence inventory unreadable: ${error.javaClass.simpleName}")
                LicencesUiState.Failed
            }
        }
    }

    private companion object {
        const val TAG = "LicencesViewModel"
    }
}

/** One component with its texts, in inventory order (licence texts, then notices). */
sealed interface LicenceDetailUiState {
    data object Loading : LicenceDetailUiState
    data object Failed : LicenceDetailUiState
    data class Loaded(val component: LicenceComponent, val texts: List<LicenceTextBlock>) : LicenceDetailUiState
}

/** A text of a component; [notice] marks a NOTICE or extra file rather than the licence itself. */
data class LicenceTextBlock(val id: String, val body: String, val notice: Boolean)

/** The detail page of the component [name] at [version]. */
class LicenceDetailViewModel(
    private val repository: LicenceRepository,
    private val name: String,
    private val version: String,
) : ViewModel() {
    private val mutable = MutableStateFlow<LicenceDetailUiState>(LicenceDetailUiState.Loading)
    val state: StateFlow<LicenceDetailUiState> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            mutable.value = try {
                val component = repository.inventory().find(name, version)
                if (component == null) {
                    LicenceDetailUiState.Failed
                } else {
                    val blocks = component.allTexts.map { id ->
                        LicenceTextBlock(id, repository.text(id), notice = id !in component.texts)
                    }
                    LicenceDetailUiState.Loaded(component, blocks)
                }
            } catch (error: IOException) {
                Log.w(TAG, "Licence text unreadable: ${error.javaClass.simpleName}")
                LicenceDetailUiState.Failed
            }
        }
    }

    private companion object {
        const val TAG = "LicenceDetailViewModel"
    }
}
