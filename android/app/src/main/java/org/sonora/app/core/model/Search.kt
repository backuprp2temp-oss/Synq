package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The hits a search suggests while a query is typed. */
@Serializable
data class SearchSuggestions(
    val hits: List<SearchHit> = emptyList(),
)

/** The hits the listener chose out of earlier searches, newest first. */
@Serializable
data class SearchHistory(
    val hits: List<SearchHit> = emptyList(),
)

/** One result of a search, in the shape both apps show. */
@Serializable
data class SearchHit(
    /** The kind of the hit: `song`, `artist`, `album` or `playlist`. */
    val kind: String = "song",
    /** The key the search history files the hit under. */
    val key: String = "",
    /** The provider's own id of what the hit opens, when it has one. */
    val id: String? = null,
    /** The name of the hit. */
    val title: String = "",
    /** The line under the name: the artists of a song or a release, the owner of a playlist. */
    val detail: String? = null,
    /** The picture of the hit. */
    val artwork: String? = null,
    /** The song itself, when the hit is one. */
    val track: Track? = null,
)

/** The chosen search hit, as the native core files it in the search history. */
@Serializable
data class SearchHitRequest(
    @SerialName("kind")
    val kind: String,
    @SerialName("key")
    val key: String,
    @SerialName("id")
    val id: String? = null,
    @SerialName("title")
    val title: String,
    @SerialName("detail")
    val detail: String? = null,
    @SerialName("artwork")
    val artwork: String? = null,
    @SerialName("track")
    val track: SearchTrackRequest? = null,
)

/** The song of a chosen search hit, as the native core files it. */
@Serializable
data class SearchTrackRequest(
    @SerialName("id")
    val id: String? = null,
    @SerialName("title")
    val title: String,
    @SerialName("artists")
    val artists: List<String> = emptyList(),
    @SerialName("artist_refs")
    val artistRefs: List<SearchArtistRefRequest> = emptyList(),
    @SerialName("album")
    val album: String = "",
    @SerialName("album_id")
    val albumId: String? = null,
    @SerialName("artwork")
    val artwork: String? = null,
    @SerialName("duration_ms")
    val durationMs: Long = 0,
    @SerialName("playable")
    val playable: Boolean = true,
)

/** One credited artist of a chosen search hit. */
@Serializable
data class SearchArtistRefRequest(
    @SerialName("id")
    val id: String? = null,
    @SerialName("name")
    val name: String = "",
    @SerialName("is_channel")
    val isChannel: Boolean = false,
)

/** The hit as the native core files it in the search history. */
fun SearchHit.asSearchHitRequest(): SearchHitRequest = SearchHitRequest(
    kind = kind,
    key = key,
    id = id,
    title = title,
    detail = detail,
    artwork = artwork,
    track = track?.let { song ->
        SearchTrackRequest(
            id = song.id,
            title = song.name,
            artists = song.artists,
            artistRefs = song.artistRefs.map { artist ->
                SearchArtistRefRequest(
                    id = artist.id,
                    name = artist.name,
                    isChannel = artist.channel,
                )
            },
            album = song.album,
            albumId = song.albumId,
            artwork = song.cover,
            durationMs = song.durationMillis,
            playable = song.playable,
        )
    },
)

/** The song as a search hit, so choosing it files it in the search history. */
fun Track.asSearchHit(): SearchHit = SearchHit(
    kind = "song",
    key = id?.let { "song:$it" } ?: "song:$name",
    id = id,
    title = name,
    detail = artistNames,
    artwork = cover,
    track = this,
)

/** The release as a search hit, so choosing it files it in the search history. */
fun Album.asSearchHit(): SearchHit = SearchHit(
    kind = "album",
    key = id?.let { "album:$it" } ?: "album:$name",
    id = id,
    title = name,
    detail = artistNames,
    artwork = coverLarge ?: cover,
)

/** The artist as a search hit, so choosing it files it in the search history. */
fun Artist.asSearchHit(): SearchHit = SearchHit(
    kind = "artist",
    key = id?.let { "artist:$it" } ?: "artist:$name",
    id = id,
    title = name,
    artwork = artworkUrl,
)

/** The playlist as a search hit, so choosing it files it in the search history. */
fun Playlist.asSearchHit(): SearchHit = SearchHit(
    kind = "playlist",
    key = id?.let { "playlist:$it" } ?: "playlist:$name",
    id = id,
    title = name,
    detail = owner,
    artwork = artworkUrl,
)
