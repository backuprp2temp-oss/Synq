package org.sonora.app.playback

import androidx.media3.common.Player
import kotlinx.serialization.SerialName
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.RadioContinuation
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.Track

/** A track and its stable occurrence id in the Media3 timeline. */
@Serializable
data class PlaybackQueueEntry(
    val occurrenceId: String,
    val track: Track,
    val isCurrent: Boolean = false,
    /** The codec the provider serves this song as, when it says. */
    val codec: String = "",
    /** The bit rate the provider serves this song at, in bits per second. */
    val bitrate: Int = 0,
    /** Whether autoplay added this song as a similar track after the listener's own queue. */
    val suggested: Boolean = false,
)

/** The provider session that owns one semantic playback queue. */
@Serializable
internal data class PlaybackQueueOwner(
    /** The provider, account, and profile that own every queue id. */
    val scope: ProviderScope,
    /** The local epoch of the provider session that created the queue. */
    val epoch: Long,
)

/** The service-owned queue state restored by a reconnecting controller. */
@Serializable
internal data class PlaybackQueueSnapshot(
    val generation: Long = 0L,
    val revision: Long = 0L,
    val currentOccurrenceId: String? = null,
    val owner: PlaybackQueueOwner? = null,
    val entries: List<PlaybackQueueEntry> = emptyList(),
    /** Optional label naming the album, playlist, or collection the queue started from. */
    val contextLabel: String? = null,
) {
    /** The provider scope that owns the queue, when it has one. */
    val scope: ProviderScope?
        get() = owner?.scope

    /** The provider-session epoch that owns the queue, when it has one. */
    val epoch: Long
        get() = owner?.epoch ?: 0L
}

/** The repeat modes exposed by the Android player. */
enum class PlaybackRepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    /** Returns the next mode in the off, all, one cycle. */
    fun next(): PlaybackRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    /** Returns the matching Media3 repeat mode. */
    fun toMedia3RepeatMode(): Int = when (this) {
        OFF -> Player.REPEAT_MODE_OFF
        ALL -> Player.REPEAT_MODE_ALL
        ONE -> Player.REPEAT_MODE_ONE
    }

    companion object {
        /** Returns the app repeat mode represented by a Media3 value. */
        fun fromMedia3RepeatMode(repeatMode: Int): PlaybackRepeatMode = when (repeatMode) {
            Player.REPEAT_MODE_ALL -> ALL
            Player.REPEAT_MODE_ONE -> ONE
            else -> OFF
        }
    }
}

/** The supported sleep timer boundaries. */
enum class SleepTimerMode {
    OFF,
    END_OF_TRACK,
    COUNTDOWN,
}

/** The sleep timer state shown by playback controls. */
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val durationMinutes: Int? = null,
    val remainingMillis: Long = 0L,
)

/** Media3 transition reasons that mark the end of a track. */
object PlaybackTrackBoundary {
    /** Returns whether a transition happened because the current track ended. */
    fun isTrackEnd(reason: Int): Boolean =
        reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
}

/** How many songs of one stretch of a radio station are queued at a time. */
internal const val MAX_STATION_TRACKS = 20

/** How few upcoming songs may remain before autoplay fetches another batch of similar tracks. */
internal const val AUTOPLAY_LOOKAHEAD = 10

/** The direction of an accessible queue reorder action. */
enum class QueueMoveDirection {
    UP,
    DOWN,
}

/** What a radio station was started from. */
@Serializable
enum class RadioSeedKind {
    /** The station grew from one song. */
    @SerialName("track")
    TRACK,

    /** The station grew from one release. */
    @SerialName("album")
    ALBUM,

    /** The station grew from one playlist. */
    @SerialName("playlist")
    PLAYLIST,

    /** The station grew from one artist. */
    @SerialName("artist")
    ARTIST,
    ;

    /** The seed name the native bridge knows this kind by. */
    val wireName: String
        get() = when (this) {
            TRACK -> "track"
            ALBUM -> "album"
            PLAYLIST -> "playlist"
            ARTIST -> "artist"
        }
}

/** The radio station the playback queue is following. */
@Serializable
internal data class PlaybackStation(
    /** What the station grew from. */
    val seed: RadioSeedKind,
    /** The provider id of the song or collection the station grew from. */
    val id: String,
    /** Where the station goes on from. */
    val continuation: RadioContinuation? = null,
    /** How few songs may be left before the next stretch of the station is asked for. */
    val lookahead: Int = 0,
    /** How many stretches in a row have come back without a song the queue has not heard. */
    val dry: Int = 0,
)

/** The supported queue insertion positions. */
internal enum class QueuePlacement {
    APPEND,
    NEXT,
    LAST,
}

/** Pure queue index rules shared by playback commands and tests. */
object QueueOrder {
    /**
     * Returns the destination for an upcoming item, or null when it cannot move.
     *
     * Played and current rows are fixed. An upcoming row can move only within the upcoming part
     * of the queue, so it can never cross the current item.
     */
    fun destination(
        index: Int,
        direction: QueueMoveDirection,
        itemCount: Int,
        currentIndex: Int,
    ): Int? {
        if (currentIndex !in 0 until itemCount) return null
        if (index <= currentIndex || index !in 0 until itemCount) return null
        val upcomingIndex = index - currentIndex - 1
        val upcomingCount = itemCount - currentIndex - 1
        val destination = when (direction) {
            QueueMoveDirection.UP -> (upcomingIndex - 1).takeIf { it >= 0 }
            QueueMoveDirection.DOWN -> (upcomingIndex + 1).takeIf { it < upcomingCount }
        }
        return destination?.let { currentIndex + 1 + it }
    }

    /**
     * Clamps an absolute drag-and-drop destination to the upcoming portion of the queue.
     *
     * Returns null when the source row is not upcoming or the queue has no current item.
     */
    fun clampUpcomingDestination(
        index: Int,
        destination: Int,
        itemCount: Int,
        currentIndex: Int,
    ): Int? {
        if (currentIndex !in 0 until itemCount) return null
        if (index <= currentIndex || index !in 0 until itemCount) return null
        val firstUpcoming = currentIndex + 1
        if (firstUpcoming >= itemCount) return null
        return destination.coerceIn(firstUpcoming, itemCount - 1)
    }

    /** Returns whether a row is upcoming and can therefore be removed. */
    fun canRemove(index: Int, currentIndex: Int): Boolean =
        currentIndex >= 0 && index > currentIndex
}

/** Everything the compact player and full player need to draw. */
@Immutable
data class PlaybackUiState(
    val connected: Boolean = false,
    val playing: Boolean = false,
    val resolving: Boolean = false,
    val currentTrack: Track? = null,
    val queue: List<PlaybackQueueEntry> = emptyList(),
    val queueContextLabel: String? = null,
    val positionMillis: Long = 0L,
    val durationMillis: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /** The codec the provider serves the current song as, when it says. */
    val streamCodec: String = "",
    /** The bit rate the provider serves the current song at, in bits per second. */
    val streamBitrate: Int = 0,
    /** The sections of the current song that are not music, such as a sponsor read. */
    val skipRanges: List<SkipSegment> = emptyList(),
    val error: String? = null,
)

/** Clears controls that require a live Media3 controller. */
internal fun PlaybackUiState.withDisconnectedController(): PlaybackUiState = copy(
    connected = false,
    playing = false,
    hasPrevious = false,
    hasNext = false,
)
