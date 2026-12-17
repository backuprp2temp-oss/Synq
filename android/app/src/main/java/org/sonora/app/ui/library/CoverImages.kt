package org.sonora.app.ui.library

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** The most bytes a cover picture may hold before the app refuses it. */
internal const val MAX_COVER_BYTES = 40 * 1024 * 1024

/** What came of reading a picture the listener chose as a cover. */
internal sealed class CoverPicture {
    /** The picture's bytes, ready to hand to the provider. */
    class Bytes(val value: ByteArray) : CoverPicture()

    /** The picture was larger than the app can hold. */
    data object TooLarge : CoverPicture()

    /** The picture could not be opened at all. */
    data object Unopenable : CoverPicture()
}

/**
 * Reads the bytes of a picture, refusing one too large to hold.
 *
 * The picture is read in pieces, so a file that is too large is refused before the whole of
 * it is held in memory. `null` means the picture could not be used as a cover.
 *
 * @param input where the picture's bytes come from.
 * @param limit the most bytes the picture may hold.
 */
internal fun readCoverBytes(input: InputStream, limit: Int = MAX_COVER_BYTES): ByteArray? {
    val bytes = ByteArrayOutputStream()
    val chunk = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val read = input.read(chunk)
        if (read < 0) break
        total += read
        if (total > limit) return null
        bytes.write(chunk, 0, read)
    }
    return bytes.toByteArray()
}

/**
 * Reads a picture the listener chose, naming why it could not be used.
 *
 * A picture that cannot be opened is not the same as one too large to hold, so the two
 * are told apart here and the app can say which one happened.
 *
 * @param limit the most bytes the picture may hold.
 * @param open gives the picture's stream, or nothing when the place holds no picture.
 */
internal fun readCoverPicture(
    limit: Int = MAX_COVER_BYTES,
    open: () -> InputStream?,
): CoverPicture {
    val stream: InputStream? = try {
        open()
    } catch (failure: Exception) {
        null
    }
    if (stream == null) return CoverPicture.Unopenable
    return stream.use {
        val bytes = readCoverBytes(it, limit)
        if (bytes == null) CoverPicture.TooLarge else CoverPicture.Bytes(bytes)
    }
}
