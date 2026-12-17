@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** A song page: the song, its release, what listeners took to it and who is credited. */
@Serializable
data class TrackDetail(
    val track: Track = Track(),
    /** The release the song sits on, when the provider names one the app can open. */
    val album: Album? = null,
    /** What the uploader wrote about the song. */
    val description: String? = null,
    /** The record label the song names for itself, apart from the release's own. */
    val label: String? = null,
    /** How many times the provider says the song has been played. */
    @JsonNames("playcount")
    val playCount: Long? = null,
    val engagement: Engagement = Engagement(),
    val credits: List<Credit> = emptyList(),
)

/** How listeners took to a song. */
@Serializable
data class Engagement(
    val likes: Long? = null,
    val reposts: Long? = null,
    val comments: Long? = null,
    /** Whether the uploader turned the comments off, so nobody can leave one. */
    val closed: Boolean = false,
)

/** Someone credited on a song. */
@Serializable
data class Credit(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String? = null,
    val name: String = "",
    /** What they did, in the provider's own words. */
    val role: String = "",
    /** The group the song page lists the credit under. */
    val section: String = CreditSection.PERFORMANCE,
) {
    /** Whether the credit names someone the app can open. */
    val openable: Boolean
        get() = !id.isNullOrBlank()
}

/** The groups a song's credits are listed under. */
object CreditSection {
    const val PERFORMANCE = "performance"
    const val WRITING = "writing"
    const val PRODUCTION = "production"
    const val SOURCE = "source"
}

/** The releases a page lists as related, and the artists similar to the one on it. */
@Serializable
data class AlbumCatalogue(
    @JsonNames("also_like")
    val alsoLike: List<Album> = emptyList(),
    val similar: List<Artist> = emptyList(),
)

/** The rest of an artist page: releases, songs, appearances and playlists. */
@Serializable
data class ArtistCatalogue(
    val albums: List<Album> = emptyList(),
    @JsonNames("top_tracks")
    val topTracks: List<Track> = emptyList(),
    @JsonNames("appears_on")
    val appearsOn: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
)
