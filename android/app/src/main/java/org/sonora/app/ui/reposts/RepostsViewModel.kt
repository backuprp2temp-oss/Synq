package org.sonora.app.ui.reposts

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations

/** One feedback event after a repost toggle settles. */
sealed interface RepostMessage {
    data object Reposted : RepostMessage
    data object Removed : RepostMessage
    data object Failed : RepostMessage
}

/**
 * Tracks the songs the listener reposted on the active provider and applies optimistic toggles,
 * matching the desktop app's `state::Reposts`.
 */
class RepostsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient

    private val _repostedIds = MutableStateFlow<Set<String>>(emptySet())
    val repostedIds: StateFlow<Set<String>> = _repostedIds.asStateFlow()

    private val pending = mutableSetOf<String>()

    private val _messages = MutableSharedFlow<RepostMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<RepostMessage> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            coreClient.session.collectLatest { session ->
                pending.clear()
                if (session == null || !AndroidOperations.supports(session, AndroidOperation.REPOSTS)) {
                    _repostedIds.value = emptySet()
                    return@collectLatest
                }
                refresh()
            }
        }
    }

    /** Re-reads the active provider's repost list. */
    fun refresh() {
        val session = coreClient.session.value ?: return
        if (!AndroidOperations.supports(session, AndroidOperation.REPOSTS)) {
            _repostedIds.value = emptySet()
            return
        }
        viewModelScope.launch {
            try {
                _repostedIds.value = coreClient.repostedTracks().toSet()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("reposts", "Cannot read reposted tracks", error)
            }
        }
    }

    /** Reposts [trackId] or removes the repost, rolling back if the provider refuses. */
    fun toggle(trackId: String) {
        if (trackId.isBlank()) return
        val session = coreClient.session.value ?: return
        if (!AndroidOperations.supports(session, AndroidOperation.REPOSTS)) return
        if (!pending.add(trackId)) return

        val next = trackId !in _repostedIds.value
        flip(trackId, next)
        viewModelScope.launch {
            try {
                coreClient.setReposted(trackId, next)
                _messages.tryEmit(if (next) RepostMessage.Reposted else RepostMessage.Removed)
            } catch (cancelled: CancellationException) {
                flip(trackId, !next)
                throw cancelled
            } catch (error: Exception) {
                Log.w("reposts", "Cannot update repost for $trackId", error)
                flip(trackId, !next)
                _messages.tryEmit(RepostMessage.Failed)
            } finally {
                pending.remove(trackId)
            }
        }
    }

    private fun flip(trackId: String, reposted: Boolean) {
        _repostedIds.value = if (reposted) {
            _repostedIds.value + trackId
        } else {
            _repostedIds.value - trackId
        }
    }
}
