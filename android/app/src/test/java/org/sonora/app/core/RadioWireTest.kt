package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.RadioContinuation
import org.sonora.app.core.model.RadioRequest
import org.sonora.app.core.model.RadioStation
import kotlinx.serialization.json.Json

/** Pins the wire shape of the radio stations the native bridge serves. */
class RadioWireTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `a station stretch keeps its songs, its continuation, and its lookahead`() {
        val station = json.decodeFromString<RadioStation>(
            """
            {
              "tracks": [
                {
                  "id": "track-1",
                  "title": "Track One",
                  "artists": ["Artist"],
                  "artist_refs": [],
                  "album": "",
                  "album_id": null,
                  "artwork": null,
                  "duration_ms": 1000,
                  "playable": true
                }
              ],
              "next": { "provider": "token-1", "blend": null },
              "lookahead": 10,
              "dry": 0
            }
            """.trimIndent(),
        )

        assertEquals(1, station.tracks.size)
        assertEquals("track-1", station.tracks.first().id)
        assertEquals("Track One", station.tracks.first().name)
        assertEquals("token-1", station.next?.provider)
        assertEquals(10, station.lookahead)
        assertEquals(0, station.dry)
    }

    @Test
    fun `a station stretch keeps how many stretches have come back empty`() {
        val station = json.decodeFromString<RadioStation>(
            """
            {
              "tracks": [],
              "next": null,
              "lookahead": 10,
              "dry": 2
            }
            """.trimIndent(),
        )

        assertEquals(2, station.dry)
        assertNull(station.next)
    }

    @Test
    fun `a blended station carries its seeds and its cursor`() {
        val station = json.decodeFromString<RadioStation>(
            """
            {
              "tracks": [],
              "next": { "provider": null, "blend": { "seeds": ["a", "b"], "at": 1 } },
              "lookahead": 10
            }
            """.trimIndent(),
        )

        assertNull(station.next?.provider)
        assertEquals(listOf("a", "b"), station.next?.blend?.seeds)
        assertEquals(1, station.next?.blend?.at)
    }

    @Test
    fun `a blank request asks for the station from its beginning`() {
        val request = CoreJson.requestJson.encodeToString(
            RadioRequest.serializer(),
            RadioRequest(),
        )

        assertEquals("""{"dry":0,"heard":[]}""", request)
    }

    @Test
    fun `a request carries the continuation the station gave`() {
        val request = CoreJson.requestJson.encodeToString(
            RadioRequest.serializer(),
            RadioRequest(continuation = RadioContinuation(provider = "token-1")),
        )

        assertEquals(
            """{"continuation":{"provider":"token-1"},"dry":0,"heard":[]}""",
            request,
        )
    }

    @Test
    fun `a request carries what the queue has heard and how long it has been dry`() {
        val request = CoreJson.requestJson.encodeToString(
            RadioRequest.serializer(),
            RadioRequest(dry = 2, heard = listOf("track-1", "track-2")),
        )

        assertEquals(
            """{"dry":2,"heard":["track-1","track-2"]}""",
            request,
        )
    }
}
