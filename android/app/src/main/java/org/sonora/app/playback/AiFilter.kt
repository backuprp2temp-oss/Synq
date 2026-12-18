package org.sonora.app.playback

/**
 * Keeps the songs the provider marks as made by AI out of what is still to come.
 *
 * The desktop asks the service once about each song and keeps its answer for the stretch of
 * the queue it has seen, so the filter does the same. A file of the listener's own music and
 * an internet radio station are no song of the provider's, so neither is asked about.
 */
internal class AiFilter {
    /** What the provider said about each song asked about. */
    private val verdicts = mutableMapOf<String, Boolean>()

    /** The queue the provider was last asked about. */
    private var askedRevision = -1L

    /** Whether the last ask failed, which only a change of the queue tries again. */
    private var failed = false

    /**
     * The songs the provider is asked about now.
     *
     * The song that plays stays, so a song started on purpose plays to its end, and only the
     * stretch that is coming up is asked about. A provider that could not answer before is
     * asked again once the queue has moved on.
     */
    fun pending(snapshot: PlaybackQueueSnapshot): List<PlaybackQueueEntry> {
        if (failed && snapshot.revision == askedRevision) return emptyList()
        val current = snapshot.entries.indexOfFirst { entry ->
            entry.occurrenceId == snapshot.currentOccurrenceId
        }
        return snapshot.entries
            .drop(current + 1)
            .filter { entry -> entry.track.id?.let(::isProviderSong) == true }
            .filter { entry -> !verdicts.containsKey(entry.track.id) }
            .take(LOOKAHEAD)
    }

    /**
     * Keeps what the provider said about the songs it was asked about.
     *
     * The songs it marked as made by AI are returned, so the queue can leave them out.
     */
    fun judge(asked: List<PlaybackQueueEntry>, marked: Set<String>): List<PlaybackQueueEntry> {
        val markedEntries = mutableListOf<PlaybackQueueEntry>()
        for (entry in asked) {
            val id = entry.track.id ?: continue
            val isMarked = marked.contains(id)
            verdicts[id] = isMarked
            if (isMarked) markedEntries.add(entry)
        }
        return markedEntries
    }

    /**
     * Remembers that the provider could not answer.
     *
     * The queue is left as it is, since a failed ask is no reason to stop the music, and the
     * provider is asked again once the queue has changed.
     */
    fun markFailed(snapshot: PlaybackQueueSnapshot) {
        failed = true
        askedRevision = snapshot.revision
    }

    /** Forgets what the provider said, which a new provider session makes stale. */
    fun forget() {
        verdicts.clear()
        askedRevision = -1L
        failed = false
    }

    /**
     * Whether the id names a song of the provider's.
     *
     * A file of the listener's own music and an internet radio station carry an id of Sonora's
     * own making, and no provider marks either.
     */
    private fun isProviderSong(id: String): Boolean =
        !id.startsWith(LOCAL_ID_PREFIX) && !id.startsWith(STATION_ID_PREFIX)

    private companion object {
        /** How many of the songs coming up are asked about at a time. */
        const val LOOKAHEAD = 100

        /** The prefix a file of the listener's own music carries. */
        const val LOCAL_ID_PREFIX = "local:"

        /** The prefix an internet radio station carries. */
        const val STATION_ID_PREFIX = "station:"
    }
}
