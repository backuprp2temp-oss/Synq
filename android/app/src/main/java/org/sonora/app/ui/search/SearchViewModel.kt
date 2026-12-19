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
import org.sonora.app.core.model.SearchHit
import org.sonora.app.core.model.SearchResults

/** The state of the search screen: what the field holds, what it suggests, and what it found. */
data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val searched: Boolean = false,
    val results: SearchResults? = null,
    /** The hits the provider suggests while the query is typed. */
    val suggestions: List<SearchHit> = emptyList(),
    /** The hits the listener chose out of earlier searches, newest first. */
    val history: List<SearchHit> = emptyList(),
    val error: String? = null,
)

/**
 * Searches the selected provider: quick suggestions while a query is typed, the whole answer
 * once it is submitted, and the history of the hits the listener chose.
 */
class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(SearchUiState())
    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var historyJob: Job? = null

    /** The current search state. */
    val state: StateFlow<SearchUiState> = mutableState.asStateFlow()

    init {
        loadHistory()
    }

    /** Updates the query and asks the provider what it suggests for it. */
    fun onQueryChange(query: String) {
        mutableState.update {
            it.copy(
                query = query,
                searched = false,
                results = null,
                suggestions = emptyList(),
                error = null,
            )
        }
        suggestJob?.cancel()
        searchJob?.cancel()
        if (query.isBlank()) {
            loadHistory()
            return
        }

        suggestJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            try {
                val suggested = coreClient.suggest(query.trim())
                mutableState.update { it.copy(suggestions = suggested.hits) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // The suggestions are a convenience: a failed one leaves the field alone and
                // the listener can still submit the query.
                mutableState.update { it.copy(suggestions = emptyList()) }
            }
        }
    }

    /** Runs the whole search for the query in the field, as the desktop app's field does. */
    fun submit() {
        val query = mutableState.value.query.trim()
        if (query.isEmpty()) {
            return
        }
        suggestJob?.cancel()
        searchJob?.cancel()
        mutableState.update { it.copy(loading = true, searched = true, error = null) }
        searchJob = viewModelScope.launch {
            try {
                val results = coreClient.search(query)
                mutableState.update {
                    it.copy(loading = false, searched = true, results = results)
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

    /** Files a chosen hit at the top of the search history. */
    fun remember(hit: SearchHit) {
        viewModelScope.launch {
            runCatching { coreClient.rememberSearchHit(hit) }
            loadHistory()
        }
    }

    /** Drops a hit from the search history. */
    fun forget(hit: SearchHit) {
        viewModelScope.launch {
            runCatching { coreClient.forgetSearchHit(hit.key) }
            loadHistory()
        }
    }

    /** Reads the hits the listener chose out of earlier searches. */
    private fun loadHistory() {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            val history = try {
                coreClient.searchHistory()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            mutableState.update { it.copy(history = history?.hits ?: emptyList()) }
        }
    }

    private companion object {
        const val SUGGEST_DEBOUNCE_MS = 250L
    }
}
