package org.sonora.app.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.sonora.app.core.model.PlaylistOrderRequest

/** Pins the playlist order request the native bridge reads. */
class PlaylistOrderRequestTest {
    @Test
    fun `the request names the playlist the way the native bridge reads it`() {
        val encoded = CoreJson.requestJson.encodeToString(
            PlaylistOrderRequest.serializer(),
            PlaylistOrderRequest(
                playlistId = "playlist-3",
                seen = listOf("a", "b", "c"),
                wanted = listOf("c", "a", "b"),
            ),
        )

        val json = CoreJson.requestJson.parseToJsonElement(encoded) as JsonObject
        assertEquals("playlist-3", json["playlist_id"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("a", "b", "c"),
            json["seen"]?.jsonArray?.map { it.jsonPrimitive.content },
        )
        assertEquals(
            listOf("c", "a", "b"),
            json["wanted"]?.jsonArray?.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun `a request without an order still names its playlist`() {
        val encoded = CoreJson.requestJson.encodeToString(
            PlaylistOrderRequest.serializer(),
            PlaylistOrderRequest(playlistId = "playlist-3"),
        )

        val json = CoreJson.requestJson.parseToJsonElement(encoded) as JsonObject
        assertEquals("playlist-3", json["playlist_id"]?.jsonPrimitive?.content)
        assertEquals(emptyList<String>(), json["seen"]?.jsonArray?.map { it.jsonPrimitive.content })
        assertEquals(emptyList<String>(), json["wanted"]?.jsonArray?.map { it.jsonPrimitive.content })
    }
}
