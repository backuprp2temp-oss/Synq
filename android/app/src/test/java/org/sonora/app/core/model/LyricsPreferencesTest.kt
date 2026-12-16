package org.sonora.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the lyrics settings the app sends to the native core. */
class LyricsPreferencesTest {
    @Test
    fun `the sources are asked in the order the listener prefers them`() {
        val preferences = LyricsPreferences(
            order = listOf(LyricsSource.LRCLIB, LyricsSource.UNISON),
            enabledSources = setOf(LyricsSource.LRCLIB, LyricsSource.UNISON),
        )

        assertEquals(listOf("LrcLib", "Unison"), preferences.request.sources)
    }

    @Test
    fun `a source the listener turned off is left out`() {
        val preferences = LyricsPreferences(
            order = listOf(LyricsSource.UNISON, LyricsSource.LRCLIB),
            enabledSources = setOf(LyricsSource.LRCLIB),
        )

        assertEquals(listOf("LrcLib"), preferences.request.sources)
    }

    @Test
    fun `the writing systems are the ones the listener picked`() {
        val preferences = LyricsPreferences(
            romanized = true,
            scripts = setOf(WritingSystem.KOREAN, WritingSystem.OTHER),
        )

        assertTrue(preferences.request.romanized)
        assertEquals(setOf("korean", "other"), preferences.request.scripts.toSet())
    }

    @Test
    fun `a source moved up lands one place higher`() {
        val preferences = LyricsPreferences().moved(LyricsSource.LRCLIB, -1)

        assertEquals(
            listOf(LyricsSource.UNISON, LyricsSource.APPLE_MUSIC, LyricsSource.LRCLIB, LyricsSource.YOUTUBE_MUSIC),
            preferences.order,
        )
    }

    @Test
    fun `a source moved past the end stays where it is`() {
        val preferences = LyricsPreferences().moved(LyricsSource.LRCLIB, 1)

        assertEquals(LyricsSource.DEFAULT_ORDER, preferences.order)
    }

    @Test
    fun `the sources the app knows come first when the order is read back`() {
        val order = LyricsPreferences.orderOf(
            listOf(LyricsSource.LRCLIB, LyricsSource.YOUTUBE_MUSIC),
        )

        assertEquals(
            listOf(LyricsSource.YOUTUBE_MUSIC, LyricsSource.LRCLIB),
            order,
        )
    }
}
