package org.sonora.app.core.model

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
