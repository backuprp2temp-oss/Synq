package org.sonora.app.core

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

class StreamSourceProtectedTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodesWidevineProtectedSourcePayload() {
        val raw = """
            {
              "kind": "protected",
              "scope": {
                "provider": "apple",
                "account": "apple",
                "profile": "me"
              },
              "source_id": "src-42",
              "track_id": "song-99",
              "url": "https://cdn.example.test/audio.m3u8",
              "headers": {"Authorization": "Bearer tok"},
              "license_url": "https://license.example.test/acquire",
              "license_headers": {"Media-User-Token": "mut"},
              "drm_scheme": "widevine",
              "duration_ms": 180000,
              "mime_type": "application/x-mpegURL",
              "codec": "aac 256k",
              "bitrate": 256
            }
        """.trimIndent()

        val source = json.decodeFromString(StreamSource.serializer(), raw)

        assertEquals(StreamSourceKind.PROTECTED, source.kind)
        assertEquals("widevine", source.drmScheme)
        assertEquals("https://license.example.test/acquire", source.licenseUrl)
        assertEquals("mut", source.licenseHeaders["Media-User-Token"])
        assertEquals("Bearer tok", source.headers["Authorization"])
    }
}
