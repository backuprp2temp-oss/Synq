package org.sonora.app.playback

import org.sonora.app.core.model.Track

/** A track and its stable id in the Media3 timeline. */
data class PlaybackQueueEntry(
    val mediaId: String,
    val track: Track,
)

/** Everything the compact player and queue sheet need to draw. */
data class PlaybackUiState(
    val connected: Boolean = false,
    val playing: Boolean = false,
    val resolving: Boolean = false,
    val currentTrack: Track? = null,
    val queue: List<PlaybackQueueEntry> = emptyList(),
    val error: String? = null,
)
