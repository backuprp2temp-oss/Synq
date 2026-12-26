package org.sonora.app.playback

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.Track

/**
 * Seeks over the sections of a song that are not music, such as a sponsor read.
 *
 * The sections come from the provider, so the controller asks for the ones of the song that is
 * playing and seeks over them while it plays. A section is sought over once for the song it
 * belongs to, and only when the song is the recording the section was marked on.
 */
class SkipSegmentController(
    private val scope: CoroutineScope,
    private val lookup: suspend (Track) -> List<SkipSegment>,
    private val onRead: () -> Unit = {},
) {
    /** The song the sections belong to. */
    private var trackId: String? = null

    /** The length of that song, which the sections are checked against. */
    private var durationMs: Long = 0

    /** The sections of that song. */
    private var segments: List<SkipSegment> = emptyList()

    /** The section the last seek went over, so it is not sought over twice. */
    private var skipped: Int? = null

    /** Whether the sections of the song have been read. */
    private var read = false

    /** The lookup in flight, so a new song replaces the old one. */
    private var lookupJob: Job? = null

    /** Starts the lookup for one song. */
    fun start(track: Track) {
        val id = track.id ?: return
        if (trackId == id && (read || lookupJob?.isActive == true)) return
        trackId = id
        durationMs = track.durationMillis
        segments = emptyList()
        skipped = null
        read = false
        lookupJob?.cancel()
        lookupJob = scope.launch {
            val found = try {
                lookup(track)
            } catch (error: Exception) {
                Log.w("playback", "Cannot read the sections that are not music", error)
                return@launch
            }
            // The listener may have moved on while the lookup was on its way.
            if (trackId != id) return@launch
            segments = found
            read = true
            onRead()
        }
    }

    /** Forgets the sections of the song that was playing. */
    fun clear() {
        trackId = null
        durationMs = 0
        segments = emptyList()
        skipped = null
        read = false
        lookupJob?.cancel()
        lookupJob = null
    }

    /**
     * The sections of the song that is playing, as the player draws them.
     *
     * Only the sections marked on the recording that is playing are kept, and sections that
     * touch or overlap are joined into one stretch, so the player draws what it seeks over.
     */
    fun ranges(): List<SkipSegment> {
        val joined = mutableListOf<SkipSegment>()
        for (segment in segments) {
            if (!segment.matchesDuration(durationMs)) continue
            val last = joined.lastOrNull()
            if (last != null && segment.startMs <= last.endMs) {
                joined[joined.lastIndex] = last.copy(endMs = maxOf(last.endMs, segment.endMs))
            } else {
                joined += segment
            }
        }
        return joined
    }

    /**
     * The position to seek to, when the song is playing inside a section.
     *
     * The position is given in milliseconds from the start of the song. A null answer means the
     * song plays as it is.
     */
    fun seekTarget(positionMs: Long): Long? {
        val index = segments.indexOfFirst { segment ->
            segment.matchesDuration(durationMs) && segment.contains(positionMs)
        }
        if (index < 0) return null
        if (skipped == index) return null
        skipped = index
        return endOf(segments, index)
    }

    /**
     * Where the section at [index] ends, with the sections that touch it joined to it.
     *
     * Sections that touch or overlap are one stretch of non-music, so the seek goes past all of
     * them at once, and never past the end of the song.
     */
    private fun endOf(segments: List<SkipSegment>, index: Int): Long {
        var end = segments[index].endMs
        for (next in segments.drop(index + 1)) {
            if (next.startMs > end) break
            if (next.matchesDuration(durationMs)) {
                end = maxOf(end, next.endMs)
            }
        }
        return if (durationMs > 0) minOf(end, durationMs) else end
    }
}
