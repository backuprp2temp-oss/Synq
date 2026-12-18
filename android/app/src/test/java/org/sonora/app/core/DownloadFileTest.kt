package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the names the downloaded songs are kept under. */
class DownloadFileTest {
    @Test
    fun theNameOfTheSongIsInTheFileName() {
        val name = downloadFileName("Abbey Road", "audio/mpeg", "https://example.test/one", "track-1")

        assertTrue(name.startsWith("Abbey Road-"))
        assertTrue(name.endsWith(".mp3"))
    }

    @Test
    fun twoSongsOfTheSameNameAreKeptInTwoFiles() {
        val first = downloadFileName("Abbey Road", "audio/mpeg", "https://example.test/one", "track-1")
        val second = downloadFileName("Abbey Road", "audio/mpeg", "https://example.test/two", "track-2")

        assertNotEquals(first, second)
    }

    @Test
    fun theLettersAFileSystemDoesNotTakeAreReplaced() {
        val name = downloadFileName("AC/DC: Back in Black?", "audio/mpeg", "https://example.test", "track-1")

        assertEquals(name.indexOf('/'), -1)
        assertEquals(name.indexOf(':'), -1)
        assertEquals(name.indexOf('?'), -1)
    }

    @Test
    fun aSongWithoutANameStillHasAFile() {
        val name = downloadFileName("   ", "audio/mpeg", "https://example.test", "track-1")

        assertTrue(name.startsWith("song-"))
    }

    @Test
    fun theShapeOfTheBodyIsTheShapeOfTheFile() {
        assertEquals("mp3", downloadExtension("audio/mpeg", "https://example.test/one"))
        assertEquals("m4a", downloadExtension("audio/mp4", "https://example.test/one"))
        assertEquals("flac", downloadExtension("audio/flac", "https://example.test/one"))
        assertEquals("ogg", downloadExtension("audio/ogg; codecs=opus", "https://example.test/one"))
    }

    @Test
    fun theAddressOfTheBodySaysItsShapeWhenTheProviderDoesNot() {
        assertEquals("m4a", downloadExtension(null, "https://example.test/one.m4a?signature=a"))
        assertEquals("mp3", downloadExtension(null, "https://example.test/one.mp3"))
    }

    @Test
    fun anAddressWithoutAShapeKeepsTheDefault() {
        assertEquals("audio", downloadExtension(null, "https://example.test/stream"))
        assertEquals("audio", downloadExtension(null, "https://example.test/stream?token=a"))
    }

    @Test
    fun oneAccountKeepsItsSongsUnderAFolderOfItsOwn() {
        val first = scopeFolder("youtube:account-one:profile-one")
        val second = scopeFolder("youtube:account-two:profile-one")

        assertNotEquals(first, second)
        assertEquals(64, first.length)
    }

    @Test
    fun theFolderDoesNotSayWhichAccountItBelongsTo() {
        val folder = scopeFolder("youtube:account-one:profile-one")

        assertEquals(-1, folder.indexOf("youtube"))
        assertEquals(-1, folder.indexOf("account-one"))
    }
}
