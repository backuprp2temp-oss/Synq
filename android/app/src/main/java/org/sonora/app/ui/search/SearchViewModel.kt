package org.sonora.app.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.SearchResults

/** The state of the debounced guest search screen. */
data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val searched: Boolean = false,
    val results: SearchResults? = null,
    val error: String? = null,
)

/** Debounces search text before asking the native guest catalog. */
class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(SearchUiState())
    private var searchJob: Job? = null

    /** The current search state. */
    val state: StateFlow<SearchUiState> = mutableState.asStateFlow()

    /** Updates the query and restarts the debounce window. */
    fun onQueryChange(query: String) {
        mutableState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            mutableState.value = SearchUiState(query = query)
            return
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                val results = coreClient.search(query.trim())
                mutableState.update {
                    it.copy(
                        loading = false,
                        searched = true,
                        results = results,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        loading = false,
                        searched = true,
                        error = error.message ?: error::class.java.simpleName,
                    )
                }
            }
        }
    }

    /** Clears the current query and results. */
    fun clear() {
        onQueryChange("")
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}
