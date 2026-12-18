package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/**
 * What a cover lookup searches for: the song's artist, its album, and its title.
 *
 * The names cross the boundary rather than a song's id, since a song of the listener's own
 * files is no provider's song and the core cannot ask one about it.
 */
@Serializable
data class CoverQuery(
    /** The artists credited on the song, in the order the app names them. */
    val artists: List<String> = emptyList(),
    /** The album the song is on, when it is on one. */
    val album: String = "",
    /** The title of the song. */
    val title: String = "",
)

/** The public address of a cover, when one was found. */
@Serializable
data class PublicCover(
    /** The address anyone can fetch the cover from. */
    val url: String? = null,
)
