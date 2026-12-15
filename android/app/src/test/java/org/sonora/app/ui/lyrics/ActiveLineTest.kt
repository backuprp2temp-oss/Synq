package org.sonora.app.ui.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.LyricsLine

/** Pins which line of a timed sheet the song is on. */
class ActiveLineTest {
    @Test
    fun `no line is lit before the first one starts`() {
        val lines = listOf(
            LyricsLine(startMs = 1_000L, text = "First"),
            LyricsLine(startMs = 5_000L, text = "Second"),
        )

        assertNull(activeLine(lines, 0L))
        assertNull(activeLine(lines, 999L))
    }

    @Test
    fun `the line being sung is the one that started last`() {
        val lines = listOf(
            LyricsLine(startMs = 1_000L, text = "First"),
            LyricsLine(startMs = 5_000L, text = "Second"),
        )

        assertEquals(0, activeLine(lines, 1_000L))
        assertEquals(0, activeLine(lines, 4_999L))
        assertEquals(1, activeLine(lines, 5_000L))
    }

    @Test
    fun `a gap between two lines leaves the last one lit`() {
        val lines = listOf(
            LyricsLine(startMs = 1_000L, endMs = 2_000L, text = "First"),
            LyricsLine(startMs = 5_000L, endMs = 6_000L, text = "Second"),
        )

        assertEquals(0, activeLine(lines, 3_000L))
    }
}
