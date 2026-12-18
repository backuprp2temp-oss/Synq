@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** A credited artist attached to a track, album, or search result. */
@Serializable
data class ArtistRef(
    val name: String = "",
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("artist_id")
    val id: String? = null,
    @JsonNames("is_channel")
    val channel: Boolean = false,
)

/** A playable song as the guest YouTube Music catalog lists it. */
@Serializable
data class Track(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("track_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    val playable: Boolean = true,
    @Serializable(with = FlexibleArtistNamesSerializer::class)
    @JsonNames("artist")
    val artists: List<String> = emptyList(),
    @JsonNames("artist_refs")
    val artistRefs: List<ArtistRef> = emptyList(),
    @JsonNames("album_name")
    val album: String = "",
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("album_id")
    val albumId: String? = null,
    @JsonNames("artwork")
    val cover: String? = null,
    @Serializable(with = FlexibleSecondsSerializer::class)
    val duration: Long? = null,
    @Serializable(with = FlexibleMillisecondsSerializer::class)
    @JsonNames("duration_ms")
    val durationMs: Long? = null,
    val explicit: Boolean = false,
    @JsonNames("track_number")
    val trackNumber: Int = 0,
    @JsonNames("disc_number")
    val discNumber: Int = 0,
    val genres: List<String> = emptyList(),
    /** Whether the song is a file of the listener's own music. */
    val local: Boolean = false,
    /** How many times the provider says the song has been played. */
    @JsonNames("playcount")
    val playCount: Long? = null,
    /** Whether the provider marks the song as made by AI. */
    val ai: Boolean = false,
    /** The recording's ISRC code, when the provider knows it. */
    val isrc: String? = null,
) {
    /** The best duration available from either duration representation. */
    val durationMillis: Long
        get() = durationMs ?: duration?.times(1_000) ?: 0

    /** The credited artist names in display order. */
    val artistNames: String
        get() = artists.joinToString(", ").ifBlank {
            artistRefs.joinToString(", ") { it.name }
        }
}
