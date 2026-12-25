package org.sonora.app.playback

import java.util.UUID
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/**
 * Sentinel source stored in the queue before a track's stream URL is needed.
 *
 * Keeping only metadata in the queue lets playlists, albums, radio, autoplay, and restored
 * queues appear instantly, while [NativeDataSource] resolves the real signed URL just-in-time
 * on ExoPlayer's loader thread.
 */
internal object LazyStreamSource {
    const val URL: String = "sonora-lazy://pending"

    /** Builds a placeholder handle unique to one queue occurrence. */
    fun placeholder(
        owner: PlaybackQueueOwner,
        trackId: String,
        sourceId: String = "lazy:${UUID.randomUUID()}",
    ): StreamSource = StreamSource(
        scope = owner.scope,
        sessionEpoch = owner.epoch,
        sourceId = sourceId,
        trackId = trackId,
        kind = StreamSourceKind.HTTP,
        url = URL,
    )

    /** Returns whether [source] still needs just-in-time resolution before playback. */
    fun isPlaceholder(source: StreamSource): Boolean = source.url == URL
}
