package org.sonora.app.playback

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.Track

/** Pins the queue kept across restarts, below the app's private directory. */
class PlaybackQueuePersistenceTest {
    @Test
    fun `a saved queue comes back with its songs and its place`() {
        val fixture = fixture()
        val saved = PlaybackSavedQueue(
            scope = scope(),
            currentOccurrenceId = "occurrence-2",
            positionMillis = 42_000L,
            entries = listOf(
                PlaybackSavedEntry("occurrence-1", Track(id = "track-1", name = "First")),
                PlaybackSavedEntry(
                    "occurrence-2",
                    Track(id = "track-2", name = "Second"),
                    suggested = true,
                ),
            ),
        )

        fixture.persistence.write(saved)
        val read = fixture.persistence.read()

        assertEquals("occurrence-2", read?.currentOccurrenceId)
        assertEquals(42_000L, read?.positionMillis)
        assertEquals(listOf("track-1", "track-2"), read?.entries?.map { it.track.id })
        assertEquals(
            listOf("occurrence-1", "occurrence-2"),
            read?.entries?.map { it.occurrenceId },
        )
        assertEquals(listOf(false, true), read?.entries?.map { it.suggested })
        assertEquals(scope(), read?.scope)
    }

    @Test
    fun `a queue that was never saved reads as none`() {
        assertNull(fixture().persistence.read())
    }

    @Test
    fun `a file that cannot be read reads as none`() {
        val fixture = fixture()
        fixture.file.writeText("not a queue")

        assertNull(fixture.persistence.read())
    }

    @Test
    fun `clearing the saved queue removes it`() {
        val fixture = fixture()
        fixture.persistence.write(
            PlaybackSavedQueue(
                scope = scope(),
                entries = listOf(PlaybackSavedEntry("occurrence-1", Track(id = "track-1"))),
            ),
        )

        fixture.persistence.clear()

        assertNull(fixture.persistence.read())
        assertFalse(fixture.file.exists())
    }

    private fun fixture(): Fixture {
        val directory = Files.createTempDirectory("sonora-queue")
        directory.toFile().deleteOnExit()
        val file = directory.resolve("queue.json").toFile()
        file.deleteOnExit()
        return Fixture(PlaybackQueuePersistence(file), file)
    }

    private fun scope(): ProviderScope = ProviderScope(
        provider = "youtube",
        account = "youtube-guest",
        profile = "guest",
    )

    private data class Fixture(
        val persistence: PlaybackQueuePersistence,
        val file: File,
    )
}
