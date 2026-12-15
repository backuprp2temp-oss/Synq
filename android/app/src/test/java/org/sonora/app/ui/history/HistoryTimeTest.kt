package org.sonora.app.ui.history

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Pins how the listening history shows the time of a play. */
class HistoryTimeTest {
    @Test
    fun `a play without a time shows none`() {
        assertNull(playedAtLabel(null))
    }

    @Test
    fun `a play made now shows its hour`() {
        val label = playedAtLabel(Instant.now().epochSecond)

        assertNotNull(label)
        assertTrue(
            "Unexpected label: $label",
            label!!.matches(Regex("""(\d{2}:\d{2}|\d{1,2} [A-Za-z]{3})""")),
        )
    }
}
