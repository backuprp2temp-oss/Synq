package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.CoverQuery
import org.sonora.app.core.model.PublicCover

/** Pins the wire shape of the public covers the native bridge serves. */
class CoverWireTest {
    private val json = CoreJson.json

    @Test
    fun `a lookup carries the artist, the album and the title of the song`() {
        val body = CoreJson.requestJson.encodeToString(
            CoverQuery.serializer(),
            CoverQuery(
                artists = listOf("The Beatles", "Paul McCartney"),
                album = "Abbey Road",
                title = "Come Together",
            ),
        )

        val query = json.decodeFromString<CoverQuery>(body)
        assertEquals(listOf("The Beatles", "Paul McCartney"), query.artists)
        assertEquals("Abbey Road", query.album)
        assertEquals("Come Together", query.title)
    }

    @Test
    fun `a cover answers with the address anyone can fetch it from`() {
        val cover = json.decodeFromString<PublicCover>(
            """
            {
              "url": "https://cdn.example.com/cover.jpg"
            }
            """.trimIndent(),
        )

        assertEquals("https://cdn.example.com/cover.jpg", cover.url)
    }

    @Test
    fun `a catalogue with no cover for the song answers with nothing`() {
        val cover = json.decodeFromString<PublicCover>(
            """
            {
              "url": null
            }
            """.trimIndent(),
        )

        assertNull(cover.url)
    }
}
