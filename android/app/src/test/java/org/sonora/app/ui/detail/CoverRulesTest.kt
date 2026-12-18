package org.sonora.app.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins what the app does with a public cover once the core has answered. */
class CoverRulesTest {
    @Test
    fun `a catalogue with no cover for the song says so`() {
        assertEquals(CoverState.NotFound, coverFound(null))
        assertEquals(CoverState.NotFound, coverFound(""))
    }

    @Test
    fun `a cover found by name is one that stays`() {
        val cover = coverFound("https://cdn.example.com/cover.jpg")

        assertEquals(
            CoverState.Found("https://cdn.example.com/cover.jpg", temporary = false),
            cover,
        )
        assertTrue(mayKeep(cover))
    }

    @Test
    fun `an uploaded cover lives for a few hours only, so it is not kept`() {
        val cover = CoverState.Found("https://covers.example.com/abc.jpg", temporary = true)

        assertFalse(mayKeep(cover))
    }

    @Test
    fun `nothing is kept before a cover was found`() {
        assertFalse(mayKeep(CoverState.Idle))
        assertFalse(mayKeep(CoverState.Busy))
        assertFalse(mayKeep(CoverState.NotFound))
        assertFalse(mayKeep(CoverState.Failed(upload = true)))
    }
}
