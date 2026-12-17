package org.sonora.app.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Decrypts the stripes of one body as it arrives.
 *
 * Deezer splits its streams into blocks of [BLOCK] bytes and encrypts every third one, each
 * block starting its own cipher chain from the same initialization vector. A block that is not
 * whole is never encrypted, so it waits for the rest of it.
 */
internal class StripeCipher(key: ByteArray) {
    companion object {
        /** The size of one block of the body. */
        const val BLOCK: Int = 2048

        /** Every third block is encrypted. */
        const val STRIPE: Int = 3

        /** The fixed initialization vector every encrypted block starts from. */
        private val IV = byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
    }

    private val secret = SecretKeySpec(key, "Blowfish")
    private val pending = ByteArrayOutputStream()
    private var blocks: Long = 0

    /** Decrypts every whole block of the chunk and answers with what is in the clear. */
    fun feed(chunk: ByteArray, length: Int): ByteArray {
        pending.write(chunk, 0, length)
        val whole = pending.size() - pending.size() % BLOCK
        if (whole == 0) return ByteArray(0)
        val buffer = pending.toByteArray()
        val out = ByteArray(whole)
        var at = 0
        while (at < whole) {
            val block = buffer.copyOfRange(at, at + BLOCK)
            if (blocks % STRIPE == 0L) {
                System.arraycopy(decrypt(block), 0, out, at, BLOCK)
            } else {
                System.arraycopy(block, 0, out, at, BLOCK)
            }
            at += BLOCK
            blocks += 1
        }
        pending.reset()
        pending.write(buffer, whole, buffer.size - whole)
        return out
    }

    /** The tail of the body, which is a partial block and never encrypted. */
    fun flush(): ByteArray {
        val tail = pending.toByteArray()
        pending.reset()
        return tail
    }

    /** Decrypts one whole block, which starts its own cipher chain. */
    private fun decrypt(block: ByteArray): ByteArray {
        val cipher = cipher()
        cipher.init(Cipher.DECRYPT_MODE, secret, IvParameterSpec(IV))
        return cipher.doFinal(block)
    }

    /** The Blowfish cipher of the scheme, which the platform carries. */
    private fun cipher(): Cipher = try {
        Cipher.getInstance("Blowfish/CBC/NoPadding")
    } catch (missing: Exception) {
        // The platform's own provider may not carry Blowfish, while the one it ships does.
        Cipher.getInstance("Blowfish/CBC/NoPadding", "BC")
    }
}

/**
 * Reads a body that arrives encrypted as if it were plain.
 *
 * The player only ever sees the audio, so the stripes are decrypted here as the body lands.
 */
@UnstableApi
internal class EncryptedDataSource(
    private val upstream: DataSource,
    private val cipher: StripeCipher,
) : DataSource {
    private var plain = ByteArray(0)
    private var at = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        plain = ByteArray(0)
        at = 0
        opened = true
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!opened) throw IOException("The encrypted source is not open")
        if (at >= plain.size && !fill()) return END_OF_INPUT
        val count = minOf(length, plain.size - at)
        System.arraycopy(plain, at, buffer, offset, count)
        at += count
        return count
    }

    override fun close() {
        opened = false
        plain = ByteArray(0)
        at = 0
        upstream.close()
    }

    override fun getUri() = upstream.uri

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    /** Reads more of the body and decrypts what whole blocks it holds. */
    private fun fill(): Boolean {
        while (true) {
            val chunk = ByteArray(READ_CHUNK)
            val read = upstream.read(chunk, 0, chunk.size)
            if (read == END_OF_INPUT) {
                plain = cipher.flush()
                at = 0
                return plain.isNotEmpty()
            }
            if (read <= 0) continue
            val decrypted = cipher.feed(chunk, read)
            if (decrypted.isNotEmpty()) {
                plain = decrypted
                at = 0
                return true
            }
            // The chunk held no whole block, so more of the body is needed.
        }
    }

    companion object {
        /** The end of the body, as the player reads it. */
        private const val END_OF_INPUT: Int = -1

        /** How much of the body is read at a time. */
        private const val READ_CHUNK: Int = 16 * 1024
    }
}
