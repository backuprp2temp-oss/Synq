package org.sonora.app.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the counts a detail page shows. */
class DetailFormatTest {
    @Test
    fun `a small count is written out`() {
        assertEquals("42", formatCount(42))
    }

    @Test
    fun `a count in the thousands loses its last digits`() {
        assertEquals("1.5K", formatCount(1_500))
    }

    @Test
    fun `a count in the millions loses its last digits`() {
        assertEquals("2.0M", formatCount(2_000_000))
    }
}
