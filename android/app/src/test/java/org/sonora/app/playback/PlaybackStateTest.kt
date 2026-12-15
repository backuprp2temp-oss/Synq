package org.sonora.app.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins pure playback state and command rules used by the Android UI. */
class PlaybackStateTest {
    @Test
    fun `repeat mode cycles through off all and one`() {
        assertEquals(PlaybackRepeatMode.ALL, PlaybackRepeatMode.OFF.next())
        assertEquals(PlaybackRepeatMode.ONE, PlaybackRepeatMode.ALL.next())
        assertEquals(PlaybackRepeatMode.OFF, PlaybackRepeatMode.ONE.next())
    }

    @Test
    fun `repeat mode maps to Media3 values`() {
        assertEquals(Player.REPEAT_MODE_OFF, PlaybackRepeatMode.OFF.toMedia3RepeatMode())
        assertEquals(Player.REPEAT_MODE_ALL, PlaybackRepeatMode.ALL.toMedia3RepeatMode())
        assertEquals(Player.REPEAT_MODE_ONE, PlaybackRepeatMode.ONE.toMedia3RepeatMode())
        assertEquals(
            PlaybackRepeatMode.ONE,
            PlaybackRepeatMode.fromMedia3RepeatMode(Player.REPEAT_MODE_ONE),
        )
    }

    @Test
    fun `only natural track transitions end the current track`() {
        assertTrue(
            PlaybackTrackBoundary.isTrackEnd(
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
            ),
        )
        assertTrue(
            PlaybackTrackBoundary.isTrackEnd(
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
            ),
        )
        assertFalse(
            PlaybackTrackBoundary.isTrackEnd(
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK,
            ),
        )
        assertFalse(
            PlaybackTrackBoundary.isTrackEnd(
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
            ),
        )
    }

    @Test
    fun `queue moves stop at both boundaries and never cross the current item`() {
        assertNull(QueueOrder.destination(0, QueueMoveDirection.UP, 3, 0))
        assertNull(QueueOrder.destination(1, QueueMoveDirection.UP, 3, 0))
        assertEquals(1, QueueOrder.destination(2, QueueMoveDirection.UP, 3, 0))
        assertEquals(2, QueueOrder.destination(1, QueueMoveDirection.DOWN, 3, 0))
        assertNull(QueueOrder.destination(2, QueueMoveDirection.DOWN, 3, 0))
        assertNull(QueueOrder.destination(3, QueueMoveDirection.UP, 3, 0))
    }

    @Test
    fun `only rows after the current item can be removed`() {
        assertFalse(QueueOrder.canRemove(0, 0))
        assertFalse(QueueOrder.canRemove(1, 2))
        assertTrue(QueueOrder.canRemove(2, 1))
        assertTrue(QueueOrder.canRemove(3, 1))
    }

    @Test
    fun `queue commands stay separate from public media controls`() {
        val publicActions = PlaybackSessionCommands.publicActions()
        val queueActions = PlaybackSessionCommands.queueActions()

        assertTrue(publicActions.intersect(queueActions.toSet()).isEmpty())
        assertEquals(
            PlaybackSessionCommands.allActions().toSet(),
            publicActions.toSet() + queueActions,
        )
    }

    @Test
    fun `invalid countdown preserves the active timer`() {
        val timer = SleepTimerController { 0L }
        timer.set(SleepTimerMode.END_OF_TRACK)

        val result = runCatching { timer.set(SleepTimerMode.COUNTDOWN, 0) }

        assertTrue(result.isFailure)
        assertEquals(SleepTimerMode.END_OF_TRACK, timer.state().mode)
    }

    @Test
    fun `countdown timer expires at its deadline`() {
        var now = 0L
        val timer = SleepTimerController { now }
        timer.set(SleepTimerMode.COUNTDOWN, 15)

        now = 14 * 60_000L + 59_999L
        assertFalse(timer.tick())
        assertEquals(SleepTimerMode.COUNTDOWN, timer.state().mode)

        now = 15 * 60_000L
        assertTrue(timer.tick())
        assertEquals(SleepTimerMode.OFF, timer.state().mode)
    }

    @Test
    fun `end of track timer only expires at a track boundary`() {
        val timer = SleepTimerController { 0L }
        timer.set(SleepTimerMode.END_OF_TRACK)

        assertFalse(timer.tick())
        assertTrue(timer.trackEnded())
        assertEquals(SleepTimerMode.OFF, timer.state().mode)
    }
}
