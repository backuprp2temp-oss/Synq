package org.sonora.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.sonora.app.MainActivity
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.CoreJson
import org.sonora.app.core.model.RadioContinuation
import org.sonora.app.core.model.RadioRequest
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asPlayedTrackRequest

/** How often the queue is written while a song plays. */
private const val QUEUE_SAVE_INTERVAL = 15_000L

/** How often the position is checked against the sections that are not music. */
private const val SKIP_CHECK_INTERVAL = 250L

/** How often the position is told to the scrobbling services while a song plays. */
private const val SCROBBLE_BEAT_MILLIS = 10_000L

/**
 * How long the player waits for the next bytes of a stream before it calls the connection lost.
 *
 * An internet radio station sends its audio as it plays it, so a station that is quiet for a
 * while is not a broken connection but a station with nothing to say.
 */
private const val READ_TIMEOUT_MS = 30_000

/** Maximum automatic stream-URL refresh attempts after a retriable HTTP error (e.g. 403/410). */
private const val MAX_STREAM_RETRIES = 2

/** Whether [error] represents a transient or stale-URL HTTP error worth refreshing once. */
internal fun isRetriableStreamError(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
        val code = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        return code == null || code == 403 || code == 404 || code == 410 || code == 416 ||
            code == 429 || code in 500..599
    }
    return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
}

/** Human-readable error detail including the HTTP status code when available. */
internal fun formatPlaybackErrorDetail(error: PlaybackException): String {
    val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
    return when {
        httpCode == 403 -> "HTTP 403 (stream refused)"
        httpCode != null -> "HTTP $httpCode"
        else -> error.errorCodeName
    }
}

