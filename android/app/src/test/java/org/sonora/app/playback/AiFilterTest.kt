package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Track

/**
 * Pins the rule the queue follows when the provider marks songs as made by AI.
 *
 * The song that plays stays, the songs coming up are asked about once, and a file of the
 * listener's own music is no song of the provider's, so it is never asked about.
 */
class AiFilterTest {
    private fun entry(occurrenceId: String, id: String): PlaybackQueueEntry =
        PlaybackQueueEntry(
            occurrenceId = occurrenceId,
            track = Track(id = id, name = "Song $id"),
        )

    private fun snapshot(
        revision: Long = 1L,
        current: String? = "occurrence-1",
        entries: List<PlaybackQueueEntry>,
    ): PlaybackQueueSnapshot = PlaybackQueueSnapshot(
        revision = revision,
        currentOccurrenceId = current,
        entries = entries,
    )

    @Test
    fun theSongThatPlaysIsLeftAlone() {
        val filter = AiFilter()
        val queue = snapshot(
            entries = listOf(
                entry("occurrence-1", "track-1"),
                entry("occurrence-2", "track-2"),
            ),
        )

        val asked = filter.pending(queue)

        assertEquals(listOf("track-2"), asked.map { it.track.id })
    }

    @Test
    fun aSongIsAskedAboutOnlyOnce() {
        val filter = AiFilter()
        val queue = snapshot(
            entries = listOf(
                entry("occurrence-1", "track-1"),
                entry("occurrence-2", "track-2"),
            ),
        )

        filter.judge(filter.pending(queue), setOf("track-2"))

        assertTrue(filter.pending(queue).isEmpty())
    }

    @Test
    fun theSongsTheProviderMarksAreNamed() {
        val filter = AiFilter()
        val queue = snapshot(
            entries = listOf(
                entry("occurrence-1", "track-1"),
                entry("occurrence-2", "track-2"),
                entry("occurrence-3", "track-3"),
            ),
        )

        val marked = filter.judge(filter.pending(queue), setOf("track-2"))

        assertEquals(listOf("occurrence-2"), marked.map { it.occurrenceId })
    }

    @Test
    fun aFileOfTheListenerIsNeverAskedAbout() {
        val filter = AiFilter()
        val queue = snapshot(
            current = null,
            entries = listOf(
                entry("occurrence-1", "local:content://media/external/audio/media/1"),
                entry("occurrence-2", "station:https://radio.example.test/stream"),
                entry("occurrence-3", "track-3"),
            ),
        )

        val asked = filter.pending(queue)

        assertEquals(listOf("track-3"), asked.map { it.track.id })
    }

    @Test
    fun aProviderThatCouldNotAnswerIsAskedAgainOnceTheQueueMovesOn() {
        val filter = AiFilter()
        val queue = snapshot(
            entries = listOf(
                entry("occurrence-1", "track-1"),
                entry("occurrence-2", "track-2"),
            ),
        )

        filter.markFailed(queue)

        assertTrue(filter.pending(queue).isEmpty())
        assertEquals(
            listOf("track-2"),
            filter.pending(queue.copy(revision = 2L)).map { it.track.id },
        )
    }

    @Test
    fun aNewProviderSessionMakesTheAnswersStale() {
        val filter = AiFilter()
        val queue = snapshot(
            entries = listOf(
                entry("occurrence-1", "track-1"),
                entry("occurrence-2", "track-2"),
            ),
        )

        filter.judge(filter.pending(queue), setOf("track-2"))
        filter.forget()

        assertEquals(listOf("track-2"), filter.pending(queue).map { it.track.id })
    }
}
