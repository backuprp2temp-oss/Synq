package org.sonora.app.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import org.sonora.app.core.model.ScrobbleEvent
import org.sonora.app.core.model.Track

/**
 * Tells the native core what the player is doing, so the listens it counts are the ones that
 * were really heard.
 *
 * The core holds the rules of a listen, so the player only says what happened: a song began,
 * it moved, or it ended. The same song is counted once, however often the listener pauses and
 * resumes it, and a song that is only queued is not counted at all.
 *
 * The events are queued in the order the player made them and handed to the core one at a time,
 * so a song that ends and the song that follows it never arrive out of order.
 */
class ScrobbleReporter(
    /** Called when handing one event fails without cancelling the loop. */
    private val onError: (ScrobbleEvent, Exception) -> Unit = { _, _ -> },
    /** Hands one event to the native core. */
    private val send: suspend (ScrobbleEvent) -> Unit,
) {
    /** The events waiting to be handed to the core. */
    private val events = Channel<ScrobbleEvent>(Channel.UNLIMITED)

    /**
     * The song the core is counting, so a play begins only once.
     *
     * The player is the only one that touches it, and it does so on the thread that draws.
     */
    private var current: String? = null

    /**
     * Starts the count of the song in hand.
     *
     * The position says where the play stands, so a song that is resumed halfway through is
     * counted from where it really is.
     */
    fun begin(track: Track?, position: Long, shuffle: Boolean, muted: Boolean) {
        val id = track?.id ?: return
        if (id == current) return
        current = id
        events.trySend(
            ScrobbleEvent.Begin(
                track = track,
                shuffle = shuffle,
                muted = muted,
                positionMs = position,
            ),
        )
    }

    /** Ends the count of the song in hand. */
    fun end(skipped: Boolean) {
        if (current == null) return
        current = null
        events.trySend(ScrobbleEvent.End(skipped = skipped))
    }

    /** Tells the core the song moved, or paused. */
    fun moved(playing: Boolean, position: Long) {
        if (current == null) return
        events.trySend(ScrobbleEvent.Moved(playing = playing, positionMs = position))
    }

    /** Repeats the position while the song plays. */
    fun tick(position: Long) {
        if (current == null) return
        events.trySend(ScrobbleEvent.Tick(positionMs = position))
    }

    /**
     * Hands every event to the core, one at a time, until the player is done with it.
     *
     * The core is asked for each event before the next one is handed over, so the order the
     * player made them in is the order the core hears them in.
     */
    suspend fun run() {
        for (event in events) {
            deliver(event)
        }
    }

    /**
     * Hands the events that are waiting to go to the core, and returns.
     *
     * The player keeps the events in the order it made them, so this hands them over in that
     * order too, and each one is asked for before the next one is handed over.
     */
    suspend fun flush() {
        while (true) {
            val event = events.tryReceive().getOrNull() ?: return
            deliver(event)
        }
    }

    private suspend fun deliver(event: ScrobbleEvent) {
        try {
            send(event)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onError(event, error)
        }
    }
}
