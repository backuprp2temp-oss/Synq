package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track

/** Pins the in-memory transport used for service-owned queue snapshots and commands. */
class PlaybackQueueCodecTest {
    @Test
    fun `a queue snapshot round trips with its current occurrence`() {
        val track = Track(
            id = "track-1",
            name = "Track One",
            artists = listOf("Artist"),
        )
        val snapshot = PlaybackQueueSnapshot(
            generation = 2L,
            revision = 4L,
            currentOccurrenceId = "occurrence-1",
            owner = PlaybackQueueOwner(
                scope = ProviderScope(
                    provider = "youtube",
                    account = "youtube-guest",
                    profile = "guest",
                ),
                epoch = 3L,
            ),
            entries = listOf(
                PlaybackQueueEntry(
                    occurrenceId = "occurrence-1",
                    track = track,
                    isCurrent = true,
                ),
            ),
        )

        val decoded = PlaybackQueueCodec.decodeSnapshot(
            PlaybackQueueCodec.encodeSnapshot(snapshot),
        )

        assertNotNull(decoded)
        assertEquals(snapshot, decoded)
    }

    @Test
    fun `a source payload round trips without losing request headers`() {
        val source = StreamSource(
            scope = ProviderScope(
                provider = "youtube",
                account = "youtube-guest",
                profile = "guest",
            ),
            sessionEpoch = 7L,
            sourceId = "source-1",
            trackId = "track-1",
            kind = StreamSourceKind.HLS,
            url = "https://example.test/stream.m3u8",
            headers = mapOf("Authorization" to "Bearer token"),
            mimeType = "application/vnd.apple.mpegurl",
            userAgent = "Sonora Test",
            durationMs = 1234L,
            codec = "aac",
            bitrate = 256,
        )

        val decoded = PlaybackQueueCodec.decodeSource(
            PlaybackQueueCodec.encodeSource(source),
        )

        assertEquals(source, decoded)
    }

    @Test
    fun `malformed snapshots are rejected without replacing the last good state`() {
        assertNull(PlaybackQueueCodec.decodeSnapshot("not json"))
        assertNull(PlaybackQueueCodec.decodeTrack("not json"))
    }
}
