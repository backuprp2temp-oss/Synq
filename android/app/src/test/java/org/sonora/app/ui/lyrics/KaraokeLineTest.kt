package org.sonora.app.ui.lyrics

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.sonora.app.core.model.LyricsLine
import org.sonora.app.core.model.LyricsWord

/** Pins the colour every word of a worded line is drawn in. */
class KaraokeLineTest {
    private val sung = Color.Red
    private val current = Color.Green
    private val pending = Color.Blue

    private val line = LyricsLine(
        startMs = 1_000L,
        text = "First second",
        words = listOf(
            LyricsWord(startMs = 1_000L, endMs = 2_000L, text = "First"),
            LyricsWord(startMs = 2_000L, endMs = 3_000L, text = "second"),
        ),
    )

    @Test
    fun `a word still to come stays muted`() {
        val text = karaokeLine(line, 500L, true, sung, current, pending)

        assertEquals(2, text.spanStyles.size)
        assertEquals(pending, text.spanStyles[0].item.color)
        assertEquals(pending, text.spanStyles[1].item.color)
    }

    @Test
    fun `the word being sung is the brightest`() {
        val text = karaokeLine(line, 1_500L, true, sung, current, pending)

        assertEquals(current, text.spanStyles[0].item.color)
        assertEquals(pending, text.spanStyles[1].item.color)
    }

    @Test
    fun `a word already sung keeps the sung colour`() {
        val text = karaokeLine(line, 2_500L, true, sung, current, pending)

        assertEquals(sung, text.spanStyles[0].item.color)
        assertEquals(current, text.spanStyles[1].item.color)
    }

    @Test
    fun `a line that is not being sung stays muted whole`() {
        val text = karaokeLine(line, 2_500L, false, sung, current, pending)

        assertEquals(pending, text.spanStyles[0].item.color)
        assertEquals(pending, text.spanStyles[1].item.color)
    }

    @Test
    fun `the words are separated by a space`() {
        assertEquals("First second", karaokeLine(line, 0L, true, sung, current, pending).text)
    }

    @Test
    fun `words that already include whitespace are not double-spaced`() {
        val spaced = LyricsLine(
            startMs = 0L,
            text = "I got this",
            words = listOf(
                LyricsWord(startMs = 0L, endMs = 100L, text = "I "),
                LyricsWord(startMs = 100L, endMs = 200L, text = "got "),
                LyricsWord(startMs = 200L, endMs = 300L, text = "this"),
            ),
        )

        assertEquals("I got this", karaokeLine(spaced, 0L, true, sung, current, pending).text)
    }
}
