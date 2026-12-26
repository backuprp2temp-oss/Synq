package org.sonora.app.playback

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.Track

/** The file below the app's private directory that holds the queue across restarts. */
internal const val PLAYBACK_QUEUE_FILE = "queue.json"

/** One song of the queue kept across restarts, with the occurrence it keeps. */
@Serializable
internal data class PlaybackSavedEntry(
    /** The occurrence id the song had in the queue it was saved from. */
    val occurrenceId: String,
    /** The song itself, which is enough to list it and to ask the provider for it again. */
    val track: Track,
    /** Whether autoplay added this song as a similar track after the listener's own queue. */
    val suggested: Boolean = false,
)

/**
 * The queue kept across restarts.
 *
 * The songs are kept whole and their sources are not: a source holds a signed address that
 * expires, so the next launch asks the provider for a fresh one.
 */
@Serializable
internal data class PlaybackSavedQueue(
    /** The provider session that owns the queue the songs came from. */
    val scope: ProviderScope,
    /** The occurrence that was playing. */
    val currentOccurrenceId: String? = null,
    /** How far into the playing song the listener had come, in milliseconds. */
    val positionMillis: Long = 0L,
    /** The songs of the queue, in the order they were queued. */
    val entries: List<PlaybackSavedEntry> = emptyList(),
    /** Optional label naming the album, playlist, or collection the queue started from. */
    val contextLabel: String? = null,
)

/**
 * Reads and writes the queue kept across restarts, below the app's private directory.
 *
 * The file is written beside the old one and moved into place, so a launch that reads it
 * while it is being written still finds the queue of the last launch.
 */
internal class PlaybackQueuePersistence(private val file: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Reads the saved queue, or null when there is none or it cannot be read. */
    @Synchronized
    fun read(): PlaybackSavedQueue? {
        if (!file.isFile) return null
        return runCatching {
            val raw = file.bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<PlaybackSavedQueue>(raw)
        }.getOrNull()
    }

    /** Writes the queue, so the next launch can bring it back. */
    @Synchronized
    fun write(queue: PlaybackSavedQueue) {
        val body = json.encodeToString(queue)
        val temporary = File(file.parentFile, "${file.name}.new")
        temporary.bufferedWriter(Charsets.UTF_8).use { it.write(body) }
        if (!temporary.renameTo(file)) {
            // A file that cannot be moved aside is replaced instead.
            file.bufferedWriter(Charsets.UTF_8).use { it.write(body) }
            temporary.delete()
        }
    }

    /** Removes the saved queue, so the next launch starts with an empty one. */
    @Synchronized
    fun clear() {
        file.delete()
        File(file.parentFile, "${file.name}.new").delete()
    }
}
