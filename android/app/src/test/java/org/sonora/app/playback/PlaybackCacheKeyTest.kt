package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/** Pins the key one song is kept under. */
class PlaybackCacheKeyTest {
    @Test
    fun theSameSongIsKeptUnderTheSameKey() {
        val first = source(url = "https://example.test/one?signature=a")
        val second = source(url = "https://example.test/one?signature=b")

        assertEquals(playbackCacheKey(first), playbackCacheKey(second))
    }

    @Test
    fun anotherSongIsKeptUnderAnotherKey() {
        val first = source(trackId = "track-1")
        val second = source(trackId = "track-2")

        assertNotEquals(playbackCacheKey(first), playbackCacheKey(second))
    }

    @Test
    fun anotherAccountIsKeptUnderAnotherKey() {
        val first = source(profile = "first")
        val second = source(profile = "second")

        assertNotEquals(playbackCacheKey(first), playbackCacheKey(second))
    }

    @Test
    fun anotherLevelIsKeptUnderAnotherKey() {
        val first = source(bitrate = 320_000)
        val second = source(bitrate = 128_000)

        assertNotEquals(playbackCacheKey(first), playbackCacheKey(second))
    }

    @Test
    fun theKeyHoldsNothingThatMayNotBeWrittenDown() {
        val key = playbackCacheKey(
            source(
                url = "https://example.test/one?signature=secret",
                headers = mapOf("Authorization" to "Bearer secret"),
            ),
        )

        assertTrue(key.isNotEmpty())
        assertTrue(!key.contains("example.test"))
        assertTrue(!key.contains("secret"))
        assertTrue(!key.contains("/"))
    }

    @Test
    fun aSongTheProviderStreamsIsKept() {
        assertTrue(isKept(source()))
    }

    @Test
    fun aFileOfTheListenersOwnMusicIsNotKept() {
        assertTrue(!isKept(source(kind = StreamSourceKind.LOCAL)))
    }

    @Test
    fun aBodyThatArrivesEncryptedIsNotKept() {
        assertTrue(!isKept(source(kind = StreamSourceKind.ENCRYPTED)))
    }

    @Test
    fun aRadioStationIsNotKept() {
        assertTrue(!isKept(source(trackId = "station:https://example.test/stream")))
    }

    private fun source(
        trackId: String = "track-1",
        profile: String = "default",
        url: String = "https://example.test/one",
        headers: Map<String, String> = emptyMap(),
        bitrate: Int = 320_000,
        kind: StreamSourceKind = StreamSourceKind.HTTP,
    ): StreamSource = StreamSource(
        scope = ProviderScope(provider = "youtube", account = "youtube", profile = profile),
        sourceId = "source-1",
        trackId = trackId,
        kind = kind,
        url = url,
        headers = headers,
        mimeType = "audio/mp4",
        bitrate = bitrate,
    )
}
