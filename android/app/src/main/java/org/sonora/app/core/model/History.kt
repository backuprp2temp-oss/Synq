package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The listening history, newest play first. */
@Serializable
data class History(
    val plays: List<HistoryPlay> = emptyList(),
)

/** One play in the listening history. */
@Serializable
data class HistoryPlay(
    val track: Track,
    /** When the play was made, in seconds since the epoch, when it was made on this device. */
    @SerialName("played_at")
    val playedAt: Long? = null,
)

/** The song Android played, as the native core records it. */
@Serializable
data class PlayedTrackRequest(
    val id: String? = null,
    val name: String = "",
    val playable: Boolean = true,
    val artists: List<String> = emptyList(),
    @SerialName("artist_refs")
    val artistRefs: List<PlayedArtistRef> = emptyList(),
    val album: String = "",
    @SerialName("album_id")
    val albumId: String? = null,
    val cover: String? = null,
    @SerialName("duration_ms")
    val durationMs: Long = 0,
    val explicit: Boolean = false,
)

/** One credited artist of a song Android played. */
@Serializable
data class PlayedArtistRef(
    val id: String? = null,
    val name: String = "",
    val channel: Boolean = false,
)

/** The song as the native core records a play of it. */
fun Track.asPlayedTrackRequest(): PlayedTrackRequest = PlayedTrackRequest(
    id = id,
    name = name,
    playable = playable,
    artists = artists,
    artistRefs = artistRefs.map { artist ->
        PlayedArtistRef(id = artist.id, name = artist.name, channel = artist.channel)
    },
    album = album,
    albumId = albumId,
    cover = cover,
    durationMs = durationMillis,
    explicit = explicit,
)
