package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the names the app gives the encodings a provider serves. */
class StreamFormatTest {
    @Test
    fun `an AAC codec is named by the encoding it is`() {
        assertEquals("AAC", StreamFormat.codecName("mp4a.40.5"))
        assertEquals("AAC", StreamFormat.codecName("mp4a.40.2"))
    }

    @Test
    fun `the other common codecs keep their names`() {
        assertEquals("Opus", StreamFormat.codecName("opus"))
        assertEquals("Vorbis", StreamFormat.codecName("vorbis"))
        assertEquals("FLAC", StreamFormat.codecName("flac"))
        assertEquals("MP3", StreamFormat.codecName("mp3"))
    }

    @Test
    fun `a codec with no name of its own keeps the one the provider gave`() {
        assertEquals("WAV", StreamFormat.codecName("wav"))
    }

    @Test
    fun `a codec with nothing in it has no name`() {
        assertEquals("", StreamFormat.codecName("   "))
    }
}
