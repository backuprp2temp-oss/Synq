package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The songs the provider is asked about, as the bridge reads them.
 *
 * A provider judges a song by what it knows about it: the channel that made it, the release it
 * sits on, or the mark it carries itself. The request keeps those facts and nothing else, so
 * the provider is asked the same question the desktop asks.
 */
@Serializable
data class AiMarkRequest(
    val id: String? = null,
    val title: String = "",
    val artists: List<String> = emptyList(),
    @SerialName("artist_refs")
    val artistRefs: List<AiMarkArtistRef> = emptyList(),
    @SerialName("album_id")
    val albumId: String? = null,
    val ai: Boolean = false,
)

/** One credited artist of a song the provider is asked about. */
@Serializable
data class AiMarkArtistRef(
    val id: String? = null,
    val name: String = "",
    @SerialName("is_channel")
    val isChannel: Boolean = false,
)

/** The song as the provider is asked whether it was made by AI. */
fun Track.asAiMarkRequest(): AiMarkRequest = AiMarkRequest(
    id = id,
    title = name,
    artists = artists,
    artistRefs = artistRefs.map { artist ->
        AiMarkArtistRef(id = artist.id, name = artist.name, isChannel = artist.channel)
    },
    albumId = albumId,
    ai = ai,
)
