package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** Every kind of result the guest search endpoint can return. */
@Serializable
data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** The hit that fits the query best, which the app shows above the results. */
    val best: SearchHit? = null,
) {
    /** Whether the search produced no rows in any category. */
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}
