package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.SearchHit
import org.sonora.app.core.model.SearchHitRequest
import org.sonora.app.core.model.SearchHistory
import org.sonora.app.core.model.SearchResults
import org.sonora.app.core.model.SearchSuggestions
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asSearchHitRequest

/** Pins the wire shape of the search hits the native bridge serves. */
class SearchWireTest {
    private val json = CoreJson.json

    @Test
    fun `a search hit keeps its kind and its song`() {
        val hit = json.decodeFromString<SearchHit>(
            """
            {
              "kind": "song",
              "key": "song:track-1",
              "id": "track-1",
              "title": "Yesterday",
              "detail": "The Beatles",
              "artwork": "https://example.test/cover.jpg",
              "track": {
                "id": "track-1",
                "title": "Yesterday",
                "artists": ["The Beatles"],
                "artist_refs": [{"id": "artist-1", "name": "The Beatles", "is_channel": false}],
                "album": "Help!",
                "album_id": "album-1",
                "artwork": "https://example.test/cover.jpg",
                "duration_ms": 185000,
                "playable": true
              }
            }
            """.trimIndent(),
        )

        assertEquals("song", hit.kind)
        assertEquals("song:track-1", hit.key)
        assertEquals("track-1", hit.id)
        assertEquals("Yesterday", hit.title)
        assertEquals("The Beatles", hit.detail)
        assertEquals("Yesterday", hit.track?.name)
        assertEquals("The Beatles", hit.track?.artistNames)
    }

    @Test
    fun `a page hit keeps the id it opens`() {
        val hit = json.decodeFromString<SearchHit>(
            """
            {
              "kind": "album",
              "key": "album:album-1",
              "id": "album-1",
              "title": "Help!",
              "detail": "The Beatles",
              "artwork": null,
              "track": null
            }
            """.trimIndent(),
        )

        assertEquals("album", hit.kind)
        assertEquals("album-1", hit.id)
        assertNull(hit.track)
    }

    @Test
    fun `suggestions and history keep their hits`() {
        val suggestions = json.decodeFromString<SearchSuggestions>(
            """{"hits":[{"kind":"song","key":"song:track-1","title":"Yesterday"}]}""",
        )
        val history = json.decodeFromString<SearchHistory>(
            """{"hits":[{"kind":"song","key":"song:track-2","title":"Today"}]}""",
        )

        assertEquals("Yesterday", suggestions.hits.single().title)
        assertEquals("Today", history.hits.single().title)
    }

    @Test
    fun `a search keeps the hit that fits it best`() {
        val results = json.decodeFromString<SearchResults>(
            """
            {
              "tracks": [{"id": "track-7", "title": "A Song"}],
              "albums": [],
              "artists": [],
              "playlists": [],
              "best": {"kind": "song", "key": "song:track-7", "id": "track-7", "title": "A Song"}
            }
            """.trimIndent(),
        )

        assertEquals("A Song", results.best?.title)
        assertEquals("song", results.best?.kind)
    }

    @Test
    fun `a chosen hit is sent in the shape the native core reads`() {
        val hit = SearchHit(
            kind = "song",
            key = "song:track-1",
            id = "track-1",
            title = "Yesterday",
            detail = "The Beatles",
            artwork = "https://example.test/cover.jpg",
            track = Track(
                id = "track-1",
                name = "Yesterday",
                artists = listOf("The Beatles"),
                album = "Help!",
                albumId = "album-1",
                cover = "https://example.test/cover.jpg",
                durationMs = 185000,
            ),
        )

        val request = CoreJson.requestJson.encodeToString(
            SearchHitRequest.serializer(),
            hit.asSearchHitRequest(),
        )

        assertEquals(
            """{"kind":"song","key":"song:track-1","id":"track-1","title":"Yesterday",""" +
                """"detail":"The Beatles","artwork":"https://example.test/cover.jpg",""" +
                """"track":{"id":"track-1","title":"Yesterday","artists":["The Beatles"],""" +
                """"artist_refs":[],"album":"Help!","album_id":"album-1",""" +
                """"artwork":"https://example.test/cover.jpg","duration_ms":185000,""" +
                """"playable":true}}""",
            request,
        )
    }
}
