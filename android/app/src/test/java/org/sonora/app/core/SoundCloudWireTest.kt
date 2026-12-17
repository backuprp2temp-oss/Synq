package org.sonora.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.AccountCredential
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/** Pins the wire shape of the SoundCloud sources and credential the native runtime answers with. */
class SoundCloudWireTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    private fun decodeSource(body: String): StreamSource {
        val element = json.parseToJsonElement(body) as JsonObject
        return json.decodeFromJsonElement(StreamSource.serializer(), element)
    }

    @Test
    fun aMediaPlaylistSourceIsReadAsOne() {
        val source = decodeSource(
            """{"kind":"hls",
                "scope":{"provider":"soundcloud","account":"soundcloud","profile":"42"},
                "source_id":"source-1",
                "track_id":"track-2",
                "url":"https://example.test/playlist.m3u8",
                "duration_ms":4321,
                "codec":"aac 160k",
                "bitrate":160}""",
        )

        assertEquals(StreamSourceKind.HLS, source.kind)
        assertEquals("https://example.test/playlist.m3u8", source.url)
        assertEquals("soundcloud", source.scope.provider)
        assertEquals(4321L, source.durationMs)
        assertEquals("aac 160k", source.codec)
    }

    @Test
    fun anUnknownSourceKindIsRefusedRatherThanGuessed() {
        val refused = runCatching {
            decodeSource(
                """{"kind":"rtsp",
                    "scope":{"provider":"soundcloud","account":"soundcloud","profile":"42"},
                    "source_id":"source-1",
                    "track_id":"track-2",
                    "url":"https://example.test/stream"}""",
            )
        }

        assertTrue(refused.isFailure)
    }

    @Test
    fun theCredentialIsCarriedAsTheProviderWroteIt() {
        val element = json.parseToJsonElement(
            """{"credential":"{\"cookies\":{\"oauth_token\":\"2-123456-abcdefghijklmnopqrstuvwxyz\"}}"}""",
        ) as JsonObject
        val credential = json.decodeFromJsonElement(AccountCredential.serializer(), element)

        assertEquals(
            "{\"cookies\":{\"oauth_token\":\"2-123456-abcdefghijklmnopqrstuvwxyz\"}}",
            credential.credential,
        )
    }
}
