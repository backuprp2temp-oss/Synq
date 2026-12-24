package org.sonora.app.ui.downloads

import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Track

/**
 * What the app offers the screens about the songs it downloaded.
 *
 * The screens ask for a song to be downloaded, stopped, or taken away, and the app knows
 * which songs it already has and which ones are on their way.
 *
 * @param downloadedTrackIds the ids of the songs the account in use has on the device.
 * @param runningTrackIds the ids of the songs that are on their way.
 * @param onToggle downloads one song, stops it, or takes it away.
 */
data class DownloadActions(
    /** The ids of the songs the account in use has on the device. */
    val downloadedTrackIds: Set<String> = emptySet(),
    /** The ids of the songs that are on their way. */
    val runningTrackIds: Set<String> = emptySet(),
    /** Live download fraction (0..1) keyed by track id when the size is known. */
    val runningProgress: Map<String, Float> = emptyMap(),
    /** Downloads one song, stops it, or takes it away. */
    val onToggle: (Track) -> Unit = {},
) {
    /** Where one song stands with the downloads. */
    fun stateOf(track: Track): DownloadState {
        val id = track.id ?: return DownloadState.NONE
        return when {
            id in runningTrackIds -> DownloadState.RUNNING
            id in downloadedTrackIds -> DownloadState.DONE
            else -> DownloadState.NONE
        }
    }

    /** Live progress fraction (0..1) for [track], or null when indeterminate or not downloading. */
    fun progressOf(track: Track): Float? {
        val id = track.id ?: return null
        return runningProgress[id]
    }
}
