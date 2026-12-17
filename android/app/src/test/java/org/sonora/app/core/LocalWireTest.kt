package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.LocalLibrary
import org.sonora.app.core.model.LocalSong

/** Pins the wire shape of the files the listener keeps on the device. */
class LocalWireTest {
    private val json = CoreJson.json
    private val requestJson = CoreJson.requestJson

    @Test
    fun `a song of the device keeps the fields the native core shapes it with`() {
        val song = json.decodeFromString<LocalSong>(
            """
            {
              "id": "42",
              "title": "Airbag",
              "artist": "Radiohead",
              "album_artist": "Radiohead",
              "album": "OK Computer",
              "album_key": "17",
              "artist_key": "88",
              "duration_ms": 284000,
              "uri": "content://media/external/audio/media/42",
              "mime": "audio/mpeg",
              "year": 1997,
              "number": 1,
              "disc": 1,
              "artwork": "content://media/external/audio/albumart/17"
            }
            """.trimIndent(),
        )

        assertEquals("42", song.id)
        assertEquals("Airbag", song.title)
        assertEquals("Radiohead", song.artist)
        assertEquals("Radiohead", song.albumArtist)
        assertEquals("OK Computer", song.album)
        assertEquals("17", song.albumKey)
        assertEquals("88", song.artistKey)
        assertEquals(284_000L, song.durationMs)
        assertEquals("content://media/external/audio/media/42", song.uri)
        assertEquals("audio/mpeg", song.mime)
        assertEquals(1997, song.year)
        assertEquals(1, song.number)
        assertEquals(1, song.disc)
    }

    @Test
    fun `a song the native core knows nothing about still reads`() {
        val song = json.decodeFromString<LocalSong>("{}")

        assertEquals("", song.id)
        assertEquals("", song.uri)
        assertEquals(0L, song.durationMs)
    }

    @Test
    fun `the songs of the device are sent with every field the native core reads`() {
        val song = LocalSong(
            id = "42",
            title = "Airbag",
            artist = "Radiohead",
            album = "OK Computer",
            albumKey = "17",
            durationMs = 284_000,
            uri = "content://media/external/audio/media/42",
        )

        val encoded = requestJson.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(LocalSong.serializer()),
            listOf(song),
        )

        assertTrue(encoded.contains("\"id\":\"42\""))
        assertTrue(encoded.contains("\"title\":\"Airbag\""))
        assertTrue(encoded.contains("\"artist\":\"Radiohead\""))
        assertTrue(encoded.contains("\"album\":\"OK Computer\""))
        assertTrue(encoded.contains("\"album_key\":\"17\""))
        assertTrue(encoded.contains("\"duration_ms\":284000"))
        assertTrue(encoded.contains("\"uri\":\"content://media/external/audio/media/42\""))
    }

    @Test
    fun `the counts of the device come back from the native core`() {
        val library = json.decodeFromString<LocalLibrary>(
            """
            {
              "songs": 12,
              "albums": 3,
              "artists": 2
            }
            """.trimIndent(),
        )

        assertEquals(12, library.songs)
        assertEquals(3, library.albums)
        assertEquals(2, library.artists)
    }

    @Test
    fun `a local source plays from where the platform keeps the file`() {
        val source = json.decodeFromString<org.sonora.app.core.model.StreamSource>(
            """
            {
              "scope": {
                "provider": "youtube",
                "account": "youtube",
                "profile": "guest"
              },
              "source_id": "source-1",
              "track_id": "local:content://media/external/audio/media/42",
              "kind": "local",
              "uri": "content://media/external/audio/media/42",
              "duration_ms": 284000,
              "mime_type": "audio/mpeg"
            }
            """.trimIndent(),
        )

        assertEquals(
            org.sonora.app.core.model.StreamSourceKind.LOCAL,
            source.kind,
        )
        assertEquals("content://media/external/audio/media/42", source.url)
        assertEquals(284_000L, source.durationMs)
        assertTrue(source.headers.isEmpty())
        assertFalse(source.kind == org.sonora.app.core.model.StreamSourceKind.HTTP)
    }
}
