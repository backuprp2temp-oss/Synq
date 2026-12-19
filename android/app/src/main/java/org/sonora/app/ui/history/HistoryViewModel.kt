package org.sonora.app.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.HistoryPlay

/** The state of the listening history. */
data class HistoryUiState(
    /** Whether the history is being loaded. */
    val loading: Boolean = false,
    /** The plays the history holds, newest first. */
    val plays: List<HistoryPlay> = emptyList(),
    /** The last failure, when one happened. */
    val error: String? = null,
)

/** What one history edit reported to the listener. */
sealed interface HistoryMessage {
    /** A play left the history and can be put back. */
    data class Removed(val track: String, val token: String) : HistoryMessage

    /** The history was cleared. */
    data object Cleared : HistoryMessage

    /** The edit did not reach the history. */
    data class Failed(val detail: String) : HistoryMessage
}

/** The string resource that reports one history edit to the listener. */
internal fun historyMessageResource(message: HistoryMessage): Int = when (message) {
    is HistoryMessage.Removed -> R.string.history_removed
    HistoryMessage.Cleared -> R.string.history_cleared
    is HistoryMessage.Failed -> R.string.history_failed
}

/**
 * The listening history the listener sees, and the edits they can make to it.
 *
 * The history is kept by the native core, so a play made on this device is remembered even
 * when the app is closed, and the provider's own plays fold into the same list.
 */
class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(HistoryUiState())
    private val mutableMessages = MutableSharedFlow<HistoryMessage>(extraBufferCapacity = 8)
    private var loadJob: Job? = null

    /** The current history state. */
    val state: StateFlow<HistoryUiState> = mutableState.asStateFlow()

    /** What each history edit reported to the listener. */
    val messages: SharedFlow<HistoryMessage> = mutableMessages.asSharedFlow()

    /** Reads the history again, keeping what is on screen until the new plays land. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val history = coreClient.history()
                mutableState.value = HistoryUiState(loading = false, plays = history.plays)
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

    /** Removes one play from the history, and remembers how to put it back. */
    fun remove(play: HistoryPlay) {
        val trackId = play.track.id
        val playedAt = play.playedAt
        if (trackId == null || playedAt == null) return
        viewModelScope.launch {
            try {
                val token = coreClient.removePlay(trackId, playedAt)
                if (token == null) {
                    refresh()
                    return@launch
                }
                mutableMessages.emit(HistoryMessage.Removed(play.track.name, token))
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(HistoryMessage.Failed(failureDetail(error)))
            }
        }
    }

    /** Puts a removed play back into the history. */
    fun restore(token: String) {
        viewModelScope.launch {
            try {
                coreClient.restorePlay(token)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(HistoryMessage.Failed(failureDetail(error)))
            }
        }
    }

    /** Deletes every play of the account. */
    fun clear() {
        viewModelScope.launch {
            try {
                coreClient.clearHistory()
                mutableMessages.emit(HistoryMessage.Cleared)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(HistoryMessage.Failed(failureDetail(error)))
            }
        }
    }

    private fun failureDetail(error: Exception): String =
        error.message?.takeIf { it.isNotBlank() }
            ?: getApplication<Application>().getString(R.string.history_failed_unknown)
}
