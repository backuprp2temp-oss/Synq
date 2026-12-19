package org.sonora.app.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ScrobbleEvent
import org.sonora.app.core.model.Track

/** Pins the rule the player follows when it tells the core what is playing. */
class ScrobbleReporterTest {
    private val events = mutableListOf<ScrobbleEvent>()

    private fun reporter() = ScrobbleReporter { event -> events += event }

    private fun song(id: String = "track-1"): Track = Track(
        id = id,
        name = "A song",
        artists = listOf("An artist"),
        durationMs = 180_000,
    )

    @Test
    fun `a song is counted once, however often it is resumed`() = runBlocking {
        val reporter = reporter()

        reporter.begin(song(), 0, false, false)
        reporter.begin(song(), 1_000, false, false)
        reporter.flush()

        assertEquals(1, events.size)
        val begin = events.first()
        assertTrue(begin is ScrobbleEvent.Begin)
        assertEquals(0L, (begin as ScrobbleEvent.Begin).positionMs)
    }

    @Test
    fun `a song that began halfway through says where it stands`() = runBlocking {
        val reporter = reporter()

        reporter.begin(song(), 42_000, true, true)
        reporter.flush()

        val begin = events.first()
        assertTrue(begin is ScrobbleEvent.Begin)
        val begun = begin as ScrobbleEvent.Begin
        assertEquals(42_000L, begun.positionMs)
        assertTrue(begun.shuffle)
        assertTrue(begun.muted)
    }

    @Test
    fun `a song with no id is not counted at all`() = runBlocking {
        val reporter = reporter()

        reporter.begin(Track(name = "A song"), 0, false, false)
        reporter.flush()

        assertTrue(events.isEmpty())
    }

    @Test
    fun `a play that ends says whether the listener moved on`() = runBlocking {
        val reporter = reporter()

        reporter.begin(song(), 0, false, false)
        reporter.end(skipped = true)
        reporter.flush()

        assertEquals(2, events.size)
        val end = events.last()
        assertTrue(end is ScrobbleEvent.End)
        assertTrue((end as ScrobbleEvent.End).skipped)
    }

    @Test
    fun `a play that ended is not ended twice`() = runBlocking {
        val reporter = reporter()

        reporter.begin(song(), 0, false, false)
        reporter.end(skipped = false)
        reporter.end(skipped = false)
        reporter.flush()

        assertEquals(2, events.size)
    }

    @Test
    fun `nothing is told about a play that never began`() = runBlocking {
        val reporter = reporter()

        reporter.moved(playing = true, position = 1_000)
        reporter.tick(2_000)
        reporter.end(skipped = false)
        reporter.flush()

        assertTrue(events.isEmpty())
    }

    @Test
    fun `the events reach the core in the order the player made them`() = runBlocking {
        val reporter = reporter()

        reporter.begin(song(), 0, false, false)
        reporter.tick(10_000)
        reporter.moved(playing = false, position = 12_000)
        reporter.end(skipped = false)
        reporter.flush()

        assertEquals(4, events.size)
        assertTrue(events[0] is ScrobbleEvent.Begin)
        assertTrue(events[1] is ScrobbleEvent.Tick)
        assertTrue(events[2] is ScrobbleEvent.Moved)
        assertTrue(events[3] is ScrobbleEvent.End)
    }

    @Test
    fun `a single failed event does not stop subsequent events from being delivered`() = runBlocking {
        val delivered = mutableListOf<ScrobbleEvent>()
        val errors = mutableListOf<Exception>()
        var attempts = 0
        val reporter = ScrobbleReporter(
            send = { event ->
                attempts += 1
                if (attempts == 1) {
                    throw IllegalStateException("boom")
                }
                delivered += event
            },
            onError = { _, error -> errors += error },
        )

        reporter.begin(song(), 0, false, false)
        reporter.end(skipped = false)
        reporter.flush()

        assertEquals(1, errors.size)
        assertEquals(1, delivered.size)
        assertTrue(delivered.single() is ScrobbleEvent.End)
    }
}
