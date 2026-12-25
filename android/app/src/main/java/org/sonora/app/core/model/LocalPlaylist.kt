package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/** Unmatched song kept inside a local playlist so nothing from an import is ever lost. */
@Serializable
data class UnmatchedTrack(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val isrc: String? = null,
    val durationMs: Long? = null,
)

/** A playlist stored locally on this device so guests and signed-in users can import freely. */
@Serializable
data class LocalPlaylist(
    /** Stable identifier generated when the playlist is created. */
    val id: String,
    /** Display title chosen by the listener or read from the import source. */
    val name: String,
    /** Unix timestamp in milliseconds when the playlist is created. */
    val createdAt: Long,
    /** Matched tracks kept in playlist order. */
    val tracks: List<Track> = emptyList(),
    /** Optional short label naming where the playlist came from (e.g. Spotify, CSV, M3U). */
    val sourceLabel: String? = null,
    /** Songs from the import that were not matched yet, preserved for manual lookup or retry. */
    val unmatchedTracks: List<UnmatchedTrack> = emptyList(),
) {
    /** Representative artwork taken from the first track that carries a cover. */
    val cover: String?
        get() = tracks.firstOrNull { !it.cover.isNullOrBlank() }?.cover
}
