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

/** Streaming byte decryptor used by [EncryptedDataSource]. */
internal interface StreamCipher {
    /** Number of custom header bytes prepended before the container starts. */
    val headerBytes: Long get() = 0L

    /** Prepares the decryptor to read starting at logical [logicalPosition] (after [headerBytes]). */
    fun seek(logicalPosition: Long) {}

    /** Decrypts [length] bytes of [chunk] and returns cleartext bytes. */
    fun feed(chunk: ByteArray, length: Int): ByteArray

    /** Flushes any buffered tail bytes when upstream hits EOF. */
    fun flush(): ByteArray
}

/**
 * Decrypts the stripes of one body as it arrives.
 *
 * Deezer splits its streams into blocks of [BLOCK] bytes and encrypts every third one, each
 * block starting its own cipher chain from the same initialization vector. A block that is not
 * whole is never encrypted, so it waits for the rest of it.
 */
internal class StripeCipher(key: ByteArray) : StreamCipher {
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
    override fun feed(chunk: ByteArray, length: Int): ByteArray {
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
    override fun flush(): ByteArray {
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
 * Decrypts Spotify's AES-128-CTR audio streams and skips the custom [HEADER_BYTES] (`0xa7`)
 * prefix so Media3 receives a standard Ogg Vorbis stream starting at byte 0.
 */
internal class AesCtrVorbisCipher(key: ByteArray) : StreamCipher {
    override val headerBytes: Long = HEADER_BYTES

    private val secret = SecretKeySpec(key, "AES")
    private var cipher: Cipher = initCipher(HEADER_BYTES)
    private var blockSkip: Int = (HEADER_BYTES % AES_BLOCK).toInt()

    override fun seek(logicalPosition: Long) {
        val rawOffset = (logicalPosition.coerceAtLeast(0L)) + HEADER_BYTES
        cipher = initCipher(rawOffset)
        blockSkip = (rawOffset % AES_BLOCK).toInt()
    }

    override fun feed(chunk: ByteArray, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val input = if (blockSkip > 0) {
            val padded = ByteArray(blockSkip + length)
            System.arraycopy(chunk, 0, padded, blockSkip, length)
            val decrypted = cipher.update(padded) ?: ByteArray(0)
            val out = if (decrypted.size > blockSkip) {
                decrypted.copyOfRange(blockSkip, decrypted.size)
            } else {
                ByteArray(0)
            }
            blockSkip = 0
            out
        } else {
            cipher.update(chunk, 0, length) ?: ByteArray(0)
        }
        return input
    }

    override fun flush(): ByteArray {
        val tail = cipher.doFinal() ?: ByteArray(0)
        val out = if (blockSkip > 0 && tail.size > blockSkip) {
            tail.copyOfRange(blockSkip, tail.size)
        } else if (blockSkip > 0) {
            ByteArray(0)
        } else {
            tail
        }
        blockSkip = 0
        return out
    }

    private fun initCipher(rawByteOffset: Long): Cipher {
        val blockIndex = rawByteOffset / AES_BLOCK
        val counter = addToCounter(BASE_IV, blockIndex)
        return Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, secret, IvParameterSpec(counter))
        }
    }

    companion object {
        /** Spotify prepends 167 (`0xa7`) bytes before the standard `OggS` stream. */
        const val HEADER_BYTES: Long = 0xa7L
        private const val AES_BLOCK: Long = 16L

        /** Spotify's fixed AES-128-CTR base counter. */
        private val BASE_IV = byteArrayOf(
            0x72, 0xe0.toByte(), 0x67, 0xfb.toByte(),
            0xdd.toByte(), 0xcb.toByte(), 0xcf.toByte(), 0x77,
            0xeb.toByte(), 0xe8.toByte(), 0xbc.toByte(), 0x64,
            0x3f, 0x63, 0x0d, 0x93.toByte(),
        )

        /** Adds a non-negative 64-bit block index to a 128-bit big-endian counter. */
        internal fun addToCounter(base: ByteArray, blocks: Long): ByteArray {
            val out = base.copyOf()
            var carry = blocks
            var index = out.lastIndex
            while (index >= 0 && carry > 0L) {
                val sum = (out[index].toLong() and 0xFFL) + (carry and 0xFFL)
                out[index] = (sum and 0xFFL).toByte()
                carry = (carry ushr 8) + (sum ushr 8)
                index -= 1
            }
            return out
        }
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
    private val cipher: StreamCipher,
) : DataSource {
    private var plain = ByteArray(0)
    private var at = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        plain = ByteArray(0)
        at = 0
        opened = true
        val header = cipher.headerBytes
        val adjustedSpec = if (header > 0L) {
            cipher.seek(dataSpec.position)
            dataSpec.buildUpon()
                .setPosition(dataSpec.position + header)
                .build()
        } else {
            dataSpec
        }
        return upstream.open(adjustedSpec)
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