/** Hosts the foreground Media3 player and its lock-screen media session. */
@UnstableApi
class SonoraPlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var sourceRegistry: NativeSourceRegistry? = null
    private var queueWriter: PlaybackQueueWriter? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepTimer = SleepTimerController { SystemClock.elapsedRealtime() }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val completedOperations = PlaybackOperationLedger()

    /**
     * The listens the native core counts.
     *
     * The core holds the rules of a listen, so the player only says what happened: a song
     * began, it moved, or it ended.
     */
    private val scrobbleReporter = ScrobbleReporter(
        send = { event -> coreClient.scrobbleEvent(event) },
        onError = { _, error ->
            Log.w("playback", "The listens could not be told to the core", error)
        },
    )

    /**
     * The gain the sound plays at.
     *
     * The listener can ask for every song to play at the same loudness, and the core says what
     * gain the song in hand needs.
     */
    private val gainProcessor = GainAudioProcessor()

    /**
     * The sections of the song that are not music, such as a sponsor read.
     *
     * The sections come from the provider, so a provider that marks none plays as it is.
     */
    private val skipSegments = SkipSegmentController(
        scope = serviceScope,
        lookup = { track -> coreClient.skipSegments(track.id.orEmpty()) },
        onRead = { publishSessionState() },
    )
    private var station: PlaybackStation? = null
    private var stationLookahead = 0
    private var toppingUp = false
    private var autoplayJob: Job? = null
    private var autoplayGeneration = 0L
    private var autoplaySeededTrackId: String? = null
    private var autoplayContinuation: RadioContinuation? = null
    private var autoplayDry = 0
    private var autoplayLookahead = AUTOPLAY_LOOKAHEAD
    private var autoplaySuppressedForTrackId: String? = null
    private val autoplayExhaustedSeeds = mutableSetOf<String>()
    /** The song the listening history already holds, so it is not recorded twice. */
    private var lastRecordedTrackId: String? = null
    private var streamRetryJob: Job? = null
    private var streamRetryOccurrenceId: String? = null
    private var streamRetryCount = 0
    private var prefetchJob: Job? = null
    private val lazyResolveLocks = ConcurrentHashMap<String, Any>()

    /** The queue kept across restarts, below the app's private directory. */
    private val persistence by lazy {
        PlaybackQueuePersistence(File(filesDir, PLAYBACK_QUEUE_FILE))
    }
    private val coreClient
        get() = (application as SonoraApplication).coreClient

    /** The songs the listener played, kept on the device. */
    private val playbackCache
        get() = (application as SonoraApplication).playbackCache

    /** The app's own settings, such as the loudness the listener asks for. */
    private val appSettings
        get() = (application as SonoraApplication).appSettings

    /**
     * The stream level the listener chose.
     *
     * The best level is asked for when they have not chosen one, since a service plays its own
     * best stream when nothing is asked of it.
     */
    private fun streamQuality(): StreamQuality =
        (application as SonoraApplication).appSettings.state.value.streamQuality
            ?: StreamQuality.HI_RES

    override fun onCreate() {
        super.onCreate()

        val registry = NativeSourceRegistry()
        sourceRegistry = registry
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            // An internet radio station sends its audio as it plays it, so a station that is
            // quiet for a while is not a broken connection but a station with nothing to say.
            .setReadTimeoutMs(READ_TIMEOUT_MS)
        // The reader of a source is chosen once its handle is resolved, so a body that arrives
        // encrypted is opened through the adapter that decrypts it.
        val dataFactory = NativeDataSourceFactory(
            context = this,
            registry = registry,
            httpFactory = httpFactory,
            cache = playbackCache,
            lazyResolver = ::resolveLazySource,
        )

        val exoPlayer = ExoPlayer.Builder(this)
            // The sound path carries the gain, so the loudness of a song can be changed.
            .setRenderersFactory(SonoraRenderersFactory(this, gainProcessor))
            // The default factory reads a media playlist as one when the item says so, and the
            // HLS module is on the classpath.
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataFactory))
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        // Keep consecutive tracks transitioning seamlessly without pausing between items.
        exoPlayer.pauseAtEndOfMediaItems = false
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true,
        )
        queueWriter = PlaybackQueueWriter(
            timeline = Media3PlaybackTimeline(exoPlayer, registry),
            store = PlaybackQueueStore(),
            sourceRegistry = registry,
        )
        exoPlayer.addListener(playerListener)
        player = exoPlayer

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(openApp)
            .setCallback(sessionCallback)
            .build()
        updateMediaButtonPreferences()
        publishSessionState()
        serviceScope.launch {
            coreClient.session.collect { session ->
                val owner = session?.let { active ->
                    PlaybackQueueOwner(active.scope, active.sessionEpoch)
                } ?: return@collect
                coreClient.withCurrentSession { session ->
                    val currentOwner = session?.let { active ->
                        PlaybackQueueOwner(active.scope, active.sessionEpoch)
                    }
                    if (currentOwner == owner) resetQueueFor(owner, failOnError = false)
                }
            }
        }
        serviceScope.launch {
            // The loudness the listener asks for reaches the song that is playing at once.
            appSettings.state
                .map { settings -> settings.normalise }
                .distinctUntilChanged()
                .collect { applyLoudnessGain() }
        }
        serviceScope.launch {
            // Turning autoplay off drops pending suggestions right away; turning it on fills
            // similar tracks for the song currently playing.
            appSettings.state
                .map { settings -> settings.autoplay }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) {
                        autoplaySuppressedForTrackId = null
                        autoplayExhaustedSeeds.clear()
                        maybeTopUpAutoplay()
                    } else {
                        clearAutoplaySuggestions()
                    }
                }
        }
        // The listens are handed to the core in the order the player made them, so a song that
        // ends and the song that follows it never arrive out of order.
        serviceScope.launch {
            scrobbleReporter.run()
        }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("sonora_playback")
                .setChannelName(R.string.playback_channel_name)
                .build(),
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        streamRetryJob?.cancel()
        prefetchJob?.cancel()
        handler.removeCallbacks(timerTicker)
        handler.removeCallbacks(queueTicker)
        handler.removeCallbacks(scrobbleTicker)
        persistQueue(onAppScope = true)
        // The song in hand ends here, so the core knows how long it really played. The core
        // lives in the app, which outlives the service, so the last event goes out on its own.
        scrobbleReporter.end(skipped = false)
        serviceScope.cancel()
        (application as SonoraApplication).applicationScope.launch {
            scrobbleReporter.flush()
        }
        mediaSession?.release()
        mediaSession = null
        player?.removeListener(playerListener)
        player?.release()
        player = null
        queueWriter = null
        sourceRegistry = null
        super.onDestroy()
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = SessionCommands.Builder()
                .addSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.commands,
                )
                .apply {
                    PlaybackSessionCommands.public().forEach { add(it) }
                    if (controller.packageName == packageName) {
                        PlaybackSessionCommands.queue().forEach { add(it) }
                    }
                }
                .build()
            val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                .buildUpon()
                .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                .remove(Player.COMMAND_SET_MEDIA_ITEM)
                .build()
            return MediaSession.ConnectionResult.accept(commands, playerCommands)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            command: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val queueCommand = PlaybackSessionCommands.queue().any {
                it.customAction == command.customAction
            }
            if (queueCommand && controller.packageName != packageName) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return when (command.customAction) {
                PlaybackSessionCommands.ACTION_SET_SLEEP_TIMER -> {
                    setSleepTimer(args)
                }
                PlaybackSessionCommands.ACTION_TOGGLE_SHUFFLE -> {
                    player?.shuffleModeEnabled = !(player?.shuffleModeEnabled ?: false)
                    updateMediaButtonPreferences()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                PlaybackSessionCommands.ACTION_CYCLE_REPEAT -> {
                    val nextMode = PlaybackRepeatMode
                        .fromMedia3RepeatMode(player?.repeatMode ?: Player.REPEAT_MODE_OFF)
                        .next()
                    player?.repeatMode = nextMode.toMedia3RepeatMode()
                    updateMediaButtonPreferences()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                PlaybackSessionCommands.ACTION_OPEN_QUEUE -> {
                    openApp(MainActivity.EXTRA_OPEN_QUEUE)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                PlaybackSessionCommands.ACTION_QUEUE_REPLACE -> replaceQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_REPLACE_LIST -> replaceQueueList(args)
                PlaybackSessionCommands.ACTION_QUEUE_INSERT -> insertQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_REMOVE -> removeQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_RESTORE_ITEM -> restoreQueueItem(args)
                PlaybackSessionCommands.ACTION_QUEUE_MOVE -> moveQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_CLEAR -> clearQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_SNAPSHOT -> snapshotQueue()
                PlaybackSessionCommands.ACTION_QUEUE_PLAY -> playQueue(args)
                PlaybackSessionCommands.ACTION_QUEUE_START_STATION -> startStation(args)
                PlaybackSessionCommands.ACTION_QUEUE_RESTORE -> restoreQueue(args)
                else -> Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            streamRetryJob?.cancel()
        prefetchJob?.cancel()
            streamRetryOccurrenceId = mediaItem?.mediaId
            streamRetryCount = 0
            queueWriter?.onCurrentItemChanged(mediaItem?.mediaId)
            // The song that was in hand ends here, and a song that ran out is not a skip.
            endScrobble(skipped = !PlaybackTrackBoundary.isTrackEnd(reason))
            // The song that follows begins here, since the player may say that it is playing
            // before it says that the song changed.
            beginScrobble()
            applyLoudnessGain()
            publishSessionState()
            persistQueue()
            if (PlaybackTrackBoundary.isTrackEnd(reason) && sleepTimer.trackEnded()) {
                pauseForSleepTimer()
            }
            val currentId = queueWriter?.currentTrack()?.id
            if (currentId != autoplaySuppressedForTrackId) {
                autoplaySuppressedForTrackId = null
            }
            maybeTopUpStation()
            maybeTopUpAutoplay()
            prefetchUpcoming()
            recordCurrentPlay()
            startSkipLookup()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && sleepTimer.trackEnded()) {
                pauseForSleepTimer()
            }
            if (playbackState == Player.STATE_ENDED) {
                // The song ran out, so it is not a skip.
                endScrobble(skipped = false)
            }
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                // The song may be played again later, and then it counts as a new play.
                lastRecordedTrackId = null
            }
            if (playbackState == Player.STATE_READY) {
                streamRetryCount = 0
                recordCurrentPlay()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val mediaPlayer = player ?: return
            val writer = queueWriter ?: return
            val registry = sourceRegistry ?: return
            val occurrenceId = mediaPlayer.currentMediaItem?.mediaId ?: return
            val currentSource = writer.currentSource() ?: return
            val track = writer.currentTrack() ?: return
            val trackId = track.id ?: return
            if (track.local || currentSource.kind == StreamSourceKind.LOCAL) return
            if (!isRetriableStreamError(error)) return

            if (streamRetryOccurrenceId != occurrenceId) {
                streamRetryOccurrenceId = occurrenceId
                streamRetryCount = 0
            }
            if (streamRetryCount >= MAX_STREAM_RETRIES) return
            if (streamRetryJob?.isActive == true) return

            val attempt = streamRetryCount + 1
            streamRetryCount = attempt
            val resumePosition = mediaPlayer.currentPosition.coerceAtLeast(0L)
            Log.w(
                "playback",
                "Stream failed (${formatPlaybackErrorDetail(error)}); refreshing source (attempt $attempt/$MAX_STREAM_RETRIES)",
            )

            streamRetryJob = serviceScope.launch {
                delay(if (attempt == 1) 300L else 1_200L)
                val fresh = try {
                    PoTokenHelper.start(this@SonoraPlaybackService)
                    try {
                        coreClient.streamSource(trackId, streamQuality())
                    } finally {
                        PoTokenHelper.stop()
                    }
                } catch (error: Exception) {
                    Log.w("playback", "Stream source refresh failed on attempt $attempt", error)
                    return@launch
                }
                val activePlayer = player ?: return@launch
                if (activePlayer.currentMediaItem?.mediaId != occurrenceId) return@launch
                registry.register(fresh.copy(sourceId = currentSource.sourceId))
                activePlayer.seekTo(resumePosition)
                activePlayer.prepare()
                activePlayer.play()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                recordCurrentPlay()
                startQueueTicker()
                startSkipLookup()
                startSkipTicker()
                beginScrobble()
                startScrobbleTicker()
            } else {
                stopQueueTicker()
                stopSkipTicker()
                stopScrobbleTicker()
                moveScrobble(playing = false)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            updateMediaButtonPreferences()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            updateMediaButtonPreferences()
            if (repeatMode == Player.REPEAT_MODE_ALL) {
                clearAutoplaySuggestions()
            } else {
                maybeTopUpAutoplay()
            }
        }
    }

    /**
     * Sets the gain the sound plays at, from the loudness the provider measured.
     *
     * A song whose provider says nothing about its loudness plays as it is, and so does every
     * song while normalisation is off. The core holds the rule, so the song plays at the same
     * loudness as it does on the desktop.
     */
    private fun applyLoudnessGain() {
        val loudness = queueWriter?.currentSource()?.loudness
        val normalise = appSettings.state.value.normalise
        val gain = if (loudness == null) {
            1f
        } else {
            coreClient.loudnessGain(loudness.lufs, loudness.peak, normalise)
        }
        if (gain != gainProcessor.gain()) {
            gainProcessor.setGain(gain)
        }
        // The gain is written down as well, so a song that plays at another loudness can be
        // told apart from one whose provider says nothing about it.
        val measured = loudness?.let { "${it.lufs} LUFS" } ?: "no loudness"
        Log.d("playback", "The song plays at a gain of $gain, and the provider says $measured")
    }

    /**
     * Records the song that started playing in the listening history.
     *
     * The same song is recorded once, however often the listener pauses and resumes it, and a
     * song that is only queued is not recorded at all.
     */
    private fun recordCurrentPlay() {
        val mediaPlayer = player ?: return
        if (!mediaPlayer.playWhenReady) return
        val track = queueWriter?.currentTrack() ?: return
        val trackId = track.id ?: return
        if (trackId == lastRecordedTrackId) return
        lastRecordedTrackId = trackId
        serviceScope.launch {
            try {
                coreClient.recordPlay(track.asPlayedTrackRequest())
            } catch (error: Exception) {
                Log.w("playback", "Cannot record the play in the listening history", error)
            }
        }
    }

    private val timerTicker = object : Runnable {
        override fun run() {
            if (sleepTimer.tick()) player?.pause()
            publishSessionState()
            if (sleepTimer.state().mode == SleepTimerMode.COUNTDOWN) {
                handler.postDelayed(this, 1_000L)
            }
        }
    }

    /**
     * Starts the count of the song in hand.
     *
     * The song is counted once, however often the listener pauses and resumes it, and the
     * provider that served it hears about the play as well, unless the listener asked for that
     * provider's plays to stay out of the linked services.
     */
    private fun beginScrobble() {
        val mediaPlayer = player ?: return
        if (!mediaPlayer.isPlaying) return
        val track = queueWriter?.currentTrack() ?: return
        val position = mediaPlayer.currentPosition.coerceAtLeast(0L)
        val shuffle = mediaPlayer.shuffleModeEnabled
        val muted = scrobbleProviderMuted()
        scrobbleReporter.begin(track, position, shuffle, muted)
        // A song that was paused and resumed keeps the time it first began, so the stretch of
        // listening opens again without the listen starting over.
        scrobbleReporter.moved(playing = true, position = position)
    }

    /** Ends the count of the song in hand, and says whether the listener moved on. */
    private fun endScrobble(skipped: Boolean) {
        scrobbleReporter.end(skipped)
    }

    /** Tells the core where the song in hand stands, or that it paused. */
    private fun moveScrobble(playing: Boolean) {
        val position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        scrobbleReporter.moved(playing, position)
    }

    /**
     * Whether the provider in use keeps its plays out of the linked scrobbling services.
     *
     * A provider that scrobbles to Last.fm on its own would count every listen twice, so its
     * plays can be kept out of the linked services. The provider still hears about them.
     */
    private fun scrobbleProviderMuted(): Boolean {
        val provider = coreClient.session.value?.scope?.provider ?: return false
        return provider in appSettings.state.value.scrobbleSkipProviders
    }

    /** Writes the queue while a song plays, so the next launch finds where it was left. */
    private val queueTicker = object : Runnable {
        override fun run() {
            persistQueue()
            handler.postDelayed(this, QUEUE_SAVE_INTERVAL)
        }
    }

    /**
     * Seeks over the sections of the song that are not music.
     *
     * The position is checked while the song plays, so a section that begins while it plays is
     * seeked over as well.
     */
    private val skipTicker = object : Runnable {
        override fun run() {
            if (!sponsorBlockEnabled()) return
            skipPastSections()
            handler.postDelayed(this, SKIP_CHECK_INTERVAL)
        }
    }

    /** Repeats the position to the scrobbling services while the song plays. */
    private val scrobbleTicker = object : Runnable {
        override fun run() {
            val mediaPlayer = player ?: return
            if (!mediaPlayer.isPlaying) return
            val position = mediaPlayer.currentPosition.coerceAtLeast(0L)
            scrobbleReporter.tick(position)
            handler.postDelayed(this, SCROBBLE_BEAT_MILLIS)
        }
    }

    /** Starts repeating the position to the scrobbling services. */
    private fun startScrobbleTicker() {
        handler.removeCallbacks(scrobbleTicker)
        handler.postDelayed(scrobbleTicker, SCROBBLE_BEAT_MILLIS)
    }

    /** Stops repeating the position to the scrobbling services. */
    private fun stopScrobbleTicker() {
        handler.removeCallbacks(scrobbleTicker)
    }

    /** Asks the provider for the sections that are not music in the song that is playing. */
    private fun startSkipLookup() {
        val track = queueWriter?.currentTrack()
        if (track == null || !sponsorBlockEnabled()) {
            skipSegments.clear()
            publishSessionState()
            return
        }
        skipSegments.start(track)
        // The sections of the song before this one go away at once, even before the new ones
        // have been read.
        publishSessionState()
    }

    /** Seeks over the section the song is playing in, when there is one. */
    private fun skipPastSections() {
        val mediaPlayer = player ?: return
        if (!mediaPlayer.isPlaying) return
        if (!sponsorBlockEnabled()) return
        val target = skipSegments.seekTarget(mediaPlayer.currentPosition) ?: return
        mediaPlayer.seekTo(target)
    }

    /** Whether the listener asked for the sections that are not music to be skipped. */
    private fun sponsorBlockEnabled(): Boolean =
        (application as SonoraApplication).appSettings.state.value.sponsorBlock

    /**
     * Writes the queue below the app's private directory.
     *
     * Only the songs are kept: a source holds a signed address that expires, so the next
     * launch asks the provider for a fresh one.
     */
    private fun persistQueue(
        onAppScope: Boolean = false,
        snapshot: PlaybackQueueSnapshot? = null,
    ) {
        val writer = queueWriter ?: return
        val current = snapshot ?: writer.snapshot()
        val scope = current.owner?.scope ?: return
        val targetScope = if (onAppScope) {
            (application as SonoraApplication).applicationScope
        } else {
            serviceScope
        }
        if (current.entries.isEmpty()) {
            targetScope.launch(Dispatchers.IO) { persistence.clear() }
            return
        }
        val saved = PlaybackSavedQueue(
            scope = scope,
            currentOccurrenceId = current.currentOccurrenceId,
            positionMillis = player?.currentPosition?.coerceAtLeast(0L) ?: 0L,
            entries = current.entries.map { entry ->
                PlaybackSavedEntry(entry.occurrenceId, entry.track, suggested = entry.suggested)
            },
            contextLabel = current.contextLabel,
        )
        targetScope.launch(Dispatchers.IO) { persistence.write(saved) }
    }

    /** Starts writing the queue while a song plays. */
    private fun startQueueTicker() {
        handler.removeCallbacks(queueTicker)
        handler.postDelayed(queueTicker, QUEUE_SAVE_INTERVAL)
    }

    /** Stops writing the queue and keeps what it holds. */
    private fun stopQueueTicker() {
        handler.removeCallbacks(queueTicker)
        persistQueue()
    }

    /** Starts seeking over the sections that are not music while a song plays. */
    private fun startSkipTicker() {
        handler.removeCallbacks(skipTicker)
        handler.postDelayed(skipTicker, SKIP_CHECK_INTERVAL)
    }

    /** Stops seeking over the sections that are not music. */
    private fun stopSkipTicker() {
        handler.removeCallbacks(skipTicker)
    }

    private fun replaceQueue(args: Bundle): ListenableFuture<SessionResult> {
        val track = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_TRACK)
            ?.let(PlaybackQueueCodec::decodeTrack)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val source = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_SOURCE)
            ?.let(PlaybackQueueCodec::decodeSource)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val position = args.getLong(PlaybackSessionCommands.EXTRA_QUEUE_POSITION, 0L)
            .coerceAtLeast(0L)
        return mutateQueue(args) { writer, owner ->
            writer.replace(owner, track, source, position)
            forgetStation()
            forgetAutoplay()
            startPlayback()
            maybeTopUpAutoplay()
        }
    }

    /** Replaces the queue with a full album, playlist, or list using lazy stream sources. */
    private fun replaceQueueList(args: Bundle): ListenableFuture<SessionResult> {
        val tracks = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_TRACKS)
            ?.let(PlaybackQueueCodec::decodeTracks)
            ?.filter { !it.id.isNullOrBlank() }
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        if (tracks.isEmpty()) {
            return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        }
        val startIndex = args.getInt(PlaybackSessionCommands.EXTRA_QUEUE_START_INDEX, 0)
            .coerceIn(0, tracks.lastIndex)
        val contextLabel = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_CONTEXT_LABEL)
            ?.takeIf { it.isNotBlank() }
        return mutateQueue(args) { writer, owner ->
            val entries = tracks.map { track ->
                track to LazyStreamSource.placeholder(owner, requireNotNull(track.id))
            }
            writer.replaceAll(owner, entries, startIndex = startIndex, contextLabel = contextLabel)
            forgetStation()
            forgetAutoplay()
            startPlayback()
            maybeTopUpAutoplay()
            prefetchUpcoming()
        }
    }

    /** Restores one previously removed upcoming track at its original position (for Undo). */
    private fun restoreQueueItem(args: Bundle): ListenableFuture<SessionResult> {
        val track = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_TRACK)
            ?.let(PlaybackQueueCodec::decodeTrack)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val trackId = track.id?.takeIf { it.isNotBlank() }
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val occurrenceId = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val insertIndex = args.getInt(PlaybackSessionCommands.EXTRA_QUEUE_INSERT_INDEX, -1)
        val suggested = args.getBoolean(PlaybackSessionCommands.EXTRA_QUEUE_SUGGESTED, false)
        return mutateQueue(args) { writer, owner ->
            val placeholder = LazyStreamSource.placeholder(owner, trackId)
            val target = if (insertIndex >= 0) insertIndex else writer.snapshot().entries.size
            writer.insertAt(owner, target, occurrenceId, track, placeholder, suggested)
        }
    }

    private fun insertQueue(args: Bundle): ListenableFuture<SessionResult> {
        val track = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_TRACK)
            ?.let(PlaybackQueueCodec::decodeTrack)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val source = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_SOURCE)
            ?.let(PlaybackQueueCodec::decodeSource)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val placement = QueuePlacement.entries.getOrNull(
            args.getInt(PlaybackSessionCommands.EXTRA_QUEUE_PLACEMENT, -1),
        ) ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        return mutateQueue(args) { writer, owner ->
            val insertion = writer.insert(owner, track, source, placement)
            if (insertion.shouldStartPlayback) {
                startPlayback()
            }
        }
    }

    private fun removeQueue(args: Bundle): ListenableFuture<SessionResult> {
        val occurrenceId = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        return mutateQueue(args) { writer, owner ->
            writer.remove(owner, occurrenceId)
            maybeTopUpAutoplay()
        }
    }

    private fun moveQueue(args: Bundle): ListenableFuture<SessionResult> {
        val occurrenceId = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        if (args.containsKey(PlaybackSessionCommands.EXTRA_QUEUE_DESTINATION)) {
            val destination = args.getInt(PlaybackSessionCommands.EXTRA_QUEUE_DESTINATION, -1)
            return mutateQueue(args) { writer, owner ->
                writer.moveTo(owner, occurrenceId, destination)
            }
        }
        val direction = QueueMoveDirection.entries.getOrNull(
            args.getInt(PlaybackSessionCommands.EXTRA_QUEUE_DIRECTION, -1),
        ) ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        return mutateQueue(args) { writer, owner ->
            writer.move(owner, occurrenceId, direction)
        }
    }

    private fun clearQueue(args: Bundle): ListenableFuture<SessionResult> =
        mutateQueue(args) { writer, owner ->
            writer.clear(owner)
            forgetStation()
            forgetAutoplay()
            autoplaySuppressedForTrackId = writer.currentTrack()?.id
        }

    /**
     * Puts back the queue that was kept across restarts.
     *
     * The songs come back with the occurrence ids they had, and the queue waits at the place
     * the listener left it, so the next launch offers the same queue again.
     */
    private fun restoreQueue(args: Bundle): ListenableFuture<SessionResult> {
        val restored = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_RESTORED)
            ?.let(PlaybackQueueCodec::decodeRestoredQueue)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        if (restored.items.isEmpty()) {
            return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        }
        return mutateQueue(args) { writer, owner ->
            val items = restored.items.map { item ->
                writer.restoredItem(
                    owner,
                    item.occurrenceId,
                    item.track,
                    PlaybackQueueCodec.sourceFrom(item.source),
                    suggested = item.suggested,
                )
            }
            val current = restored.currentOccurrenceId
                ?.takeIf { occurrenceId -> items.any { it.occurrenceId == occurrenceId } }
                ?: items.first().occurrenceId
            writer.restore(
                expectedOwner = owner,
                items = items,
                currentOccurrenceId = current,
                positionMillis = restored.positionMillis,
                playWhenReady = false,
                contextLabel = restored.contextLabel,
            )
            maybeTopUpAutoplay()
        }
    }

    /** Stops following a radio station, so the queue is no longer topped up. */
    private fun forgetStation() {
        station = null
        stationLookahead = 0
    }

    /** Cancels any in-flight autoplay fetch and resets its continuation state. */
    private fun forgetAutoplay() {
        autoplayGeneration += 1L
        autoplayJob?.cancel()
        autoplayJob = null
        autoplaySeededTrackId = null
        autoplayContinuation = null
        autoplayDry = 0
        autoplayLookahead = AUTOPLAY_LOOKAHEAD
        autoplaySuppressedForTrackId = null
        autoplayExhaustedSeeds.clear()
    }

    /** Cancels pending autoplay work and removes upcoming suggested tracks from the queue. */
    private fun clearAutoplaySuggestions() {
        autoplayGeneration += 1L
        autoplayJob?.cancel()
        autoplayJob = null
        autoplaySeededTrackId = null
        autoplayContinuation = null
        autoplayDry = 0
        autoplayExhaustedSeeds.clear()
        val writer = queueWriter ?: return
        val owner = coreClient.withCurrentSession { session ->
            session?.let { active -> PlaybackQueueOwner(active.scope, active.sessionEpoch) }
        } ?: return
        if (runCatching { writer.clearSuggested(owner) }.getOrDefault(false)) {
            persistQueue()
            publishSessionState()
        }
    }

    /** Fetches similar tracks automatically when autoplay is enabled and the queue runs low. */
    private fun maybeTopUpAutoplay() {
        if (autoplayJob?.isActive == true) return
        val writer = queueWriter ?: return
        val session = coreClient.withCurrentSession { it } ?: return
        val currentTrackId = writer.currentTrack()?.id
        val repeatMode = player?.repeatMode ?: Player.REPEAT_MODE_OFF
        val supportsRadio = AndroidOperations.supports(session, AndroidOperation.RADIO)
        val canSuggest = AutoplayRules.canSuggest(
            enabled = appSettings.state.value.autoplay,
            repeatMode = repeatMode,
            stationActive = station != null,
            supportsRadio = supportsRadio,
            currentTrackId = currentTrackId,
            suppressedForTrackId = autoplaySuppressedForTrackId,
        )
        if (!canSuggest || currentTrackId == null) return
        if (!AutoplayRules.needsFetch(
                upcomingCount = writer.upcomingCount(),
                suggestedCount = writer.suggestedUpcomingCount(),
                lookahead = autoplayLookahead,
            )
        ) {
            return
        }
        val seed = AutoplayRules.chooseSeed(
            currentTrackId = currentTrackId,
            lastUpcomingTrackId = writer.lastTrackId(),
            seededTrackId = autoplaySeededTrackId,
            continuation = autoplayContinuation,
            dry = autoplayDry,
            exhaustedSeeds = autoplayExhaustedSeeds,
        ) ?: return
        val owner = PlaybackQueueOwner(session.scope, session.sessionEpoch)
        val generation = autoplayGeneration
        autoplayJob = serviceScope.launch {
            try {
                topUpAutoplay(owner, generation, seed)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                Log.w("playback", "Cannot fetch autoplay similar tracks", error)
            } finally {
                if (autoplayGeneration == generation) {
                    autoplayJob = null
                }
            }
        }
    }

    /** Fetches one batch of similar tracks and appends them as upcoming autoplay suggestions. */
    private suspend fun topUpAutoplay(
        owner: PlaybackQueueOwner,
        generation: Long,
        seed: AutoplaySeed,
    ) {
        val writer = queueWriter ?: return
        val request = RadioRequest(
            continuation = seed.continuation,
            dry = seed.dry,
            heard = writer.heardTrackIds().toList(),
        )
        val next = coreClient.trackRadio(seed.trackId, request)
        if (autoplayGeneration != generation) return
        val session = coreClient.withCurrentSession { it } ?: return
        val currentOwner = PlaybackQueueOwner(session.scope, session.sessionEpoch)
        if (currentOwner != owner || station != null) return
        if (!appSettings.state.value.autoplay) return
        if (!AutoplayRules.isAllowedForRepeatMode(player?.repeatMode ?: Player.REPEAT_MODE_OFF)) {
            return
        }
        autoplayLookahead = if (next.lookahead > 0) next.lookahead else AUTOPLAY_LOOKAHEAD
        val entries = next.tracks
            .take(MAX_STATION_TRACKS)
            .mapNotNull { track ->
                val id = track.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                track to LazyStreamSource.placeholder(owner, id)
            }
        if (entries.isEmpty()) {
            autoplayExhaustedSeeds.add(seed.trackId)
            if (autoplaySeededTrackId == seed.trackId) {
                autoplayContinuation = null
                autoplayDry = 0
            }
            return
        }
        if (!appendAutoplayEntries(owner, entries)) {
            return
        }
        autoplaySeededTrackId = seed.trackId
        autoplayContinuation = next.next
        autoplayDry = next.dry
        if (next.next == null) {
            autoplayExhaustedSeeds.add(seed.trackId)
        }
        prefetchUpcoming()
    }

    private fun appendAutoplayEntries(
        owner: PlaybackQueueOwner,
        entries: List<Pair<Track, StreamSource>>,
    ): Boolean {
        val writer = queueWriter ?: return false
        val stillOwner = coreClient.withCurrentSession { active ->
            active?.let { PlaybackQueueOwner(it.scope, it.sessionEpoch) } == owner
        }
        if (!stillOwner || station != null) return false
        if (!appSettings.state.value.autoplay) return false
        if (!AutoplayRules.isAllowedForRepeatMode(player?.repeatMode ?: Player.REPEAT_MODE_OFF)) {
            return false
        }
        if (runCatching { writer.appendSuggested(owner, entries) }.isFailure) {
            return false
        }
        persistQueue()
        publishSessionState()
        return true
    }

    private fun playQueue(args: Bundle): ListenableFuture<SessionResult> {
        val occurrenceId = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OCCURRENCE_ID)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        return mutateQueue(args) { writer, owner ->
            if (!writer.play(owner, occurrenceId)) {
                throw IllegalArgumentException("The queue occurrence does not exist")
            }
            startPlayback()
        }
    }

    /**
     * Replaces the queue with the songs of a radio station and follows it from then on.
     *
     * The station is remembered beside the queue, so the next stretch can be asked for when
     * the queue runs low. A queue the listener starts any other way is not a station.
     */
    private fun startStation(args: Bundle): ListenableFuture<SessionResult> {
        val items = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_STATION_ITEMS)
            ?.let(PlaybackQueueCodec::decodeStationItems)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val station = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_STATION)
            ?.let(PlaybackQueueCodec::decodeStation)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        if (items.isEmpty()) {
            return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        }
        val entries = items.map { item ->
            item.track to PlaybackQueueCodec.sourceFrom(item.source)
        }
        return mutateQueue(args) { writer, owner ->
            writer.replaceAll(owner, entries)
            // A station with nowhere to go on from has ended, so the queue is left to play out.
            this.station = station.takeIf { it.continuation != null }
            stationLookahead = station.lookahead
            forgetAutoplay()
            startPlayback()
            maybeTopUpStation()
            maybeTopUpAutoplay()
        }
    }

    /** Asks for the next stretch of the station when the queue has nearly run out. */
    private fun maybeTopUpStation() {
        val active = station ?: return
        if (toppingUp) return
        val writer = queueWriter ?: return
        if (writer.upcomingCount() >= stationLookahead) return
        toppingUp = true
        serviceScope.launch {
            try {
                topUpStation(active)
            } catch (error: Exception) {
                Log.w("playback", "Cannot fetch the next stretch of the radio station", error)
            } finally {
                toppingUp = false
            }
        }
    }

    /** Fetches the next stretch of the station and appends it to the queue. */
    private suspend fun topUpStation(active: PlaybackStation) {
        val writer = queueWriter ?: return
        val request = RadioRequest(
            continuation = active.continuation,
            dry = active.dry,
            heard = writer.heardTrackIds().toList(),
        )
        val next = when (active.seed) {
            RadioSeedKind.TRACK -> coreClient.trackRadio(active.id, request)
            else -> coreClient.collectionRadio(
                active.seed.wireName,
                active.id,
                request,
            )
        }
        stationLookahead = next.lookahead
        val owner = coreClient.withCurrentSession { session ->
            session?.let { active -> PlaybackQueueOwner(active.scope, active.sessionEpoch) }
        } ?: return
        val entries = next.tracks
            .take(MAX_STATION_TRACKS)
            .mapNotNull { track ->
                val id = track.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                track to LazyStreamSource.placeholder(owner, id)
            }
        if (entries.isEmpty()) {
            station = null
            maybeTopUpAutoplay()
            return
        }
        // The listener may have started another station while this stretch was on its way.
        if (station != active) return
        if (runCatching { writer.append(owner, entries) }.isFailure) {
            // The queue no longer belongs to this session, so the station cannot go on.
            station = null
            return
        }
        // A station with nowhere to go on from has ended, so autoplay can pick up after it.
        station = next.next?.let { continuation ->
            active.copy(continuation = continuation, dry = next.dry)
        }
        if (station == null) {
            maybeTopUpAutoplay()
        }
        publishSessionState()
        prefetchUpcoming()
    }

    /** Resolves a lazy placeholder on demand (called on ExoPlayer's background loader thread). */
    private fun resolveLazySource(placeholder: StreamSource): StreamSource? {
        val lock = lazyResolveLocks.getOrPut(placeholder.sourceId) { Any() }
        return synchronized(lock) {
            try {
                val registry = sourceRegistry ?: return@synchronized null
                val existing = registry.sourceFor(registry.sourceUri(placeholder.sourceId))
                if (existing != null && !LazyStreamSource.isPlaceholder(existing)) {
                    return@synchronized existing
                }
                val resolved = runBlocking { resolvePlayableSource(placeholder) }
                    ?: return@synchronized null
                val bound = resolved.copy(sourceId = placeholder.sourceId)
                registry.register(bound)
                handler.post {
                    if (queueWriter?.updateResolvedSource(bound) == true) {
                        applyLoudnessGain()
                        publishSessionState()
                    }
                }
                bound
            } finally {
                lazyResolveLocks.remove(placeholder.sourceId)
            }
        }
    }

    /** Resolves a downloaded local file first, falling back to the provider stream URL. */
    private suspend fun resolvePlayableSource(placeholder: StreamSource): StreamSource? {
        val app = application as SonoraApplication
        val localEntry = app.downloadStore.find(placeholder.scope.key, placeholder.trackId)
        val localFile = localEntry?.let { app.downloadStore.fileFor(it) }
        if (localEntry != null && localFile != null) {
            return StreamSource(
                scope = placeholder.scope,
                sessionEpoch = placeholder.sessionEpoch,
                sourceId = placeholder.sourceId,
                trackId = placeholder.trackId,
                kind = StreamSourceKind.LOCAL,
                url = Uri.fromFile(localFile).toString(),
                mimeType = localEntry.mimeType,
                durationMs = localEntry.durationMs,
                loudness = localEntry.loudness,
            )
        }
        val isYouTube = placeholder.scope.provider == "youtube"
        if (isYouTube) {
            PoTokenHelper.start(this)
        }
        return try {
            runCatching { coreClient.streamSource(placeholder.trackId, streamQuality()) }.getOrNull()
        } finally {
            if (isYouTube) {
                PoTokenHelper.stop()
            }
        }
    }

    /** Pre-resolves only the single next upcoming lazy track so transitions stay gapless. */
    private fun prefetchUpcoming() {
        val upcoming = queueWriter?.nextItem() ?: return
        if (!LazyStreamSource.isPlaceholder(upcoming.source)) return
        val source = upcoming.source
        prefetchJob?.cancel()
        prefetchJob = serviceScope.launch(Dispatchers.IO) {
            resolveLazySource(source)
        }
    }

    private fun snapshotQueue(): ListenableFuture<SessionResult> {
        return try {
            val snapshot = coreClient.withCurrentSession { session ->
                val owner = session?.let { active ->
                    PlaybackQueueOwner(active.scope, active.sessionEpoch)
                } ?: throw IllegalStateException("The provider session is not ready")
                val writer = queueWriter
                    ?: throw IllegalStateException("The playback queue is not ready")
                resetQueueFor(owner)
                writer.snapshot()
            }
            Futures.immediateFuture(queueSuccess(snapshot))
        } catch (error: Exception) {
            Futures.immediateFuture(queueError(queueErrorCode(error)))
        }
    }

    /** Applies one owner-bound, idempotent semantic queue mutation. */
    private fun mutateQueue(
        args: Bundle,
        mutation: (PlaybackQueueWriter, PlaybackQueueOwner) -> Unit,
    ): ListenableFuture<SessionResult> {
        val operationId = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OPERATION_ID)
            ?.takeIf { value -> value.isNotBlank() }
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        val owner = args.getString(PlaybackSessionCommands.EXTRA_QUEUE_OWNER)
            ?.let(PlaybackQueueCodec::decodeOwner)
            ?: return Futures.immediateFuture(queueError(SessionError.ERROR_BAD_VALUE))
        return try {
            val result = coreClient.withCurrentSession { session ->
                val currentOwner = session?.let { active ->
                    PlaybackQueueOwner(active.scope, active.sessionEpoch)
                } ?: throw IllegalStateException("The provider session is not ready")
                if (currentOwner != owner) {
                    throw IllegalStateException("The provider session changed before the command ran")
                }
                completedOperations.completed(owner, operationId)?.let { snapshot ->
                    return@withCurrentSession queueSuccess(snapshot)
                }
                val writer = queueWriter
                    ?: throw IllegalStateException("The playback queue is not ready")
                resetQueueFor(owner)
                mutation(writer, owner)
                val snapshot = writer.snapshot()
                completedOperations.remember(owner, operationId, snapshot)
                persistQueue(snapshot = snapshot)
                queueSuccess(snapshot)
            }
            Futures.immediateFuture(result)
        } catch (error: Exception) {
            Futures.immediateFuture(queueError(queueErrorCode(error)))
        }
    }

    private fun startPlayback() {
        val mediaPlayer = player ?: return
        mediaPlayer.prepare()
        mediaPlayer.play()
    }

    /** Clears the service queue whenever the provider session is replaced. */
    private fun resetQueueFor(
        owner: PlaybackQueueOwner,
        failOnError: Boolean = true,
    ) {
        val writer = queueWriter ?: return
        if (writer.snapshot().owner == owner) return
        completedOperations.clear()
        forgetStation()
        forgetAutoplay()
        try {
            writer.reset(owner)
        } catch (error: Exception) {
            hardClearPlayback()
            Log.w("playback", "Cannot reset the queue for a new provider session", error)
            if (failOnError) throw error
        }
    }

    /** Removes every old source and timeline item after a failed owner transfer. */
    private fun hardClearPlayback() {
        runCatching { sourceRegistry?.clear() }
        runCatching { player?.clearMediaItems() }
        runCatching { player?.stop() }
    }

    private fun queueSuccess(snapshot: PlaybackQueueSnapshot): SessionResult {
        publishSessionState()
        return queueResult(SessionResult.RESULT_SUCCESS, snapshot)
    }

    private fun queueError(code: Int): SessionResult =
        queueResult(code, queueWriter?.snapshot() ?: PlaybackQueueSnapshot())

    private fun queueResult(code: Int, snapshot: PlaybackQueueSnapshot): SessionResult {
        return SessionResult(
            code,
            Bundle().apply {
                putString(
                    PlaybackSessionCommands.EXTRA_QUEUE_SNAPSHOT,
                    PlaybackQueueCodec.encodeSnapshot(snapshot),
                )
            },
        )
    }

    private fun queueErrorCode(error: Exception): Int = when (error) {
        is IllegalArgumentException -> SessionError.ERROR_BAD_VALUE
        is PlaybackQueueProjectionException -> SessionError.ERROR_INVALID_STATE
        else -> SessionError.ERROR_INVALID_STATE
    }

    private fun setSleepTimer(args: Bundle): ListenableFuture<SessionResult> {
        val mode = SleepTimerMode.entries.getOrNull(
            args.getInt(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE, -1),
        ) ?: return Futures.immediateFuture(
            SessionResult(SessionError.ERROR_BAD_VALUE),
        )
        val minutes = args
            .getInt(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MINUTES, 0)
            .takeIf { it > 0 }
        return try {
            sleepTimer.set(mode, minutes)
            handler.removeCallbacks(timerTicker)
            if (mode == SleepTimerMode.COUNTDOWN) {
                handler.post(timerTicker)
            }
            publishSessionState()
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        } catch (_: IllegalArgumentException) {
            Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
        }
    }

    private fun pauseForSleepTimer() {
        player?.pause()
        publishSessionState()
    }

    private fun publishSessionState() {
        val session = mediaSession ?: return
        val timer = sleepTimer.state()
        session.setSessionExtras(
            Bundle().apply {
                putInt(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE, timer.mode.ordinal)
                putInt(
                    PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MINUTES,
                    timer.durationMinutes ?: 0,
                )
                putLong(
                    PlaybackSessionCommands.EXTRA_SLEEP_TIMER_REMAINING,
                    timer.remainingMillis,
                )
                putString(
                    PlaybackSessionCommands.EXTRA_SKIP_RANGES,
                    encodeSkipRanges(skipSegments.ranges()),
                )
                queueWriter?.let { writer ->
                    putLong(PlaybackSessionCommands.EXTRA_QUEUE_GENERATION, writer.generation())
                    putLong(PlaybackSessionCommands.EXTRA_QUEUE_REVISION, writer.revision())
                }
            },
        )
    }

    /** Encodes the sections of the song that is playing for the player to draw. */
    private fun encodeSkipRanges(ranges: List<SkipSegment>): String {
        if (ranges.isEmpty()) return ""
        return runCatching {
            CoreJson.json.encodeToString(ListSerializer(SkipSegment.serializer()), ranges)
        }.getOrDefault("")
    }

    private fun updateMediaButtonPreferences() {
        val session = mediaSession ?: return
        val shuffleEnabled = player?.shuffleModeEnabled == true
        val repeatMode = player?.repeatMode ?: Player.REPEAT_MODE_OFF
        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            },
        )
            .setSessionCommand(PlaybackSessionCommands.TOGGLE_SHUFFLE)
            .setSlots(CommandButton.SLOT_BACK_SECONDARY)
            .setDisplayName(
                getString(
                    if (shuffleEnabled) {
                        R.string.common_shuffle_on
                    } else {
                        R.string.common_shuffle_off
                    },
                ),
            )
            .build()
        val repeatButton = CommandButton.Builder(
            when (repeatMode) {
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                else -> CommandButton.ICON_REPEAT_OFF
            },
        )
            .setSessionCommand(PlaybackSessionCommands.CYCLE_REPEAT)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY)
            .setDisplayName(
                getString(
                    when (repeatMode) {
                        Player.REPEAT_MODE_ALL -> R.string.common_repeat_all
                        Player.REPEAT_MODE_ONE -> R.string.common_repeat_one
                        else -> R.string.common_repeat_off
                    },
                ),
            )
            .build()
        val queueButton = CommandButton.Builder(CommandButton.ICON_PLAYLIST_ADD)
            .setSessionCommand(PlaybackSessionCommands.OPEN_QUEUE)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setDisplayName(getString(R.string.notification_open_queue))
            .build()
        session.setMediaButtonPreferences(listOf(shuffleButton, repeatButton, queueButton))
    }

    private fun openApp(extra: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(extra, true)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
        )
    }
}
