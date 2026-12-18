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
            listOf(
                LyricsSource.UNISON,
                LyricsSource.APPLE_MUSIC,
                LyricsSource.LRCLIB,
                LyricsSource.YOUTUBE_MUSIC,
                LyricsSource.KUGOU,
                LyricsSource.NETEASE,
            ),
            preferences.order,
        )
    }

    @Test
    fun `a source moved past the end stays where it is`() {
        val preferences = LyricsPreferences().moved(LyricsSource.NETEASE, 1)

        assertEquals(LyricsSource.DEFAULT_ORDER, preferences.order)
    }

    @Test
    fun `the two last sources start switched off but keep their place`() {
        val preferences = LyricsPreferences()

        assertEquals(
            listOf("Unison", "Apple Music", "YouTube Music", "LrcLib"),
            preferences.request.sources,
        )
        assertEquals(
            listOf(
                LyricsSource.UNISON,
                LyricsSource.APPLE_MUSIC,
                LyricsSource.YOUTUBE_MUSIC,
                LyricsSource.LRCLIB,
                LyricsSource.KUGOU,
                LyricsSource.NETEASE,
            ),
            preferences.order,
        )
    }

    @Test
    fun `a listener who turned every source off asks for none`() {
        val preferences = LyricsPreferences(enabledSources = emptySet())

        assertTrue(preferences.request.sources.isEmpty())
    }

    @Test
    fun `a source turned on keeps the place it was given`() {
        val preferences = LyricsPreferences(
            enabledSources = LyricsSource.DEFAULT_ENABLED + LyricsSource.NETEASE,
        )

        assertEquals("NetEase", preferences.request.sources.last())
    }

    @Test
    fun `the order the listener saved is kept when it is read back`() {
        val order = LyricsPreferences.orderOf(
            listOf(LyricsSource.LRCLIB, LyricsSource.YOUTUBE_MUSIC),
        )

        assertEquals(
            listOf(
                LyricsSource.LRCLIB,
                LyricsSource.KUGOU,
                LyricsSource.NETEASE,
                LyricsSource.YOUTUBE_MUSIC,
                LyricsSource.UNISON,
                LyricsSource.APPLE_MUSIC,
            ),
            order,
        )
    }

    @Test
    fun `a source added since the order was saved lands where a fresh install has it`() {
        val order = LyricsPreferences.orderOf(
            listOf(
                LyricsSource.UNISON,
                LyricsSource.APPLE_MUSIC,
                LyricsSource.YOUTUBE_MUSIC,
                LyricsSource.LRCLIB,
            ),
        )

        assertEquals(LyricsSource.DEFAULT_ORDER, order)
    }
}
