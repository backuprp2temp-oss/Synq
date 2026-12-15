package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.AlbumCatalogue
import org.sonora.app.core.model.ArtistCatalogue
import org.sonora.app.core.model.CreditSection
import org.sonora.app.core.model.TrackDetail

/** Pins the wire shape of the song page and the rails that fill the detail pages. */
class TrackDetailTest {
    @Test
    fun `a song page keeps its counts and its credits`() {
        val detail = CoreJson.json.decodeFromString(
            TrackDetail.serializer(),
            """
            {
              "track": {"id": "track-1", "title": "A Song"},
              "album": {"id": "album-1", "title": "An Album"},
              "description": "A quiet song.",
              "label": "A Label",
              "engagement": {"likes": 12, "comments": 3, "closed": true},
              "credits": [
                {"name": "A Writer", "role": "Composer", "section": "writing"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("track-1", detail.track.id)
        assertEquals("An Album", detail.album?.name)
        assertEquals("A quiet song.", detail.description)
        assertEquals("A Label", detail.label)
        assertEquals(12L, detail.engagement.likes)
        assertEquals(null, detail.engagement.reposts)
        assertEquals(3L, detail.engagement.comments)
        assertTrue(detail.engagement.closed)
        assertEquals("A Writer", detail.credits.first().name)
        assertEquals(CreditSection.WRITING, detail.credits.first().section)
    }

    @Test
    fun `a song page without a description still reads`() {
        val detail = CoreJson.json.decodeFromString(
            TrackDetail.serializer(),
            """{"track":{"id":"track-1"}}""",
        )

        assertEquals("track-1", detail.track.id)
        assertEquals(null, detail.description)
        assertEquals(emptyList<Any>(), detail.credits)
    }

    @Test
    fun `a release rail keeps both of its lists`() {
        val catalogue = CoreJson.json.decodeFromString(
            AlbumCatalogue.serializer(),
            """
            {
              "also_like": [{"id": "album-2", "title": "Another Album"}],
              "similar": [{"id": "artist-2", "title": "Another Artist"}]
            }
            """.trimIndent(),
        )

        assertEquals("Another Album", catalogue.alsoLike.first().name)
        assertEquals("Another Artist", catalogue.similar.first().name)
    }

    @Test
    fun `an artist rail keeps every list`() {
        val catalogue = CoreJson.json.decodeFromString(
            ArtistCatalogue.serializer(),
            """
            {
              "albums": [{"id": "album-2", "title": "Another Album"}],
              "top_tracks": [{"id": "track-2", "title": "Another Song"}],
              "appears_on": [{"id": "album-3", "title": "A Third Album"}],
              "playlists": [{"id": "playlist-2", "title": "Another Playlist"}]
            }
            """.trimIndent(),
        )

        assertEquals("Another Album", catalogue.albums.first().name)
        assertEquals("Another Song", catalogue.topTracks.first().name)
        assertEquals("A Third Album", catalogue.appearsOn.first().name)
        assertEquals("Another Playlist", catalogue.playlists.first().name)
    }
}
