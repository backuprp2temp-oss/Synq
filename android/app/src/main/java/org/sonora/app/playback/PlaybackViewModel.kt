package org.sonora.app.playback

import android.app.Application
import android.content.ComponentName
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.SonoraCoreClient
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.Track

/** Coordinates native source resolution, the Media3 controller, and the visible queue. */
@OptIn(UnstableApi::class)
class PlaybackViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SonoraApplication
    private val coreClient: SonoraCoreClient = app.coreClient
    private val knownTracks = mutableMapOf<String, Track>()
    private val controllerReady = CompletableDeferred<MediaController>()
    private val mutableState = MutableStateFlow(PlaybackUiState())
    private val mutableEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private var controller: MediaController? = null

    /** Media3 keeps the future so the controller is not collected while it connects. */
    private var controllerFuture: Any? = null

    /** The current player and queue state. */
    val state: StateFlow<PlaybackUiState> = mutableState.asStateFlow()

    /** One-shot messages for the UI snackbar. */
    val events: SharedFlow<String> = mutableEvents.asSharedFlow()

    init {
        connectController()
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                refreshState()
            }
        }
    }

    /** Replaces the queue with this track and starts it. */
    fun play(track: Track) {
        if (track.id.isNullOrBlank()) {
            emitError(
                getApplication<Application>().getString(
                    R.string.playback_error,
                    getApplication<Application>().getString(R.string.playback_missing_id),
                ),
            )
            return
        }
        if (mutableState.value.resolving) return

        viewModelScope.launch {
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val source = resolveSource(track)
                val mediaController = controllerReady.await()
                val mediaId = PlaybackMediaFactory.mediaId(track)
                knownTracks[mediaId] = track
                NativeSourceRegistry.register(source)
                mediaController.setMediaItem(PlaybackMediaFactory.mediaItem(track, source))
                mediaController.prepare()
                mediaController.play()
            } catch (error: Exception) {
                emitError(
                    getApplication<Application>().getString(
                        R.string.playback_error,
                        error.message ?: error::class.java.simpleName,
                    ),
                )
            } finally {
                mutableState.update { it.copy(resolving = false) }
                refreshState()
            }
        }
    }

    /** Appends a track to the queue without replacing what is playing. */
    fun queue(track: Track) {
        if (track.id.isNullOrBlank()) {
            emitError(
                getApplication<Application>().getString(
                    R.string.playback_error,
                    getApplication<Application>().getString(R.string.playback_missing_id),
                ),
            )
            return
        }
        if (mutableState.value.resolving) return

        viewModelScope.launch {
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val source = resolveSource(track)
                val mediaController = controllerReady.await()
                val mediaId = PlaybackMediaFactory.mediaId(track)
                knownTracks[mediaId] = track
                NativeSourceRegistry.register(source)
                val item = PlaybackMediaFactory.mediaItem(track, source)
                if (mediaController.mediaItemCount == 0) {
                    mediaController.setMediaItem(item)
                    mediaController.prepare()
                } else {
                    mediaController.addMediaItem(item)
                }
                mutableEvents.emit(
                    getApplication<Application>().getString(R.string.playback_queue_added, track.name),
                )
            } catch (error: Exception) {
                emitError(
                    getApplication<Application>().getString(
                        R.string.playback_error,
                        error.message ?: error::class.java.simpleName,
                    ),
                )
            } finally {
                mutableState.update { it.copy(resolving = false) }
                refreshState()
            }
        }
    }

    /** Toggles play and pause on the active media session. */
    fun togglePlayPause() {
        val mediaController = controller ?: return
        if (mediaController.isPlaying) mediaController.pause() else mediaController.play()
    }

    /** Plays the item at a queue position. */
    fun playQueueIndex(index: Int) {
        val mediaController = controller ?: return
        if (index !in 0 until mediaController.mediaItemCount) return
        mediaController.seekTo(index, 0)
        mediaController.prepare()
        mediaController.play()
    }

    /** Removes one item from the queue. */
    fun removeQueueIndex(index: Int) {
        val mediaController = controller ?: return
        if (index !in 0 until mediaController.mediaItemCount) return
        val mediaId = mediaController.getMediaItemAt(index).mediaId
        mediaController.removeMediaItem(index)
        knownTracks.remove(mediaId)
        refreshState()
    }

    /** Clears every queued item. */
    fun clearQueue() {
        controller?.clearMediaItems()
        knownTracks.clear()
        refreshState()
    }

    private fun connectController() {
        val token = SessionToken(
            getApplication<Application>(),
            ComponentName(getApplication(), SonoraPlaybackService::class.java),
        )
        val future = MediaController.Builder(getApplication(), token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(playerListener)
                    controllerReady.complete(mediaController)
                    refreshState()
                } catch (error: Exception) {
                    val cause = (error as? ExecutionException)?.cause ?: error
                    controllerReady.completeExceptionally(cause)
                    mutableState.update {
                        it.copy(connected = false, error = cause.message)
                    }
                }
            },
            ContextCompat.getMainExecutor(getApplication()),
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshState()
        }

        override fun onPlayerError(error: PlaybackException) {
            emitError(
                getApplication<Application>().getString(
                    R.string.playback_error,
                    error.errorCodeName,
                ),
            )
            refreshState()
        }
    }

    private suspend fun resolveSource(track: Track): StreamSource {
        val id = requireNotNull(track.id) {
            getApplication<Application>().getString(R.string.playback_missing_id)
        }
        PoTokenHelper.start(getApplication())
        return try {
            coreClient.streamSource(id)
        } finally {
            PoTokenHelper.stop()
        }
    }

    private fun refreshState() {
        val mediaController = controller
        if (mediaController == null) {
            mutableState.update { it.copy(connected = false) }
            return
        }

        val queue = buildList {
            for (index in 0 until mediaController.mediaItemCount) {
                val mediaId = mediaController.getMediaItemAt(index).mediaId
                knownTracks[mediaId]?.let { add(PlaybackQueueEntry(mediaId, it)) }
            }
        }
        val current = mediaController.currentMediaItem
            ?.mediaId
            ?.let(knownTracks::get)
        mutableState.update {
            it.copy(
                connected = true,
                playing = mediaController.isPlaying,
                currentTrack = current,
                queue = queue,
            )
        }
    }

    private fun emitError(message: String) {
        mutableState.update { it.copy(error = message) }
        mutableEvents.tryEmit(message)
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        controllerFuture = null
        super.onCleared()
    }
}
