package org.sonora.app.ui.library

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the reading of a picture the listener chose as a playlist's cover. */
class CoverImagesTest {
    @Test
    fun `a picture is read as the bytes it holds`() {
        val bytes = ByteArray(100) { it.toByte() }

        val read = readCoverBytes(ByteArrayInputStream(bytes))

        assertArrayEquals(bytes, read)
    }

    @Test
    fun `an empty picture is read as no bytes at all`() {
        val read = readCoverBytes(ByteArrayInputStream(ByteArray(0)))

        assertEquals(0, read?.size)
    }

    @Test
    fun `a picture too large to hold is refused`() {
        val bytes = ByteArray(2_048) { it.toByte() }

        val read = readCoverBytes(ByteArrayInputStream(bytes), limit = 1_024)

        assertNull(read)
    }

    @Test
    fun `a picture that cannot be opened is told apart from one too large`() {
        val read = readCoverPicture(open = { throw IOException("no picture here") })

        assertTrue(read is CoverPicture.Unopenable)
    }

    @Test
    fun `a place that holds no picture is told apart from one too large`() {
        val read = readCoverPicture(open = { null })

        assertTrue(read is CoverPicture.Unopenable)
    }

    @Test
    fun `a picture too large to hold is told apart from one that cannot be opened`() {
        val read = readCoverPicture(limit = 1_024) {
            ByteArrayInputStream(ByteArray(2_048))
        }

        assertTrue(read is CoverPicture.TooLarge)
    }

    @Test
    fun `a picture that opens is read as its bytes`() {
        val bytes = ByteArray(8) { it.toByte() }

        val read = readCoverPicture { ByteArrayInputStream(bytes) }

        assertTrue(read is CoverPicture.Bytes)
        assertArrayEquals(bytes, (read as CoverPicture.Bytes).value)
    }
}
