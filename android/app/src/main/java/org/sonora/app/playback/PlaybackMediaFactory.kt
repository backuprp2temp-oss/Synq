package org.sonora.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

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

        val builder = MediaItem.Builder()
            .setMediaId(item.occurrenceId)
            .setUri(sourceRegistry.sourceUri(source.sourceId))
            .setMimeType(mimeType(source))
            .setMediaMetadata(metadata)

        if (source.kind == StreamSourceKind.PROTECTED && !source.licenseUrl.isNullOrBlank()) {
            val drmUuid = when (source.drmScheme?.lowercase()) {
                "widevine", null, "" -> C.WIDEVINE_UUID
                else -> C.WIDEVINE_UUID
            }
            val drmConfig = MediaItem.DrmConfiguration.Builder(drmUuid)
                .setLicenseUri(source.licenseUrl)
                .setLicenseRequestHeaders(source.licenseHeaders)
                .build()
            builder.setDrmConfiguration(drmConfig)
        }

        return builder.build()
    }

    /**
     * The media type the player opens the source as.
     *
     * The handle of a source says nothing about what it holds, so the shape the native runtime
     * resolved is what tells the player which reader to use.
     */
    internal fun mimeType(source: StreamSource): String? = when (source.kind) {
        StreamSourceKind.HLS -> MimeTypes.APPLICATION_M3U8
        StreamSourceKind.DASH -> MimeTypes.APPLICATION_MPD
        StreamSourceKind.HTTP,
        StreamSourceKind.LOCAL,
        StreamSourceKind.ENCRYPTED,
        StreamSourceKind.PROTECTED,
        -> source.mimeType
    }
}
