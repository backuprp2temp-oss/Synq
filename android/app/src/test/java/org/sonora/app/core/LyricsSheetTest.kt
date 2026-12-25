package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.LyricsHit
import org.sonora.app.core.model.LyricsRequest
import org.sonora.app.core.model.LyricsSheet

/** Pins the wire shape of the lyrics the native bridge answers with. */
class LyricsSheetTest {
    @Test
    fun `a timed sheet keeps its lines and their words`() {
        val sheet = CoreJson.json.decodeFromString(
            LyricsSheet.serializer(),
            """
            {
              "hits": [
                {
                  "source": "Unison",
                  "credit": {"name": "Unison", "url": "https://unison.betterlyrics.org"},
                  "attribution": {
                    "page": "https://unison.betterlyrics.org/song/1",
                    "submitter": {"name": "A Person", "page": "https://unison.betterlyrics.org/user/1"}
                  },
                  "writers": ["A Writer"],
                  "title": "A Song",
                  "artist": "An Artist",
                  "synced": true,
                  "lines": [
                    {
                      "start_ms": 1500,
                      "end_ms": 3000,
                      "text": "A line",
                      "romanized": {"text": "A line", "writing_system": "japanese"},
                      "words": [{"start_ms": 1500, "end_ms": 2000, "text": "A"}]
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
        )

        val hit = sheet.best
        assertEquals("Unison", hit?.source)
        assertEquals("Unison", hit?.credit?.name)
        assertEquals("A Person", hit?.attribution?.submitter?.name)
        assertEquals(listOf("A Writer"), hit?.writers)
        assertTrue(hit?.synced == true)
        assertEquals(1_500L, hit?.lines?.first()?.startMs)
        assertEquals("japanese", hit?.lines?.first()?.romanized?.writingSystem)
        assertEquals("A", hit?.lines?.first()?.words?.first()?.text)
    }

    @Test
    fun `a plain sheet keeps its words`() {
        val sheet = CoreJson.json.decodeFromString(
            LyricsSheet.serializer(),
            """{"hits":[{"source":"YouTube Music","text":"First line\nSecond line"}]}""",
        )

        val hit = sheet.best
        assertFalse(hit?.synced == true)
        assertEquals("First line\nSecond line", hit?.text)
        assertEquals(listOf("First line", "Second line"), hit?.displayLines?.map { it.text })
    }

    @Test
    fun `a sheet without words is empty`() {
        val hit = LyricsHit(source="Unison")
        assertFalse(hit.hasContent)
    }

    @Test
    fun `lyrics request uses snake case word synced first field`() {
        val encoded = CoreJson.json.encodeToString(
            LyricsRequest.serializer(),
            LyricsRequest(wordSyncedFirst = false),
        )
        assertTrue(encoded.contains("\"word_synced_first\":false"))
    }
}
