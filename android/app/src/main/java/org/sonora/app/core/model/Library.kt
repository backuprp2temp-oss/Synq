package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The selected provider's saved library. */
@Serializable
data class Library(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
) {
    /** Whether the account has no saved items in any section. */
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

/**
 * The order the listener chose for one playlist's songs.
 *
 * [seen] holds every song the playlist held before the move, in order, and [wanted] the same
 * songs in the order the listener left them. A provider whose playlist changed since it was
 * seen refuses the move rather than land a song somewhere the listener did not drop it.
 */
@Serializable
data class PlaylistOrderRequest(
    @SerialName("playlist_id") val playlistId: String,
    val seen: List<String> = emptyList(),
    val wanted: List<String> = emptyList(),
)
