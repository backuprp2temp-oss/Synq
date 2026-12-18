package org.sonora.app.ui.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the way a downloaded song's size is read. */
class DownloadSizeTest {
    @Test
    fun aSmallSongIsReadInBytes() {
        assertEquals(512.0 to DownloadSizeUnit.BYTES, downloadSize(512))
    }

    @Test
    fun aSongOfSomeKilobytesIsReadInKilobytes() {
        assertEquals(2.0 to DownloadSizeUnit.KILOBYTES, downloadSize(2 * 1024))
    }

    @Test
    fun aSongOfSomeMegabytesIsReadInMegabytes() {
        assertEquals(3.0 to DownloadSizeUnit.MEGABYTES, downloadSize(3 * 1024 * 1024))
    }

    @Test
    fun aSongOfSomeGigabytesIsReadInGigabytes() {
        assertEquals(1.0 to DownloadSizeUnit.GIGABYTES, downloadSize(1024L * 1024 * 1024))
    }

    @Test
    fun aWholeSizeKeepsItsShape() {
        assertEquals("3", downloadSizeValue(3.0))
        assertEquals("0", downloadSizeValue(0.0))
    }

    @Test
    fun aFractionKeepsOneDigit() {
        assertEquals("1.5", downloadSizeValue(1.5))
    }
}
