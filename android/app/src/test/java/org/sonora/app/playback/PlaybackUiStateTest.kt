package org.sonora.app.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the visible state that requires a live Media3 controller. */
class PlaybackUiStateTest {
    @Test
    fun `a disconnected controller clears stale playback controls`() {
        val state = PlaybackUiState(
            connected = true,
            playing = true,
            hasPrevious = true,
            hasNext = true,
        )

        val disconnected = state.withDisconnectedController()

        assertFalse(disconnected.connected)
        assertFalse(disconnected.playing)
        assertFalse(disconnected.hasPrevious)
        assertFalse(disconnected.hasNext)
    }

    @Test
    fun `a disconnected controller keeps the visible queue`() {
        val state = PlaybackUiState(queue = listOf(queueEntry()))

        val disconnected = state.withDisconnectedController()

        assertTrue(disconnected.queue.isNotEmpty())
    }

    private fun queueEntry(): PlaybackQueueEntry = PlaybackQueueEntry(
        occurrenceId = "occurrence-1",
        track = org.sonora.app.core.model.Track(id = "track-1"),
        isCurrent = true,
    )
}
