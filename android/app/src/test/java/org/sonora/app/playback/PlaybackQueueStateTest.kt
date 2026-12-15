package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ProviderScope

/** Pins snapshot ordering and idempotent queue-operation bookkeeping. */
class PlaybackQueueStateTest {
    @Test
    fun `a late snapshot from the previous provider session is rejected`() {
        val tracker = PlaybackQueueSnapshotTracker()
        val oldOwner = owner(epoch = 1L)
        val currentOwner = owner(epoch = 2L)

        val accepted = tracker.accept(
            snapshot(generation = 4L, revision = 9L, owner = oldOwner),
            currentOwner,
        )

        assertFalse(accepted)
        assertEquals(PlaybackQueueSnapshot(), tracker.current)
    }

    @Test
    fun `an older service generation cannot replace a newer snapshot`() {
        val tracker = PlaybackQueueSnapshotTracker()
        val currentOwner = owner(epoch = 1L)
        assertTrue(
            tracker.accept(
                snapshot(generation = 5L, revision = 2L, owner = currentOwner),
                currentOwner,
            ),
        )

        val accepted = tracker.accept(
            snapshot(generation = 4L, revision = 20L, owner = currentOwner),
            currentOwner,
        )

        assertFalse(accepted)
        assertEquals(5L, tracker.current.generation)
        assertEquals(2L, tracker.current.revision)
    }

    @Test
    fun `an older revision cannot replace a newer snapshot`() {
        val tracker = PlaybackQueueSnapshotTracker()
        val currentOwner = owner(epoch = 1L)
        assertTrue(
            tracker.accept(
                snapshot(generation = 5L, revision = 8L, owner = currentOwner),
                currentOwner,
            ),
        )

        val accepted = tracker.accept(
            snapshot(generation = 5L, revision = 7L, owner = currentOwner),
            currentOwner,
        )

        assertFalse(accepted)
        assertEquals(8L, tracker.current.revision)
    }

    @Test
    fun `a completed operation is returned without running it twice`() {
        val ledger = PlaybackOperationLedger()
        val owner = owner(epoch = 1L)
        val completed = snapshot(generation = 1L, revision = 2L, owner = owner)

        assertNull(ledger.completed(owner, "operation-1"))
        ledger.remember(owner, "operation-1", completed)

        assertEquals(completed, ledger.completed(owner, "operation-1"))
    }

    @Test
    fun `an operation id cannot cross a queue owner boundary`() {
        val ledger = PlaybackOperationLedger()
        val firstOwner = owner(epoch = 1L)
        val secondOwner = owner(epoch = 2L)
        val first = snapshot(generation = 1L, revision = 2L, owner = firstOwner)

        ledger.remember(firstOwner, "operation-1", first)

        assertNull(ledger.completed(secondOwner, "operation-1"))
    }

    private fun owner(epoch: Long): PlaybackQueueOwner = PlaybackQueueOwner(
        scope = ProviderScope(
            provider = "youtube",
            account = "youtube-guest",
            profile = "guest",
        ),
        epoch = epoch,
    )

    private fun snapshot(
        generation: Long,
        revision: Long,
        owner: PlaybackQueueOwner,
    ): PlaybackQueueSnapshot = PlaybackQueueSnapshot(
        generation = generation,
        revision = revision,
        owner = owner,
    )
}
