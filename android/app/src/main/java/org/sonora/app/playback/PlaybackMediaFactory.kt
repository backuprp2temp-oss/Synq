package org.sonora.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.Track

/** Builds Media3 items from Sonora tracks and their already-resolved native sources. */
@OptIn(UnstableApi::class)
internal object PlaybackMediaFactory {
    /** The stable Media3 id used for a track. */
    fun mediaId(track: Track): String = track.id?.takeIf { it.isNotBlank() }
        ?: "title:${track.name}|${track.artistNames}"

    /** Builds one playable Media3 item. */
    fun mediaItem(track: Track, source: StreamSource): MediaItem {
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
            .setMediaId(mediaId(track))
            .setUri(source.url)
            .setMediaMetadata(metadata)
            .build()
    }
}
