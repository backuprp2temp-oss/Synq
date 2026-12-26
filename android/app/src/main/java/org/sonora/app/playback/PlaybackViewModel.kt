package org.sonora.app.playback

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.os.DeadObjectException
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.CoreJson
import org.sonora.app.core.SonoraCoreClient
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track

private const val CONTROLLER_CONNECT_TIMEOUT_MILLIS = 5_000L

/** Details of a removed queue row so Undo can restore it to its exact previous slot. */
data class RemovedQueueItem(
    val occurrenceId: String,
    val track: Track,
    val index: Int,
    val suggested: Boolean,
)

/** Coordinates native source resolution, the Media3 controller, and the visible queue. */
@OptIn(UnstableApi::class)
class PlaybackViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SonoraApplication
    private val coreClient: SonoraCoreClient = app.coreClient
    private val coverStore = app.coverStore
    private val mutableState = MutableStateFlow(PlaybackUiState())
    private val mutablePositionMillis = MutableStateFlow(0L)
    private var lastSkipRangesEncoded: String = ""
    private var lastSkipRangesDecoded: List<SkipSegment> = emptyList()
    private val mutableEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val connectedController = MutableStateFlow<MediaController?>(null)
    private var controller: MediaController? = null
    private val queueSnapshots = PlaybackQueueSnapshotTracker()
    private var lastMappedGeneration: Long = Long.MIN_VALUE
    private var lastMappedRevision: Long = Long.MIN_VALUE
    private var lastMappedOccurrenceId: String? = null
    private var mappedCurrentTrack: Track? = null
    private var mappedQueue: List<PlaybackQueueEntry> = emptyList()
    private var pendingOptimisticOps = 0
    private var syncInFlight = false
    private var syncRequestedWhileInFlight = false
    private var resolvingCount = 0
    private var connectionAttempt = 0
    private var reconnectJob: Job? = null
    private var errorReportJob: Job? = null

    /** The queue kept across restarts, below the app's private directory. */
    private val persistence by lazy {
        PlaybackQueuePersistence(File(app.filesDir, PLAYBACK_QUEUE_FILE))
    }

    /** The songs the provider marks as made by AI, and what it said about them. */
    private val aiFilter = AiFilter()

    /** Whether the AI filter is asking the provider at this moment. */
    private var aiFilterAsking = false

    /** Whether the active provider marks the songs it says were made by AI. */
    private var marksAiMusic = false

    /** Whether the queue of the last launch has already been looked for. */
    private var restored = false

    /** Media3 keeps the future so the controller is not collected while it connects. */
    private var controllerFuture: ListenableFuture<MediaController>? = null

    /** The current player and queue state. */
    val state: StateFlow<PlaybackUiState> = mutableState.asStateFlow()

    /** The current playback position in milliseconds, updated separately to avoid root recomposition. */
    val positionMillis: StateFlow<Long> = mutablePositionMillis.asStateFlow()

    /** One-shot messages for the UI snackbar. */
    val events: SharedFlow<String> = mutableEvents.asSharedFlow()

    init {
        // A cover the listener chose for a song is the cover the player shows, so the
        // player is redrawn when one is chosen.
        viewModelScope.launch {
            coverStore.covers.collect {
                lastMappedGeneration = Long.MIN_VALUE
                lastMappedRevision = Long.MIN_VALUE
                lastMappedOccurrenceId = null
                refreshState()
            }
        }
    }

    /** Replaces the queue with this track and starts it. */
    fun play(track: Track) {
        play(track, 0L)
    }

    /**
     * Replaces the queue with a full album, playlist, or collection and starts at [startIndex].
     *
     * Tracks are loaded as lazy placeholders so playback starts immediately without waiting to
     * resolve signed stream URLs for every track in the list.
     */
    fun playFromList(
        tracks: List<Track>,
        startIndex: Int = 0,
        contextLabel: String? = null,
    ) {
        val playable = tracks.filter { !it.id.isNullOrBlank() }
        if (playable.isEmpty()) {
            emitMissingId()
            return
        }
        val selectedTrack = tracks.getOrNull(startIndex)
        val safeIndex = selectedTrack?.id?.let { id ->
            playable.indexOfFirst { it.id == id }
        }?.takeIf { it >= 0 } ?: startIndex.coerceIn(0, playable.lastIndex)

        val args = ownerBundle() ?: return
        args.putString(
            PlaybackSessionCommands.EXTRA_QUEUE_TRACKS,
            PlaybackQueueCodec.encodeTracks(playable),
        )
        args.putInt(PlaybackSessionCommands.EXTRA_QUEUE_START_INDEX, safeIndex)
        contextLabel?.takeIf { it.isNotBlank() }?.let {
            args.putString(PlaybackSessionCommands.EXTRA_QUEUE_CONTEXT_LABEL, it)
        }
        viewModelScope.launch {
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val result = sendQueueCommand(PlaybackSessionCommands.QUEUE_REPLACE_LIST, args)
                requireQueueSuccess(result)
            } catch (error: Exception) {
                emitPlaybackError(error)
            } finally {
                mutableState.update { it.copy(resolving = resolvingCount > 0) }
                refreshState()
            }
        }
    }

    /**
     * Replaces the queue with this track and starts it at a moment of the song.
     *
     * The moment is where a comment was left, so the listener hears the song from there.
     */
    fun playFrom(track: Track, positionMillis: Long) {
        play(track, positionMillis)
    }

    /** Replaces the queue with this track and starts it at the given position. */
    private fun play(track: Track, positionMillis: Long) {
        if (track.id.isNullOrBlank()) {
            emitMissingId()
            return
        }
        if (mutableState.value.resolving) return

        viewModelScope.launch {
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val source = resolveSource(track)
                requireCurrentScope(source)
                val result = sendQueueCommand(
                    PlaybackSessionCommands.QUEUE_REPLACE,
                    queueItemArgs(track, source, positionMillis = positionMillis),
                )
                requireQueueSuccess(result)
            } catch (error: Exception) {
                emitPlaybackError(error)
            } finally {
                mutableState.update { it.copy(resolving = false) }
                refreshState()
            }
        }
    }

    /** Appends a track to the queue without replacing what is playing. */
    fun queue(track: Track) {
        addToQueue(track, QueuePlacement.APPEND)
    }

    /** Starts a radio station from one song and plays it. */
    fun startRadio(track: Track) {
        val id = track.id
        if (id.isNullOrBlank()) {
            emitMissingId()
            return
        }
        startRadio(RadioSeedKind.TRACK, id)
    }

    /** Starts a radio station from one collection and plays it. */
    fun startRadio(seed: RadioSeedKind, id: String) {
        if (mutableState.value.resolving) return

        viewModelScope.launch {
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val station = when (seed) {
                    RadioSeedKind.TRACK -> coreClient.trackRadio(id)
                    else -> coreClient.collectionRadio(seed.wireName, id)
                }
                val owner = requireCurrentOwner()
                val entries = station.tracks
                    .take(MAX_STATION_TRACKS)
                    .mapNotNull { track ->
                        val trackId = track.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        track to LazyStreamSource.placeholder(owner, trackId)
                    }
                if (entries.isEmpty()) {
                    throw IllegalStateException("The radio station has no song that can be played")
                }
                val args = ownerBundle()
                    ?: throw IllegalStateException("The provider session is not ready")
                args.putString(
                    PlaybackSessionCommands.EXTRA_QUEUE_STATION_ITEMS,
                    PlaybackQueueCodec.encodeStationItems(
                        entries.map { (track, source) ->
                            PlaybackStationItem(track, PlaybackQueueCodec.sourcePayload(source))
                        },
                    ),
                )
                args.putString(
                    PlaybackSessionCommands.EXTRA_QUEUE_STATION,
                    PlaybackQueueCodec.encodeStation(
                        PlaybackStation(
                            seed = seed,
                            id = id,
                            continuation = station.next,
                            lookahead = station.lookahead,
                            dry = station.dry,
                        ),
                    ),
                )
                val result = sendQueueCommand(
                    PlaybackSessionCommands.QUEUE_START_STATION,
                    args,
                )
                requireQueueSuccess(result)
            } catch (error: Exception) {
                emitPlaybackError(error)
            } finally {
                mutableState.update { it.copy(resolving = false) }
                refreshState()
            }
        }
    }

    /** Inserts a track immediately after the current queue item. */
    fun playNext(track: Track) {
        addToQueue(track, QueuePlacement.NEXT)
    }

    /** Appends a track to the end of the queue. */
    fun playLast(track: Track) {
        addToQueue(track, QueuePlacement.LAST)
    }

    /** Toggles play and pause on the active media session. */
    fun togglePlayPause() {
        val mediaController = controller ?: return
        if (mediaController.playWhenReady) mediaController.pause() else mediaController.play()
    }

    /** Seeks to the previous item through Media3. */
    fun previous() {
        controller?.seekToPrevious()
    }

    /** Seeks to the next item through Media3. */
    fun next() {
        controller?.seekToNext()
    }

    /** Seeks to a position in the current media item. */
    fun seekTo(positionMillis: Long) {
        val mediaController = controller ?: return
        val duration = mediaController.duration.takeIf { it > 0L }
        val target = if (duration == null) {
            positionMillis.coerceAtLeast(0L)
        } else {
            positionMillis.coerceIn(0L, duration)
        }
        mediaController.seekTo(target)
        mutablePositionMillis.value = target
    }

    /** Enables or disables Media3 shuffle mode. */
    fun setShuffleEnabled(enabled: Boolean) {
        controller?.setShuffleModeEnabled(enabled)
    }

    /** Advances Media3 through the off, all, one repeat cycle. */
    fun cycleRepeatMode() {
        val mediaController = controller ?: return
        val nextMode = PlaybackRepeatMode
            .fromMedia3RepeatMode(mediaController.repeatMode)
            .next()
        mediaController.setRepeatMode(nextMode.toMedia3RepeatMode())
    }

    /** Sets or clears the service-owned sleep timer. */
    fun setSleepTimer(mode: SleepTimerMode, minutes: Int? = null) {
        if (mode == SleepTimerMode.COUNTDOWN && (minutes == null || minutes <= 0)) {
            emitError(
                getApplication<Application>().getString(
                    R.string.playback_error,
                    getApplication<Application>().getString(R.string.sleep_timer_invalid_minutes),
                ),
            )
            return
        }

        viewModelScope.launch {
            try {
                val mediaController = awaitController()
                val args = Bundle().apply {
                    putInt(
                        PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE,
                        mode.ordinal,
                    )
                    putInt(
                        PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MINUTES,
                        minutes ?: 0,
                    )
                }
                mediaController.sendCustomCommand(
                    PlaybackSessionCommands.SET_SLEEP_TIMER,
                    args,
                )
            } catch (error: Exception) {
                emitPlaybackError(error)
            }
        }
    }

    /** Plays the item at a queue position. */
    fun playQueueIndex(index: Int) {
        val occurrenceId = mutableState.value.queue.getOrNull(index)?.occurrenceId ?: return
        playQueueOccurrence(occurrenceId)
    }

    /** Plays the item identified by its stable [occurrenceId]. */
    fun playQueueOccurrence(occurrenceId: String) {
        val args = ownerBundle() ?: return
        args.putString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID, occurrenceId)
        val optimistic = mutableState.value.queue.map { entry ->
            entry.copy(
                isCurrent = entry.occurrenceId == occurrenceId,
                suggested = if (entry.occurrenceId == occurrenceId) false else entry.suggested,
            )
        }
        val selectedTrack = optimistic.firstOrNull { it.isCurrent }?.track
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_PLAY,
            args = args,
            optimisticQueue = optimistic,
            optimisticTrack = selectedTrack,
        )
    }

    /** Removes one upcoming item from the queue. */
    fun removeQueueIndex(index: Int) {
        val occurrenceId = mutableState.value.queue.getOrNull(index)?.occurrenceId ?: return
        removeQueueOccurrence(occurrenceId)
    }

    /** Removes one upcoming item from the queue by its stable id with instant UI feedback. */
    fun removeQueueOccurrence(occurrenceId: String): RemovedQueueItem? {
        val args = ownerBundle() ?: return null
        args.putString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID, occurrenceId)
        val current = mutableState.value.queue
        val index = current.indexOfFirst { it.occurrenceId == occurrenceId }
        val currentIndex = current.indexOfFirst { it.isCurrent }
        if (!QueueOrder.canRemove(index, currentIndex)) return null
        val removedEntry = current[index]
        val optimistic = current.toMutableList().apply { removeAt(index) }
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_REMOVE,
            args = args,
            optimisticQueue = optimistic,
        )
        return RemovedQueueItem(
            occurrenceId = removedEntry.occurrenceId,
            track = removedEntry.track,
            index = index,
            suggested = removedEntry.suggested,
        )
    }

    /** Restores a previously removed queue row back to its original position (for Undo). */
    fun restoreRemovedQueueItem(removed: RemovedQueueItem) {
        val args = ownerBundle() ?: return
        args.putString(
            PlaybackSessionCommands.EXTRA_QUEUE_TRACK,
            PlaybackQueueCodec.encodeTrack(removed.track),
        )
        args.putString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID, removed.occurrenceId)
        args.putInt(PlaybackSessionCommands.EXTRA_QUEUE_INSERT_INDEX, removed.index)
        args.putBoolean(PlaybackSessionCommands.EXTRA_QUEUE_SUGGESTED, removed.suggested)
        val current = mutableState.value.queue
        val entry = PlaybackQueueEntry(
            occurrenceId = removed.occurrenceId,
            track = removed.track,
            suggested = removed.suggested,
        )
        val optimistic = current.toMutableList().apply {
            add(removed.index.coerceIn(0, size), entry)
        }
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_RESTORE_ITEM,
            args = args,
            optimisticQueue = optimistic,
        )
    }

    /** Moves one upcoming item up or down in the visible queue. */
    fun moveQueueItem(index: Int, direction: QueueMoveDirection) {
        val occurrenceId = mutableState.value.queue.getOrNull(index)?.occurrenceId ?: return
        moveQueueOccurrence(occurrenceId, direction)
    }

    /** Moves one upcoming item up or down by its stable [occurrenceId]. */
    fun moveQueueOccurrence(occurrenceId: String, direction: QueueMoveDirection) {
        val args = ownerBundle() ?: return
        args.putString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID, occurrenceId)
        args.putInt(PlaybackSessionCommands.EXTRA_QUEUE_DIRECTION, direction.ordinal)
        val current = mutableState.value.queue
        val index = current.indexOfFirst { it.occurrenceId == occurrenceId }
        val currentIndex = current.indexOfFirst { it.isCurrent }
        val destination = QueueOrder.destination(
            index = index,
            direction = direction,
            itemCount = current.size,
            currentIndex = currentIndex,
        )
        val optimistic = if (destination != null) {
            applyOptimisticMove(current, index, destination, currentIndex)
        } else {
            current
        }
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_MOVE,
            args = args,
            optimisticQueue = optimistic,
        )
    }

    /** Moves one upcoming item directly to [destination] in a single atomic command. */
    fun moveQueueOccurrenceTo(occurrenceId: String, destination: Int) {
        val current = mutableState.value.queue
        val index = current.indexOfFirst { it.occurrenceId == occurrenceId }
        val currentIndex = current.indexOfFirst { it.isCurrent }
        val target = QueueOrder.clampUpcomingDestination(
            index = index,
            destination = destination,
            itemCount = current.size,
            currentIndex = currentIndex,
        ) ?: return
        if (target == index) return
        val args = ownerBundle() ?: return
        args.putString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID, occurrenceId)
        args.putInt(PlaybackSessionCommands.EXTRA_QUEUE_DESTINATION, target)
        val optimistic = applyOptimisticMove(current, index, target, currentIndex)
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_MOVE,
            args = args,
            optimisticQueue = optimistic,
        )
    }

    /** Clears every upcoming item while preserving the current item. */
    fun clearQueue() {
        val args = ownerBundle() ?: return
        val current = mutableState.value.queue
        val currentIndex = current.indexOfFirst { it.isCurrent }
        val optimistic = if (currentIndex >= 0) current.take(currentIndex + 1) else emptyList()
        runOptimisticQueueCommand(
            command = PlaybackSessionCommands.QUEUE_CLEAR,
            args = args,
            optimisticQueue = optimistic,
        )
    }

    /** Triggers an immediate queue snapshot sync (e.g. when opening the queue sheet). */
    fun syncQueueNow() {
        viewModelScope.launch { syncQueueSnapshot() }
    }

    private fun applyOptimisticMove(
        current: List<PlaybackQueueEntry>,
        fromIndex: Int,
        toIndex: Int,
        currentIndex: Int,
    ): List<PlaybackQueueEntry> {
        val next = current.toMutableList()
        val moved = next.removeAt(fromIndex)
        val start = if (currentIndex < 0) 0 else currentIndex + 1
        val firstSuggestedAfterRemoval = (start until next.size).firstOrNull { index ->
            next[index].suggested
        } ?: next.size
        val promoted = if (moved.suggested && toIndex < firstSuggestedAfterRemoval) {
            moved.copy(suggested = false)
        } else {
            moved
        }
        next.add(toIndex, promoted)
        return next
    }

    private fun addToQueue(track: Track, placement: QueuePlacement) {
        if (track.id.isNullOrBlank()) {
            emitMissingId()
            return
        }

        viewModelScope.launch {
            resolvingCount += 1
            mutableState.update { it.copy(resolving = true, error = null) }
            try {
                val source = resolveSource(track)
                requireCurrentScope(source)
                val result = sendQueueCommand(
                    PlaybackSessionCommands.QUEUE_INSERT,
                    queueItemArgs(track, source, placement),
                )
                requireQueueSuccess(result)
                mutableEvents.emit(
                    getApplication<Application>().getString(
                        when (placement) {
                            QueuePlacement.APPEND -> R.string.playback_queue_added
                            QueuePlacement.NEXT -> R.string.playback_play_next_added
                            QueuePlacement.LAST -> R.string.playback_play_last_added
                        },
                        track.name,
                    ),
                )
            } catch (error: Exception) {
                emitPlaybackError(error)
            } finally {
                resolvingCount = (resolvingCount - 1).coerceAtLeast(0)
                mutableState.update { it.copy(resolving = resolvingCount > 0) }
                refreshState()
            }
        }
    }

    private fun queueItemArgs(
        track: Track,
        source: StreamSource,
        placement: QueuePlacement? = null,
        positionMillis: Long? = null,
    ): Bundle = Bundle().apply {
        putString(
            PlaybackSessionCommands.EXTRA_QUEUE_TRACK,
            PlaybackQueueCodec.encodeTrack(track),
        )
        putString(
            PlaybackSessionCommands.EXTRA_QUEUE_SOURCE,
            PlaybackQueueCodec.encodeSource(source),
        )
        putString(
            PlaybackSessionCommands.EXTRA_QUEUE_OWNER,
            PlaybackQueueCodec.encodeOwner(requireCurrentOwner()),
        )
        placement?.let {
            putInt(PlaybackSessionCommands.EXTRA_QUEUE_PLACEMENT, it.ordinal)
        }
        positionMillis?.let {
            putLong(PlaybackSessionCommands.EXTRA_QUEUE_POSITION, it.coerceAtLeast(0L))
        }
    }

    private fun runOptimisticQueueCommand(
        command: androidx.media3.session.SessionCommand,
        args: Bundle,
        optimisticQueue: List<PlaybackQueueEntry>,
        optimisticTrack: Track? = null,
    ) {
        pendingOptimisticOps += 1
        mutableState.update {
            it.copy(
                error = null,
                queue = optimisticQueue,
                currentTrack = optimisticTrack ?: it.currentTrack,
            )
        }
        viewModelScope.launch {
            try {
                val result = sendQueueCommand(command, args)
                requireQueueSuccess(result)
            } catch (error: Exception) {
                emitPlaybackError(error)
                // Re-sync on failure so the UI returns immediately to the authoritative queue.
                syncQueueSnapshot()
            } finally {
                pendingOptimisticOps = (pendingOptimisticOps - 1).coerceAtLeast(0)
                if (pendingOptimisticOps == 0) {
                    refreshState()
                }
            }
        }
    }

    private suspend fun sendQueueCommand(
        command: androidx.media3.session.SessionCommand,
        args: Bundle,
    ): SessionResult {
        if (
            command.customAction != PlaybackSessionCommands.ACTION_QUEUE_SNAPSHOT &&
            !args.containsKey(PlaybackSessionCommands.EXTRA_QUEUE_OPERATION_ID)
        ) {
            args.putString(
                PlaybackSessionCommands.EXTRA_QUEUE_OPERATION_ID,
                UUID.randomUUID().toString(),
            )
        }
        var failure: Exception? = null
        repeat(3) { attempt ->
            var mediaController: MediaController? = null
            try {
                mediaController = awaitController()
                val future = mediaController.sendCustomCommand(command, args)
                return withContext(Dispatchers.IO) {
                    future.get(10L, TimeUnit.SECONDS)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val cause = (error as? ExecutionException)?.cause
                failure = if (cause is Exception) cause else error
                val controllerLost = cause is DeadObjectException ||
                    error is DeadObjectException ||
                    mediaController?.isConnected == false
                if (controllerLost) {
                    mediaController?.let(::invalidateController)
                }
                if (attempt < 2) {
                    delay(200L)
                }
            }
        }
        throw failure ?: IllegalStateException("The playback controller is unavailable")
    }

    private fun requireQueueSuccess(result: SessionResult) {
        if (result.resultCode != SessionResult.RESULT_SUCCESS) {
            throw IllegalStateException(
                "The playback queue command failed with code ${result.resultCode}",
            )
        }
        result.extras
            ?.getString(PlaybackSessionCommands.EXTRA_QUEUE_SNAPSHOT)
            ?.let(PlaybackQueueCodec::decodeSnapshot)
            ?.let { snapshot -> acceptQueueSnapshot(snapshot) }
    }

    private suspend fun awaitController(): MediaController = try {
        withTimeout(CONTROLLER_CONNECT_TIMEOUT_MILLIS) {
            connectedController.filterNotNull().first()
        }
    } catch (timeout: TimeoutCancellationException) {
        throw IllegalStateException("The playback controller is unavailable", timeout)
    }

    private fun invalidateController(mediaController: MediaController) {
        if (controller !== mediaController) return
        controller = null
        connectedController.value = null
        mediaController.removeListener(playerListener)
        runCatching { mediaController.release() }
        mutableState.update { it.withDisconnectedController() }
        scheduleReconnect()
    }

    private fun connectController() {
        val attempt = ++connectionAttempt
        val token = SessionToken(
            getApplication<Application>(),
            ComponentName(getApplication(), SonoraPlaybackService::class.java),
        )
        val future = MediaController.Builder(getApplication(), token)
            .setListener(controllerListener)
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    if (attempt != connectionAttempt || controller != null) {
                        mediaController.release()
                    } else {
                        controller = mediaController
                        connectedController.value = mediaController
                        mediaController.addListener(playerListener)
                        mutableState.update { it.copy(connected = true, error = null) }
                        refreshState()
                        viewModelScope.launch { syncQueueSnapshot() }
                    }
                } catch (error: Exception) {
                    if (attempt == connectionAttempt) {
                        val cause = (error as? ExecutionException)?.cause ?: error
                        mutableState.update {
                            it.withDisconnectedController().copy(error = cause.message)
                        }
                        scheduleReconnect()
                    }
                }
            },
            ContextCompat.getMainExecutor(getApplication()),
        )
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            delay(750L)
            if (controller == null) {
                connectController()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (player.playerError == null && player.playbackState == Player.STATE_READY) {
                errorReportJob?.cancel()
                errorReportJob = null
            }
            refreshState()
        }

        override fun onPlayerError(error: PlaybackException) {
            errorReportJob?.cancel()
            val detail = formatPlaybackErrorDetail(error)
            if (isRetriableStreamError(error)) {
                // Give SonoraPlaybackService a moment to refresh an expired/403 YouTube URL
                // silently before flashing an error banner to the listener.
                errorReportJob = viewModelScope.launch {
                    delay(ERROR_RETRY_GRACE_MS)
                    val active = controller
                    if (active?.playerError != null) {
                        emitError(
                            getApplication<Application>().getString(
                                R.string.playback_error,
                                detail,
                            ),
                        )
                    }
                }
            } else {
                emitError(
                    getApplication<Application>().getString(
                        R.string.playback_error,
                        detail,
                    ),
                )
            }
            refreshState()
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            refreshState()
        }

        override fun onDisconnected(controller: MediaController) {
            if (this@PlaybackViewModel.controller !== controller) return
            this@PlaybackViewModel.controller = null
            connectedController.value = null
            controller.removeListener(playerListener)
            runCatching { controller.release() }
            mutableState.update { it.withDisconnectedController() }
            scheduleReconnect()
        }
    }

    init {
        connectController()
        viewModelScope.launch {
            coreClient.session
                .distinctUntilChangedBy { session -> session?.sessionEpoch }
                .collect { session ->
                    queueSnapshots.clear()
                    aiFilter.forget()
                    marksAiMusic = session?.providerCapabilities?.any { capability ->
                        capability.key == "ai_marks"
                    } == true
                    mutableState.update {
                        it.copy(
                            currentTrack = null,
                            queue = emptyList(),
                            queueContextLabel = null,
                            positionMillis = 0L,
                            durationMillis = 0L,
                            playing = false,
                            hasPrevious = false,
                            hasNext = false,
                            streamCodec = "",
                            streamBitrate = 0,
                            skipRanges = emptyList(),
                        )
                    }
                    if (session != null) {
                        restoreSavedQueue(session)
                        syncQueueSnapshot()
                    }
                }
        }
        viewModelScope.launch {
            var tick = 0
            while (isActive) {
                delay(500L)
                val active = controller
                if (active == null) continue
                val isPlaying = active.playWhenReady &&
                    active.playbackState != Player.STATE_IDLE &&
                    active.playbackState != Player.STATE_ENDED
                if (isPlaying) {
                    refreshState()
                    // Queue mutations already return the latest snapshot; poll only while playing
                    // as a safety net instead of serializing the entire queue over Binder while idle.
                    tick += 1
                    if (tick >= 10) {
                        tick = 0
                        syncQueueSnapshot()
                        applyAiFilter()
                    }
                }
            }
        }
    }

    /**
     * Puts back the queue that was kept across restarts.
     *
     * The queue belongs to the provider session that made it, so a queue of another account is
     * left alone. The sources are asked for again, since a source holds a signed address that
     * expires.
     */
    private suspend fun restoreSavedQueue(session: SessionSnapshot) {
        if (restored) return
        restored = true
        val saved = withContext(Dispatchers.IO) { persistence.read() } ?: return
        if (saved.scope != session.scope) return
        if (saved.entries.isEmpty()) return

        val owner = PlaybackQueueOwner(session.scope, session.sessionEpoch)
        val items = saved.entries.mapNotNull { entry ->
            val trackId = entry.track.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PlaybackRestoreItem(
                occurrenceId = entry.occurrenceId,
                track = entry.track,
                source = PlaybackQueueCodec.sourcePayload(
                    LazyStreamSource.placeholder(owner, trackId),
                ),
                suggested = entry.suggested,
            )
        }
        if (items.isEmpty()) return

        val args = ownerBundle() ?: return
        args.putString(
            PlaybackSessionCommands.EXTRA_QUEUE_RESTORED,
            PlaybackQueueCodec.encodeRestoredQueue(
                PlaybackRestoredQueue(
                    currentOccurrenceId = saved.currentOccurrenceId,
                    positionMillis = saved.positionMillis,
                    items = items,
                    contextLabel = saved.contextLabel,
                ),
            ),
        )
        try {
            val result = sendQueueCommand(PlaybackSessionCommands.QUEUE_RESTORE, args)
            requireQueueSuccess(result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A queue that cannot be brought back leaves the app with an empty one.
        }
    }

    private suspend fun resolveSource(track: Track): StreamSource {
        val id = requireNotNull(track.id) {
            getApplication<Application>().getString(R.string.playback_missing_id)
        }
        // A song the listener downloaded plays from the file on the device, so it plays
        // with no network at all.
        downloadedSource(track)?.let { source -> return source }
        val isYouTube = coreClient.withCurrentSession {
            it?.scope?.provider == "youtube"
        }
        if (isYouTube) {
            PoTokenHelper.start(getApplication())
        }
        return try {
            val source = coreClient.streamSource(id, streamQuality())
            // A provider that renews its session while it plays has a new credential, which the
            // app keeps so the next start finds it.
            keepAccountCredential()
            source
        } finally {
            if (isYouTube) {
                PoTokenHelper.stop()
            }
        }
    }

    /**
     * The source of a song the listener downloaded, when the account in use has it.
     *
     * The file is read from the app's own directory, so the song is found without asking the
     * provider and without a network.
     */
    private suspend fun downloadedSource(track: Track): StreamSource? {
        val id = track.id ?: return null
        val session = coreClient.withCurrentSession { it } ?: return null
        val entry = app.downloadStore.find(session.scope.key, id) ?: return null
        val file = app.downloadStore.fileFor(entry) ?: return null
        return StreamSource(
            scope = session.scope,
            sessionEpoch = session.sessionEpoch,
            sourceId = "download:${entry.scope}:${entry.trackId}",
            trackId = id,
            kind = StreamSourceKind.LOCAL,
            url = Uri.fromFile(file).toString(),
            mimeType = entry.mimeType,
            durationMs = entry.durationMs,
            loudness = entry.loudness,
        )
    }

    /**
     * Keeps the credential of the provider that is playing, when it renewed one.
     *
     * The credential is kept encrypted by the app, so the native runtime hands the renewed one
     * back and the app writes it.
     */
    private suspend fun keepAccountCredential() {
        val provider = coreClient.withCurrentSession { it?.scope?.provider } ?: return
        runCatching { coreClient.keepAccountCredential(provider) }
    }

    /**
     * The stream level the listener chose.
     *
     * The best level is asked for when they have not chosen one, since a service plays its own
     * best stream when nothing is asked of it.
     */
    private fun streamQuality(): StreamQuality =
        app.appSettings.state.value.streamQuality ?: StreamQuality.HI_RES

    /** Resolves the playable source of every song in one stretch of a radio station. */
    private suspend fun resolveStationEntries(
        tracks: List<Track>,
    ): List<Pair<Track, StreamSource>> {
        PoTokenHelper.start(getApplication())
        try {
            return tracks.take(MAX_STATION_TRACKS).mapNotNull { track ->
                val id = track.id ?: return@mapNotNull null
                val source = runCatching {
                    val resolved = coreClient.streamSource(id, streamQuality())
                    requireCurrentScope(resolved)
                    resolved
                }.getOrNull() ?: return@mapNotNull null
                track to source
            }
        } finally {
            PoTokenHelper.stop()
        }
    }

    private fun requireCurrentScope(source: StreamSource) {
        val session = coreClient.withCurrentSession { it }
            ?: throw IllegalStateException("The provider session is not ready")
        require(source.scope == session.scope && source.sessionEpoch == session.sessionEpoch) {
            "The provider session changed before the track could be queued"
        }
    }

    /** Returns the provider session that currently owns the playback queue. */
    private fun currentOwner(): PlaybackQueueOwner? =
        coreClient.withCurrentSession { session ->
            session?.let { active -> PlaybackQueueOwner(active.scope, active.sessionEpoch) }
        }

    /** Returns the provider session that currently owns the playback queue. */
    private fun requireCurrentOwner(): PlaybackQueueOwner =
        currentOwner() ?: throw IllegalStateException("The provider session is not ready")

    /** Builds queue-command arguments owned by the current provider session. */
    private fun ownerBundle(): Bundle? {
        val owner = currentOwner() ?: return null
        return Bundle().apply {
            putString(
                PlaybackSessionCommands.EXTRA_QUEUE_OWNER,
                PlaybackQueueCodec.encodeOwner(owner),
            )
        }
    }

    /** Accepts a service snapshot only when it belongs to the current provider session. */
    private fun acceptQueueSnapshot(snapshot: PlaybackQueueSnapshot): Boolean =
        queueSnapshots.accept(snapshot, currentOwner())

    /** Reads the service-owned queue without exposing it through public Media3 extras. */
    private suspend fun syncQueueSnapshot() {
        if (syncInFlight) {
            syncRequestedWhileInFlight = true
            return
        }
        syncInFlight = true
        try {
            do {
                syncRequestedWhileInFlight = false
                val result = sendQueueCommand(
                    PlaybackSessionCommands.QUEUE_SNAPSHOT,
                    Bundle.EMPTY,
                )
                requireQueueSuccess(result)
                if (pendingOptimisticOps == 0) {
                    refreshState()
                }
            } while (syncRequestedWhileInFlight)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A disconnected controller is restored by the controller listener.
        } finally {
            syncInFlight = false
        }
    }

    /**
     * Takes the songs the provider marks as made by AI out of what is still to come.
     *
     * The provider is asked only about the songs it has not answered for. A provider that
     * cannot answer leaves the queue as it is, since a failed ask is no reason to stop the
     * music, and it is asked again once the queue has moved on.
     */
    private suspend fun applyAiFilter() {
        if (aiFilterAsking) return
        if (!app.appSettings.state.value.skipAiMusic) return
        if (!marksAiMusic) return
        val snapshot = queueSnapshots.current
        val asked = aiFilter.pending(snapshot)
        if (asked.isEmpty()) return
        aiFilterAsking = true
        try {
            val marked = coreClient.aiMarkedTracks(asked.map { entry -> entry.track })
            for (entry in aiFilter.judge(asked, marked)) {
                removeQueueOccurrence(entry.occurrenceId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            aiFilter.markFailed(snapshot)
        } finally {
            aiFilterAsking = false
        }
    }

    private fun refreshState() {
        val mediaController = controller
        if (mediaController == null) {
            mutableState.update { it.withDisconnectedController() }
            return
        }

        val snapshot = queueSnapshots.current
        val current = snapshot.entries.firstOrNull { entry ->
            entry.occurrenceId == snapshot.currentOccurrenceId
        }
        if (
            snapshot.generation != lastMappedGeneration ||
            snapshot.revision != lastMappedRevision ||
            snapshot.currentOccurrenceId != lastMappedOccurrenceId
        ) {
            mappedCurrentTrack = current?.track?.withPublicCover()
            mappedQueue = snapshot.entries.map { entry -> entry.withPublicCover() }
            lastMappedGeneration = snapshot.generation
            lastMappedRevision = snapshot.revision
            lastMappedOccurrenceId = snapshot.currentOccurrenceId
        }
        val duration = mediaController.duration
            .takeIf { it > 0L }
            ?: current?.track?.durationMillis
            ?: 0L
        val extras = mediaController.sessionExtras
        val serviceGeneration = extras.getLong(PlaybackSessionCommands.EXTRA_QUEUE_GENERATION, -1L)
        val serviceRevision = extras.getLong(PlaybackSessionCommands.EXTRA_QUEUE_REVISION, -1L)
        if (serviceGeneration >= 0L &&
            serviceRevision >= 0L &&
            (serviceGeneration != snapshot.generation || serviceRevision != snapshot.revision)
        ) {
            syncQueueNow()
        }
        val position = mediaController.currentPosition.coerceAtLeast(0L)
        mutablePositionMillis.value = position
        val useOptimistic = pendingOptimisticOps > 0
        mutableState.update {
            it.copy(
                connected = true,
                playing = mediaController.playWhenReady &&
                    mediaController.playbackState != Player.STATE_IDLE &&
                    mediaController.playbackState != Player.STATE_ENDED,
                currentTrack = if (useOptimistic) it.currentTrack else mappedCurrentTrack,
                queue = if (useOptimistic) it.queue else mappedQueue,
                queueContextLabel = if (useOptimistic) it.queueContextLabel else snapshot.contextLabel,
                streamCodec = current?.codec.orEmpty(),
                streamBitrate = current?.bitrate ?: 0,
                durationMillis = duration,
                shuffleEnabled = mediaController.shuffleModeEnabled,
                repeatMode = PlaybackRepeatMode.fromMedia3RepeatMode(mediaController.repeatMode),
                sleepTimer = readSleepTimer(extras),
                skipRanges = readSkipRanges(extras),
                hasPrevious = mediaController.hasPreviousMediaItem(),
                hasNext = mediaController.hasNextMediaItem(),
            )
        }
    }

    private fun readSleepTimer(extras: Bundle?): SleepTimerState {
        if (extras == null) return SleepTimerState()
        val mode = SleepTimerMode.entries.getOrNull(
            extras.getInt(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE, -1),
        ) ?: SleepTimerMode.OFF
        val minutes = extras
            .getInt(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MINUTES, 0)
            .takeIf { it > 0 }
        return SleepTimerState(
            mode = mode,
            durationMinutes = minutes,
            remainingMillis = extras.getLong(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_REMAINING, 0L),
        )
    }

    /** Reads the sections of the current song that are not music from the session extras. */
    private fun readSkipRanges(extras: Bundle?): List<SkipSegment> {
        val encoded = extras?.getString(PlaybackSessionCommands.EXTRA_SKIP_RANGES).orEmpty()
        if (encoded.isEmpty()) {
            lastSkipRangesEncoded = ""
            lastSkipRangesDecoded = emptyList()
            return emptyList()
        }
        if (encoded == lastSkipRangesEncoded) {
            return lastSkipRangesDecoded
        }
        val decoded = runCatching {
            CoreJson.json.decodeFromString(ListSerializer(SkipSegment.serializer()), encoded)
        }.getOrDefault(emptyList())
        lastSkipRangesEncoded = encoded
        lastSkipRangesDecoded = decoded
        return decoded
    }

    private fun emitMissingId() {
        emitError(
            getApplication<Application>().getString(
                R.string.playback_error,
                getApplication<Application>().getString(R.string.playback_missing_id),
            ),
        )
    }

    private fun emitPlaybackError(error: Exception) {
        emitError(
            getApplication<Application>().getString(
                R.string.playback_error,
                error.message ?: error::class.java.simpleName,
            ),
        )
    }

    private fun emitError(message: String) {
        mutableState.update { it.copy(error = message) }
        mutableEvents.tryEmit(message)
    }

    override fun onCleared() {
        connectionAttempt += 1
        reconnectJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        connectedController.value = null
        controllerFuture = null
        super.onCleared()
    }

    /**
     * The song as the app shows it, with the public cover the listener chose for it.
     *
     * The cover a provider names for a song of the listener's own files, or one from a
     * server that needs an account, is one nobody else can fetch, so the listener can
     * choose one that is public instead.
     */
    private companion object {
        const val ERROR_RETRY_GRACE_MS = 4_500L
    }

    private fun Track.withPublicCover(): Track {
        val chosen = coverStore.coverOf(id) ?: return this
        return copy(cover = chosen)
    }

    /** The queue row as the app shows it, with the public cover the listener chose. */
    private fun PlaybackQueueEntry.withPublicCover(): PlaybackQueueEntry =
        copy(track = track.withPublicCover())
}
