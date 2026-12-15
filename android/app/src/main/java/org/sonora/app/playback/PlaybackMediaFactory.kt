package org.sonora.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi

/** Builds Media3 items from Sonora tracks and their already-resolved native sources. */
@OptIn(UnstableApi::class)
internal object PlaybackMediaFactory {
    /** Builds one playable Media3 item from a semantic queue occurrence. */
    fun mediaItem(
        item: PlaybackQueueItem,
        sourceRegistry: NativeSourceRegistry,
    ): MediaItem {
        val track = item.track
        val source = item.source
        val metadata = MediaMetadata.Builder()
            .setTitle(track.name)
            .setArtist(track.artistNames)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.cover?.let(Uri::parse))
            .apply {
                if (track.durationMillis > 0) setDurationMs(track.durationMillis)
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(item.occurrenceId)
            .setUri(sourceRegistry.sourceUri(source.sourceId))
            .setMediaMetadata(metadata)
            .build()
    }
}
