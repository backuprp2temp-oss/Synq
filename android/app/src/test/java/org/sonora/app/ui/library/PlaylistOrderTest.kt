package org.sonora.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pins the order a playlist's songs take when one of them moves. */
class PlaylistOrderTest {
    @Test
    fun `moving a song up leaves the others where they were`() {
        val order = playlistOrderAfterMove(listOf("a", "b", "c"), from = 2, to = 1)

        assertEquals(listOf("a", "b", "c"), order?.first)
        assertEquals(listOf("a", "c", "b"), order?.second)
    }

    @Test
    fun `moving a song down leaves the others where they were`() {
        val order = playlistOrderAfterMove(listOf("a", "b", "c"), from = 0, to = 2)

        assertEquals(listOf("a", "b", "c"), order?.first)
        assertEquals(listOf("b", "c", "a"), order?.second)
    }

    @Test
    fun `a move with no place to land changes nothing`() {
        assertNull(playlistOrderAfterMove(listOf("a", "b"), from = 0, to = 0))
        assertNull(playlistOrderAfterMove(listOf("a", "b"), from = 0, to = 2))
        assertNull(playlistOrderAfterMove(listOf("a", "b"), from = -1, to = 1))
    }
}
