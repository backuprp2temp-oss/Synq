package org.sonora.app.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.AiMarkRequest
import org.sonora.app.core.model.ArtistRef
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asAiMarkRequest

/** Pins the JSON shape the bridge reads the songs of a queue by. */
class AiMarkWireTest {
    @Test
    fun theSongsAskedAboutKeepWhatTheProviderJudgesThemBy() {
        val track = Track(
            id = "track-1",
            name = "A Song",
            artists = listOf("An Artist"),
            artistRefs = listOf(
                ArtistRef(id = "artist-1", name = "A Channel", channel = true),
            ),
            albumId = "album-1",
            ai = true,
        )

        val raw = CoreJson.requestJson.encodeToString(
            ListSerializer(AiMarkRequest.serializer()),
            listOf(track.asAiMarkRequest()),
        )
        val song = CoreJson.json.parseToJsonElement(raw).jsonArray[0].jsonObject

        assertEquals("track-1", song["id"]?.jsonPrimitive?.content)
        assertEquals("A Song", song["title"]?.jsonPrimitive?.content)
        assertEquals("album-1", song["album_id"]?.jsonPrimitive?.content)
        assertEquals(true, song["ai"]?.jsonPrimitive?.content?.toBoolean())
        val artist = song["artist_refs"]?.jsonArray?.first()?.jsonObject ?: JsonObject(emptyMap())
        assertEquals("A Channel", artist["name"]?.jsonPrimitive?.content)
        assertEquals(true, artist["is_channel"]?.jsonPrimitive?.content?.toBoolean())
    }

    @Test
    fun theSongsTheProviderMarksAreNamedByTheirOwnId() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": ["track-2", "track-3"]
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val marked = CoreJson.json.decodeFromJsonElement(
            ListSerializer(String.serializer()),
            value,
        )

        assertEquals(setOf("track-2", "track-3"), marked.toSet())
        assertTrue(marked.contains("track-2"))
    }
}
