package org.sonora.app.core

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * How much of a station list is read.
 *
 * A list of stations is a few lines long, so a file that is much larger holds something else
 * and is not worth reading whole.
 */
private const val LIST_LIMIT = 1024 * 1024

/** How much of the list is read at a time. */
private const val CHUNK_SIZE = 8 * 1024

/**
 * Reads the text of a list of stations another player wrote.
 *
 * The list is an `.m3u` or a `.pls` file, and the parser is the one the desktop reads those
 * with, so a list written for another player lists the same stations here.
 *
 * @param context the context that reads the file.
 * @param uri where the file is.
 * @return the text of the list, or nothing when the file could not be read.
 */
fun readStationList(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bytes = ByteArrayOutputStream()
            val chunk = ByteArray(CHUNK_SIZE)
            while (bytes.size() < LIST_LIMIT) {
                val room = minOf(chunk.size, LIST_LIMIT - bytes.size())
                val read = stream.read(chunk, 0, room)
                if (read <= 0) break
                bytes.write(chunk, 0, read)
            }
            String(bytes.toByteArray(), StandardCharsets.UTF_8)
        }
    } catch (error: Exception) {
        null
    }
}
