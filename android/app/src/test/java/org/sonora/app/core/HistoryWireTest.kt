package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.History
import org.sonora.app.core.model.PlayedTrackRequest
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asPlayedTrackRequest

/** Pins the wire shape of the listening history the native bridge serves. */
class HistoryWireTest {
    private val json = CoreJson.json

    @Test
    fun `a history keeps its plays and the time they were made`() {
        val history = json.decodeFromString<History>(
            """
            {
              "plays": [
                {
                  "track": {
                    "id": "track-1",
                    "title": "Yesterday",
                    "artists": ["The Beatles"],
                    "artist_refs": [],
                    "album": "Help!",
                    "album_id": null,
                    "artwork": null,
                    "duration_ms": 185000,
                    "playable": true
                  },
                  "played_at": 1700000000
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(1, history.plays.size)
        assertEquals("track-1", history.plays.first().track.id)
        assertEquals("Yesterday", history.plays.first().track.name)
        assertEquals(1700000000L, history.plays.first().playedAt)
    }

    @Test
    fun `a play the provider reported without a time keeps no time`() {
        val history = json.decodeFromString<History>(
            """
            {
              "plays": [
                {
                  "track": { "id": "track-1", "title": "Yesterday" },
                  "played_at": null
                }
              ]
            }
            """.trimIndent(),
        )

        assertNull(history.plays.first().playedAt)
    }

    @Test
    fun `a played song carries what the log stores`() {
        val request = CoreJson.requestJson.encodeToString(
            PlayedTrackRequest.serializer(),
            PlayedTrackRequest(
                id = "track-1",
                name = "Yesterday",
                artists = listOf("The Beatles"),
                album = "Help!",
                durationMs = 185000,
            ),
        )

        assertEquals(
            """{"id":"track-1","name":"Yesterday","playable":true,"artists":["The Beatles"],""" +
                """"artist_refs":[],"album":"Help!","duration_ms":185000,"explicit":false}""",
            request,
        )
    }

    @Test
    fun `a played song keeps the artists that identify their pages`() {
        val track = Track(
            id = "track-1",
            name = "Yesterday",
            artists = listOf("The Beatles"),
            artistRefs = listOf(
                org.sonora.app.core.model.ArtistRef(id = "artist-1", name = "The Beatles"),
            ),
            album = "Help!",
            albumId = "album-1",
            cover = "https://example.test/cover.jpg",
            durationMs = 185000,
        )

        val request = track.asPlayedTrackRequest()

        assertEquals("track-1", request.id)
        assertEquals(listOf("The Beatles"), request.artists)
        assertEquals("artist-1", request.artistRefs.first().id)
        assertEquals("album-1", request.albumId)
        assertEquals(185000, request.durationMs)
    }
}
