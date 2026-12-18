package org.sonora.app.playback

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AesCtrVorbisCipherTest {
    private val key = ByteArray(16) { (it + 1).toByte() }
    private val baseIv = byteArrayOf(
        0x72, 0xe0.toByte(), 0x67, 0xfb.toByte(),
        0xdd.toByte(), 0xcb.toByte(), 0xcf.toByte(), 0x77,
        0xeb.toByte(), 0xe8.toByte(), 0xbc.toByte(), 0x64,
        0x3f, 0x63, 0x0d, 0x93.toByte(),
    )

    private fun encryptRaw(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(baseIv))
        return cipher.doFinal(plain)
    }

    @Test
    fun decryptsAfterCustomHeaderAndSupportsSeeking() {
        val header = ByteArray(AesCtrVorbisCipher.HEADER_BYTES.toInt()) { 0xAA.toByte() }
        val oggPayload = ("OggS-logical-start-" + "0123456789abcdef".repeat(8)).toByteArray()
        val encrypted = encryptRaw(header + oggPayload)
        val afterHeader = encrypted.copyOfRange(AesCtrVorbisCipher.HEADER_BYTES.toInt(), encrypted.size)

        val decryptor = AesCtrVorbisCipher(key)
        assertEquals(0xa7L, decryptor.headerBytes)
        val decoded = decryptor.feed(afterHeader, afterHeader.size) + decryptor.flush()
        assertArrayEquals(oggPayload, decoded)

        val seekOffset = 25L
        decryptor.seek(seekOffset)
        val slice = encrypted.copyOfRange(
            (AesCtrVorbisCipher.HEADER_BYTES + seekOffset).toInt(),
            encrypted.size,
        )
        val soughtDecoded = decryptor.feed(slice, slice.size) + decryptor.flush()
        assertArrayEquals(oggPayload.copyOfRange(seekOffset.toInt(), oggPayload.size), soughtDecoded)
    }

    @Test
    fun addsBlockOffsetWithCarryToBigEndianCounter() {
        val counter = ByteArray(16) { 0x00 }
        counter[15] = 0xFE.toByte()
        counter[14] = 0x01.toByte()
        val next = AesCtrVorbisCipher.addToCounter(counter, 5L)
        assertEquals(0x02.toByte(), next[14])
        assertEquals(0x03.toByte(), next[15])
    }
}
