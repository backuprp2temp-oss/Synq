package org.sonora.app.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.Library

/** The state of the signed-in provider library. */
data class LibraryUiState(
    /** Whether the library is being loaded. */
    val loading: Boolean = false,
    /** The library last read from the provider. */
    val library: Library? = null,
    /** The last library failure, when one happened. */
    val error: String? = null,
)

/** Loads the active provider's saved library only while an account is signed in. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(LibraryUiState())
    private var loadJob: Job? = null

    /** The current library state. */
    val state: StateFlow<LibraryUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            coreClient.session
                .filterNotNull()
                .distinctUntilChangedBy { session ->
                    "${session.scope.provider}:${session.scope.account}:${session.profile.id}"
                }
                .collect { session ->
                    loadJob?.cancel()
                    if (session.authenticated) refresh() else mutableState.value = LibraryUiState()
                }
        }
    }

    /** Reloads the saved library after an error or a manual retry. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val library = coreClient.library()
                mutableState.value = LibraryUiState(loading = false, library = library)
            } catch (error: Exception) {
                mutableState.value = LibraryUiState(
                    loading = false,
                    library = mutableState.value.library,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }
}
