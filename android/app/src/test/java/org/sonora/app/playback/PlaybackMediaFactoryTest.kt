package org.sonora.app.playback

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/** Pins the media type the player opens a resolved source as. */
class PlaybackMediaFactoryTest {
    private fun source(kind: StreamSourceKind, mimeType: String? = null) = StreamSource(
        scope = ProviderScope(provider = "soundcloud", account = "soundcloud", profile = "42"),
        sourceId = "source-1",
        trackId = "track-1",
        kind = kind,
        url = "https://example.test/stream",
        mimeType = mimeType,
    )

    @Test
    fun `a media playlist is opened as one`() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            PlaybackMediaFactory.mimeType(source(StreamSourceKind.HLS)),
        )
    }

    @Test
    fun `a direct stream keeps the type the provider gave`() {
        assertEquals(
            "audio/mp4",
            PlaybackMediaFactory.mimeType(source(StreamSourceKind.HTTP, "audio/mp4")),
        )
    }

    @Test
    fun `a stream with no type of its own is opened as it is`() {
        assertNull(PlaybackMediaFactory.mimeType(source(StreamSourceKind.HTTP)))
    }

    @Test
    fun `an encrypted stream keeps the type the provider gave`() {
        assertEquals(
            "audio/mpeg",
            PlaybackMediaFactory.mimeType(source(StreamSourceKind.ENCRYPTED, "audio/mpeg")),
        )
    }
}
