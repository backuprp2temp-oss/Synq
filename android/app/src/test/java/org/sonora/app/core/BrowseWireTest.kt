package org.sonora.app.core

import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.GenreDetail
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.SectionLink

/** Pins the JSON shapes of the provider's browse pages. */
class BrowseWireTest {
    @Test
    fun aShelfNamesThePageItsHeadingOpens() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "listen_again": [],
                "quick_picks": [],
                "sections": [{
                  "title": "Fresh",
                  "items": [],
                  "more": {"kind": "shelf", "id": "shelf-1"}
                }]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val feed = CoreJson.json.decodeFromJsonElement(HomeFeed.serializer(), value)
        val more = feed.sections.single().more

        assertTrue(requireNotNull(more).isShelf)
        assertEquals("shelf-1", more.id)
    }

    @Test
    fun aShelfWithoutAPageOfItsOwnNamesNone() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "listen_again": [],
                "quick_picks": [],
                "sections": [{"title": "Fresh", "items": [], "more": null}]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val feed = CoreJson.json.decodeFromJsonElement(HomeFeed.serializer(), value)

        assertNull(feed.sections.single().more)
    }

    @Test
    fun aCategoryKeepsItsShelvesAndTheirTracks() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "genre_id": "pop",
                "title": "Pop",
                "cover": "https://example.test/pop.jpg",
                "featured": [],
                "sections": [{
                  "title": "Fresh",
                  "items": [{
                    "kind": "track",
                    "track": {
                      "id": "track-7",
                      "title": "A Song",
                      "artists": ["An Artist"],
                      "artist_refs": [],
                      "album": "",
                      "album_id": null,
                      "artwork": null,
                      "duration_ms": 1234,
                      "playable": true
                    }
                  }],
                  "more": {"kind": "picks"}
                }]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val detail = CoreJson.json.decodeFromJsonElement(GenreDetail.serializer(), value)

        assertEquals("pop", detail.id)
        assertEquals("Pop", detail.name)
        assertEquals("https://example.test/pop.jpg", detail.cover)
        assertEquals("A Song", detail.sections.single().items.single().track?.name)
        assertTrue(requireNotNull(detail.sections.single().more).isPicks)
    }

    @Test
    fun aLinkNamesThePageItOpens() {
        assertTrue(SectionLink(kind = "shelf", id = "shelf-1").isShelf)
        assertTrue(SectionLink(kind = "releases").isReleases)
        assertTrue(SectionLink(kind = "picks").isPicks)
        assertFalse(SectionLink(kind = "shelf", id = null).isShelf)
        assertFalse(SectionLink(kind = "shelf", id = " ").isShelf)
    }
}
