package org.sonora.app.ui.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.MusicGenre

/** The state of the browse page, which lists the provider's own categories. */
data class BrowseUiState(
    /** Whether the categories are being read. */
    val loading: Boolean = false,
    /** The categories the provider offers. */
    val categories: List<MusicGenre> = emptyList(),
    /** The last failure, when one happened. */
    val error: String? = null,
)

/**
 * The browse page, which lists the categories the selected provider offers.
 *
 * The categories come from the provider's own catalogue, so a provider that has none shows an
 * empty page rather than the bridge naming one.
 */
class BrowseViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(BrowseUiState())
    private var loadJob: Job? = null

    /** The current browse state. */
    val state: StateFlow<BrowseUiState> = mutableState.asStateFlow()

    /** Reads the categories again, keeping what is on screen until the new ones land. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val categories = coreClient.genres()
                mutableState.value = BrowseUiState(loading = false, categories = categories)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(
                    loading = false,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }
}
