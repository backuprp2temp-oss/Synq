package org.sonora.app.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.Security
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Streaming byte decryptor used by [EncryptedDataSource]. */
internal interface StreamCipher {
    /** Number of custom header bytes prepended before the container starts. */
    val headerBytes: Long get() = 0L

    /** Prepares the decryptor to read starting at logical [logicalPosition] (after [headerBytes]). */
    fun seek(logicalPosition: Long) {}

    /** Prepares the decryptor for [logicalPosition] and returns the raw upstream start position. */
    fun prepareSeek(logicalPosition: Long): Long {
        seek(logicalPosition)
        return logicalPosition.coerceAtLeast(0L) + headerBytes
    }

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
    private val blowfish = createCipher()
    private var blocks: Long = 0
    private var skipBytes: Int = 0

    override fun seek(logicalPosition: Long) {
        val position = logicalPosition.coerceAtLeast(0L)
        blocks = position / BLOCK
        pending.reset()
        skipBytes = (position % BLOCK).toInt()
    }

    override fun prepareSeek(logicalPosition: Long): Long {
        seek(logicalPosition)
        return blocks * BLOCK
    }

    /** Decrypts every whole block of the chunk and answers with what is in the clear. */
    override fun feed(chunk: ByteArray, length: Int): ByteArray {
        pending.write(chunk, 0, length)
        val whole = pending.size() - pending.size() % BLOCK
        if (whole == 0) return ByteArray(0)
        val buffer = pending.toByteArray()
        val out = ByteArray(whole)
        var at = 0
        while (at < whole) {
            if (blocks % STRIPE == 0L) {
                blowfish.init(Cipher.DECRYPT_MODE, secret, IvParameterSpec(IV))
                val decrypted = blowfish.doFinal(buffer, at, BLOCK)
                System.arraycopy(decrypted, 0, out, at, BLOCK)
            } else {
                System.arraycopy(buffer, at, out, at, BLOCK)
            }
            at += BLOCK
            blocks += 1
        }
        pending.reset()
        pending.write(buffer, whole, buffer.size - whole)
        return trimSkip(out)
    }

    /** The tail of the body, which is a partial block and never encrypted. */
    override fun flush(): ByteArray {
        val tail = pending.toByteArray()
        pending.reset()
        return trimSkip(tail)
    }

    private fun trimSkip(bytes: ByteArray): ByteArray {
        if (skipBytes <= 0) return bytes
        if (skipBytes >= bytes.size) {
            skipBytes -= bytes.size
            return ByteArray(0)
        }
        val start = skipBytes
        skipBytes = 0
        return bytes.copyOfRange(start, bytes.size)
    }

    /** The Blowfish cipher of the scheme, which the platform carries. */
    private fun createCipher(): Cipher {
        runCatching { return Cipher.getInstance("Blowfish/CBC/NoPadding") }
        for (provider in Security.getProviders()) {
            val found = runCatching {
                Cipher.getInstance("Blowfish/CBC/NoPadding", provider)
            }.getOrNull()
            if (found != null) return found
        }
        return Cipher.getInstance("Blowfish/CBC/NoPadding")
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
    private var readBuffer = ByteArray(READ_CHUNK)
    private var at = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        plain = ByteArray(0)
        at = 0
        opened = true
        val logicalPos = dataSpec.position.coerceAtLeast(0L)
        val rawStart = cipher.prepareSeek(logicalPos)
        val expectedRaw = logicalPos + cipher.headerBytes
        val backedUp = (expectedRaw - rawStart).coerceAtLeast(0L)
        val adjustedLength = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length + backedUp
        } else {
            C.LENGTH_UNSET.toLong()
        }
        val adjustedSpec = if (rawStart != dataSpec.position || adjustedLength != dataSpec.length) {
            dataSpec.buildUpon()
                .setPosition(rawStart)
                .setLength(adjustedLength)
                .build()
        } else {
            dataSpec
        }
        val available = upstream.open(adjustedSpec)
        return if (available != C.LENGTH_UNSET.toLong()) {
            (available - backedUp).coerceAtLeast(0L)
        } else {
            available
        }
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
            val read = upstream.read(readBuffer, 0, readBuffer.size)
            if (read == END_OF_INPUT) {
                plain = cipher.flush()
                at = 0
                return plain.isNotEmpty()
            }
            if (read <= 0) continue
            val decrypted = cipher.feed(readBuffer, read)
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
