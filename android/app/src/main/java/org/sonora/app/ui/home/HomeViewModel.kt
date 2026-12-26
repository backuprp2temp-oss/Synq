package org.sonora.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.HomeFeed

/** The state of the guest home screen. */
data class HomeUiState(
    val loading: Boolean = true,
    val feed: HomeFeed? = null,
    val error: String? = null,
)

/** Loads the native guest home feed. */
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(HomeUiState())
    private var loadJob: Job? = null

    /** The current home state. */
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    /** Reloads the home feed after an error or a manual retry. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                val feed = coreClient.home()
                mutableState.value = HomeUiState(loading = false, feed = feed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = HomeUiState(
                    loading = false,
                    feed = mutableState.value.feed,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }
}
