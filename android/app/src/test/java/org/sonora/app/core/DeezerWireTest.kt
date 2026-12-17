package org.sonora.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.AccountCredential
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/** Pins the wire shape of the Deezer sources and credential the native runtime answers with. */
class DeezerWireTest {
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
    fun anEncryptedSourceIsReadAsOne() {
        val source = decodeSource(
            """{"kind":"encrypted",
                "scope":{"provider":"deezer","account":"deezer","profile":"42"},
                "source_id":"source-1",
                "track_id":"track-2",
                "url":"https://example.test/stream.mp3",
                "cipher":"bf_cbc_stripe",
                "key":"30313233343536373839616263646566",
                "duration_ms":4321,
                "mime_type":"audio/mpeg",
                "codec":"mp3 320k",
                "bitrate":320}""",
        )

        assertEquals(StreamSourceKind.ENCRYPTED, source.kind)
        assertEquals("bf_cbc_stripe", source.cipher)
        assertEquals("30313233343536373839616263646566", source.key)
        assertEquals("audio/mpeg", source.mimeType)
        assertEquals("mp3 320k", source.codec)
    }

    @Test
    fun theCredentialIsCarriedAsTheProviderWroteIt() {
        val element = json.parseToJsonElement(
            """{"credential":"{\"arl\":\"0123456789abcdef\",\"profile\":null}"}""",
        ) as JsonObject
        val credential = json.decodeFromJsonElement(AccountCredential.serializer(), element)

        assertEquals(
            "{\"arl\":\"0123456789abcdef\",\"profile\":null}",
            credential.credential,
        )
    }

    @Test
    fun anUnknownSourceKindIsRefusedRatherThanGuessed() {
        val refused = runCatching {
            decodeSource(
                """{"kind":"rtsp",
                    "scope":{"provider":"deezer","account":"deezer","profile":"42"},
                    "source_id":"source-1",
                    "track_id":"track-2",
                    "url":"https://example.test/stream"}""",
            )
        }

        assertTrue(refused.isFailure)
    }
}
