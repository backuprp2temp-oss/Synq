package org.sonora.app.playback

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the decryption of the striped body one provider serves. */
class StripeCipherTest {
    private val key = "0123456789abcdef".toByteArray(Charsets.US_ASCII)

    /** The bytes of a body, which differ from block to block. */
    private fun plain(size: Int): ByteArray = ByteArray(size) { at ->
        ((at * 31 + at / StripeCipher.BLOCK * 7) and 0xff).toByte()
    }

    /** The body as the provider sends it: every third block encrypted. */
    private fun striped(bytes: ByteArray): ByteArray {
        val file = bytes.copyOf()
        var block = 0
        var at = 0
        while (at + StripeCipher.BLOCK <= file.size) {
            if (block % StripeCipher.STRIPE == 0) {
                val cipher = Cipher.getInstance("Blowfish/CBC/NoPadding")
                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    SecretKeySpec(key, "Blowfish"),
                    IvParameterSpec(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)),
                )
                val encrypted = cipher.doFinal(file.copyOfRange(at, at + StripeCipher.BLOCK))
                System.arraycopy(encrypted, 0, file, at, StripeCipher.BLOCK)
            }
            block += 1
            at += StripeCipher.BLOCK
        }
        return file
    }

    /** Feeds the body in uneven chunks, as a download hands them over. */
    private fun decrypt(bytes: ByteArray): ByteArray {
        val cipher = StripeCipher(key)
        val out = java.io.ByteArrayOutputStream()
        var at = 0
        while (at < bytes.size) {
            val chunk = bytes.copyOfRange(at, minOf(at + 1500, bytes.size))
            out.write(cipher.feed(chunk, chunk.size))
            at += chunk.size
        }
        out.write(cipher.flush())
        return out.toByteArray()
    }

    @Test
    fun `a striped body is read as the audio it carries`() {
        val audio = plain(7 * StripeCipher.BLOCK + 777)

        val read = decrypt(striped(audio))

        assertArrayEquals(audio, read)
    }

    @Test
    fun `a body that is not whole keeps its tail`() {
        val audio = plain(100)

        val read = decrypt(striped(audio))

        assertEquals(audio.size, read.size)
        assertArrayEquals(audio, read)
    }

    @Test
    fun `seeking inside an encrypted block aligns to block boundary and skips prefix`() {
        val audio = plain(7 * StripeCipher.BLOCK + 777)
        val encrypted = striped(audio)
        val seekPos = 3 * StripeCipher.BLOCK + 123
        val cipher = StripeCipher(key)
        val rawStart = cipher.prepareSeek(seekPos.toLong()).toInt()

        assertEquals(3 * StripeCipher.BLOCK, rawStart)
        val out = java.io.ByteArrayOutputStream()
        out.write(cipher.feed(encrypted.copyOfRange(rawStart, encrypted.size), encrypted.size - rawStart))
        out.write(cipher.flush())

        assertArrayEquals(audio.copyOfRange(seekPos, audio.size), out.toByteArray())
    }

    @Test
    fun `seeking inside the trailing partial block keeps only the suffix`() {
        val audio = plain(3 * StripeCipher.BLOCK + 500)
        val encrypted = striped(audio)
        val seekPos = 3 * StripeCipher.BLOCK + 200
        val cipher = StripeCipher(key)
        val rawStart = cipher.prepareSeek(seekPos.toLong()).toInt()

        val out = java.io.ByteArrayOutputStream()
        out.write(cipher.feed(encrypted.copyOfRange(rawStart, encrypted.size), encrypted.size - rawStart))
        out.write(cipher.flush())

        assertArrayEquals(audio.copyOfRange(seekPos, audio.size), out.toByteArray())
    }
}
