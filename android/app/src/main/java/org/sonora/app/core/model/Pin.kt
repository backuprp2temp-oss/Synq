package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/**
 * One row the listener pinned.
 *
 * The kind says what the row is, so the app never has to read an id to learn what it is
 * looking at. A pin of a kind no provider keeps, such as a song, lives in Sonora's own
 * list alone.
 */
@Serializable
data class Pin(
    /** The kind of row it is, as the app names it. */
    val kind: String,
    /** The id the provider knows the row by. */
    val id: String,
    /** The name the row is shown under. */
    val name: String,
    /** What else is known about the row. */
    val subtitle: String = "",
    /** The picture the row shows. */
    val cover: String? = null,
) {
    /** Whether the pin stands for a playlist. */
    val isPlaylist: Boolean
        get() = kind == KIND_PLAYLIST

    /** Whether the pin stands for a release. */
    val isAlbum: Boolean
        get() = kind == KIND_ALBUM

    /** Whether the pin stands for an artist. */
    val isArtist: Boolean
        get() = kind == KIND_ARTIST

    /** Whether the pin stands for a song. */
    val isSong: Boolean
        get() = kind == KIND_SONG

    companion object {
        /** The kind of a pinned playlist. */
        const val KIND_PLAYLIST = "playlist"

        /** The kind of a pinned release. */
        const val KIND_ALBUM = "album"

        /** The kind of a pinned artist. */
        const val KIND_ARTIST = "artist"

        /** The kind of a pinned song. */
        const val KIND_SONG = "song"
    }
}

/**
 * Something the provider keeps a pin for, with whether it is pinned now.
 *
 * A provider that keeps no pins of its own is never asked for these, so Sonora's own
 * list is the whole of what the listener sees.
 */
@Serializable
data class PinTarget(
    /** The kind of row it is, as the app names it. */
    val kind: String,
    /** The id the provider knows the row by. */
    val id: String,
    /** The name the provider gives the row. */
    val name: String,
    /** What else the provider knows about the row. */
    val subtitle: String = "",
    /** The picture the row shows. */
    val cover: String? = null,
    /** Whether the provider holds the pin now. */
    val pinned: Boolean = false,
) {
    /** The row as Sonora's own list keeps it. */
    fun asPin(): Pin = Pin(
        kind = kind,
        id = id,
        name = name,
        subtitle = subtitle,
        cover = cover,
    )
}

/** How a provider answered a pin change. */
@Serializable
data class PinOutcome(
    /** The answer, as the app names it. */
    val outcome: String = OUTCOME_UPDATED,
) {
    /** Whether the provider kept the pin itself, so Sonora's own list stands either way. */
    val keptLocally: Boolean
        get() = outcome == OUTCOME_LIMIT_REACHED || outcome == OUTCOME_OUTSIDE

    companion object {
        /** The provider changed the pin and confirms it. */
        const val OUTCOME_UPDATED = "updated"

        /** The provider took the change, though its own list may not show the pin. */
        const val OUTCOME_ACCEPTED = "accepted"

        /** The provider holds as many pins as it allows. */
        const val OUTCOME_LIMIT_REACHED = "limit_reached"

        /** The provider can only pin what is in the listener's library. */
        const val OUTCOME_OUTSIDE = "outside"
    }
}
