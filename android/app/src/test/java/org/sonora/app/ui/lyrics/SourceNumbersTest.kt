package org.sonora.app.ui.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test
import org.sonora.app.core.model.LyricsCredit
import org.sonora.app.core.model.LyricsHit

/** Pins how the sheets of one source are told apart. */
class SourceNumbersTest {
    @Test
    fun `a source that answered once is not numbered`() {
        val hits = listOf(
            LyricsHit(source = "Unison"),
            LyricsHit(source = "LrcLib"),
        )

        assertEquals(listOf(1, 1), sourceNumbers(hits))
    }

    @Test
    fun `two sheets of one source are numbered in the order they came`() {
        val hits = listOf(
            LyricsHit(source = "Kugou"),
            LyricsHit(source = "Unison"),
            LyricsHit(source = "Kugou"),
        )

        assertEquals(listOf(1, 1, 2), sourceNumbers(hits))
    }

    @Test
    fun `the name a sheet is credited to is the name it is numbered by`() {
        val hits = listOf(
            LyricsHit(source = "Unison", credit = LyricsCredit(name = "Unison")),
            LyricsHit(source = "Unison", credit = LyricsCredit(name = "Unison")),
        )

        assertEquals(listOf(1, 2), sourceNumbers(hits))
    }
}
