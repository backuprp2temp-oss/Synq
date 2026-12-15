@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** A release in the guest catalog. */
@Serializable
data class Album(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("album_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    @Serializable(with = FlexibleArtistNamesSerializer::class)
    @JsonNames("artist")
    val artists: List<String> = emptyList(),
    @JsonNames("artist_refs")
    val artistRefs: List<ArtistRef> = emptyList(),
    @JsonNames("artwork")
    val cover: String? = null,
    @JsonNames("artwork_large", "cover_large")
    val coverLarge: String? = null,
    @JsonNames("release_type")
    val releaseType: String? = null,
    @JsonNames("release_year")
    val year: Int = 0,
    @JsonNames("track_count")
    val trackCount: Int = 0,
) {
    val artistNames: String
        get() = artists.joinToString(", ").ifBlank {
            artistRefs.joinToString(", ") { it.name }
        }
}

/** An artist card or artist page summary. */
@Serializable
data class Artist(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("artist_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    @JsonNames("artwork")
    val cover: String? = null,
    @JsonNames("cover_large")
    val coverLarge: String? = null,
) {
    val artworkUrl: String?
        get() = coverLarge ?: cover
}

/** A playlist card or playlist page summary. */
@Serializable
data class Playlist(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("playlist_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    val owner: String = "",
    @JsonNames("artwork")
    val cover: String? = null,
    @JsonNames("cover_large")
    val coverLarge: String? = null,
    @JsonNames("track_count")
    val trackCount: Int = 0,
    /** Whether the signed-in listener owns this playlist and may edit it. */
    val owned: Boolean = false,
    /** Whether other listeners may add songs to this playlist. */
    val collaborative: Boolean = false,
    /** Whether other listeners may see this playlist. */
    @JsonNames("is_public")
    val isPublic: Boolean = false,
) {
    val artworkUrl: String?
        get() = coverLarge ?: cover
}

/** The complete album page returned by the native bridge. */
@Serializable
data class AlbumDetail(
    val album: Album = Album(),
    val tracks: List<Track> = emptyList(),
    @JsonNames("release_at")
    val releaseAt: Long? = null,
)

/** The complete artist page returned by the native bridge. */
@Serializable
data class ArtistDetail(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("artist_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    @JsonNames("cover_large")
    val coverLarge: String? = null,
    val banner: String? = null,
    val biography: String? = null,
    @JsonNames("top_tracks")
    val topTracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
) {
    /** The artist card this page describes, for the library actions that need one. */
    val artist: Artist
        get() = Artist(id = id, name = name, coverLarge = coverLarge)
}

/** The complete playlist page returned by the native bridge. */
@Serializable
data class PlaylistDetail(
    val playlist: Playlist = Playlist(),
    val tracks: List<Track> = emptyList(),
    val continuation: String? = null,
)
