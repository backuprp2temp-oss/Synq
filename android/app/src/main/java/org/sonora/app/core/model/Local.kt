package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One song of the listener's own music, as the platform's media index knows it.
 *
 * The [uri] is where the file plays from, and it is also the song's id, so the native side
 * resolves a source without a second lookup.
 */
@Serializable
data class LocalSong(
    /** The platform's own id for the song. */
    val id: String = "",
    /** The song's title. */
    val title: String = "",
    /** The artist the song names. */
    val artist: String = "",
    /** The artist the release is credited to, when the platform says one. */
    @SerialName("album_artist")
    val albumArtist: String? = null,
    /** The release the song belongs to. */
    val album: String = "",
    /** The platform's own id for the release, when it keeps one. */
    @SerialName("album_key")
    val albumKey: String? = null,
    /** The platform's own id for the artist, when it keeps one. */
    @SerialName("artist_key")
    val artistKey: String? = null,
    /** How long the song runs. */
    @SerialName("duration_ms")
    val durationMs: Long = 0,
    /** Where the file plays from. */
    val uri: String = "",
    /** The file's media type, when the platform reports one. */
    val mime: String? = null,
    /** The year the release came out. */
    val year: Int? = null,
    /** The song's place on the release. */
    val number: Int? = null,
    /** The disc the song is on. */
    val disc: Int? = null,
    /** The cover of the release, when the platform has one. */
    val artwork: String? = null,
)

/** The listener's own music, as the native core now holds it. */
@Serializable
data class LocalLibrary(
    /** How many songs the device holds. */
    val songs: Int = 0,
    /** How many releases those songs make. */
    val albums: Int = 0,
    /** How many artists those songs credit. */
    val artists: Int = 0,
)
