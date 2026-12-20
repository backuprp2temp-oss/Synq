package org.sonora.app.playback

import androidx.media3.common.Player
import org.sonora.app.core.model.RadioContinuation

/** A seed track and optional provider continuation chosen for the next autoplay request. */
internal data class AutoplaySeed(
    val trackId: String,
    val continuation: RadioContinuation? = null,
    val dry: Int = 0,
)

/**
 * Pure policy rules for Spotify-style autoplay suggestions on Android.
 *
 * Suggestions follow the listener's own queue, stay off under Repeat All, and never run for
 * local files, live internet radio stations, or an explicit radio station that already owns its
 * own continuation.
 */
internal object AutoplayRules {
    /** The prefix a file of the listener's own music carries. */
    private const val LOCAL_ID_PREFIX = "local:"

    /** The prefix an internet radio station carries. */
    private const val STATION_ID_PREFIX = "station:"

    /** Whether [trackId] names a streaming song that can seed autoplay suggestions. */
    fun isEligibleTrackId(trackId: String?): Boolean {
        if (trackId.isNullOrBlank()) return false
        return !trackId.startsWith(LOCAL_ID_PREFIX) && !trackId.startsWith(STATION_ID_PREFIX)
    }

    /** Whether autoplay suggestions are allowed under the given Media3 [repeatMode]. */
    fun isAllowedForRepeatMode(repeatMode: Int): Boolean =
        repeatMode != Player.REPEAT_MODE_ALL

    /**
     * Whether autoplay should consider fetching similar tracks right now.
     *
     * Explicit radio stations continue themselves through `topUpStation`, so autoplay steps in
     * only when no explicit station is active.
     */
    fun canSuggest(
        enabled: Boolean,
        repeatMode: Int,
        stationActive: Boolean,
        supportsRadio: Boolean,
        currentTrackId: String?,
        suppressedForTrackId: String?,
    ): Boolean {
        if (!enabled || !isAllowedForRepeatMode(repeatMode)) return false
        if (stationActive || !supportsRadio) return false
        if (!isEligibleTrackId(currentTrackId)) return false
        return currentTrackId != suppressedForTrackId
    }

    /**
     * Whether the queue should ask for another batch of similar tracks.
     *
     * Asking when no suggestions exist fills the queue immediately like Spotify, and asking again
     * once fewer than [lookahead] upcoming tracks remain keeps playback continuous.
     */
    fun needsFetch(
        upcomingCount: Int,
        suggestedCount: Int,
        lookahead: Int = AUTOPLAY_LOOKAHEAD,
    ): Boolean = suggestedCount == 0 || upcomingCount < lookahead

    /**
     * Picks the seed track and continuation for the next autoplay batch.
     *
     * When the current track still has an active provider continuation, that continuation is
     * followed. If a track's radio has already been exhausted (no continuation), autoplay drifts
     * to the last eligible upcoming track so the queue keeps discovering new music instead of
     * stopping. Returns null when every candidate has already run out without a continuation.
     */
    fun chooseSeed(
        currentTrackId: String,
        lastUpcomingTrackId: String?,
        seededTrackId: String?,
        continuation: RadioContinuation?,
        dry: Int,
        exhaustedSeeds: Set<String>,
    ): AutoplaySeed? {
        if (seededTrackId == currentTrackId && continuation != null) {
            return AutoplaySeed(
                trackId = currentTrackId,
                continuation = continuation,
                dry = dry,
            )
        }
        if (currentTrackId !in exhaustedSeeds && isEligibleTrackId(currentTrackId)) {
            return AutoplaySeed(trackId = currentTrackId)
        }
        if (
            lastUpcomingTrackId != null &&
            lastUpcomingTrackId != currentTrackId &&
            lastUpcomingTrackId !in exhaustedSeeds &&
            isEligibleTrackId(lastUpcomingTrackId)
        ) {
            return AutoplaySeed(trackId = lastUpcomingTrackId)
        }
        return null
    }
}
