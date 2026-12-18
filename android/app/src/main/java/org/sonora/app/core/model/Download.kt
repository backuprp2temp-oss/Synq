package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/**
 * One song the listener downloaded, as the app's own index keeps it.
 *
 * The index says which song of which account the file holds, so the song is found again
 * without asking the provider, and the file is taken away when the song is.
 */
@Serializable
data class DownloadEntry(
    /** The provider track the file holds. */
    val trackId: String,
    /** The provider, account and profile that own the track id. */
    val scope: String,
    /** The name of the song. */
    val name: String = "",
    /** The artists the song is credited to. */
    val artist: String = "",
    /** The release the song is on. */
    val album: String = "",
    /** The picture of the song. */
    val cover: String? = null,
    /** How long the song is, in milliseconds. */
    val durationMs: Long = 0L,
    /** The name of the file the song is kept in. */
    val fileName: String,
    /** How much room the file takes. */
    val sizeBytes: Long = 0L,
    /** The media type of the file. */
    val mimeType: String? = null,
    /** How loud the song is, when the provider said so. */
    val loudness: Loudness? = null,
) {
    /**
     * The song as the player takes it.
     *
     * The song is played from the file on the device, so the player needs nothing more than
     * what the index already knows about it.
     */
    fun track(): Track = Track(
        id = trackId,
        name = name,
        artists = artist.split(", ").filter { part -> part.isNotBlank() },
        album = album,
        cover = cover,
        durationMs = durationMs,
    )
}

/** Where one download stands. */
enum class DownloadStatus {
    /** Asked for, and waiting its turn or the network. */
    WAITING,

    /** The body is arriving. */
    RUNNING,

    /** The last try did not work. */
    FAILED,
}

/** Where one song stands with the downloads. */
enum class DownloadState {
    /** The song is not on the device. */
    NONE,

    /** The song is on its way. */
    RUNNING,

    /** The song is on the device. */
    DONE,
}

/**
 * One download on its way.
 *
 * The song is named here so the page of downloads says what is coming without asking the
 * provider again.
 */
data class RunningDownload(
    /** The provider track the download is of. */
    val trackId: String,
    /** The provider, account and profile that own the track id. */
    val scope: String,
    /** The name of the song. */
    val name: String = "",
    /** The artists the song is credited to. */
    val artist: String = "",
    /** The picture of the song. */
    val cover: String? = null,
    /** How much of the body has arrived, in bytes. */
    val receivedBytes: Long = 0L,
    /** How much of the body is expected, when the provider says. */
    val totalBytes: Long = 0L,
    /** Where the download stands. */
    val status: DownloadStatus = DownloadStatus.WAITING,
) {
    /** How much of the body has arrived, from 0 to 1, when the size is known. */
    val fraction: Float?
        get() = if (totalBytes > 0) {
            (receivedBytes.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else {
            null
        }
}
