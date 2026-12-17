package org.sonora.app.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.PinTarget

/** Pins the JSON shapes of the pins and the rules the list of them follows. */
class PinWireTest {
    @Test
    fun pinTargetsDecodeTheRustShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": [
                {
                  "id": "playlist-3",
                  "name": "Evening",
                  "subtitle": "A Listener",
                  "cover": "https://example.test/cover.jpg",
                  "kind": "playlist",
                  "pinned": true
                }
              ]
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val targets = CoreJson.json.decodeFromJsonElement(
            ListSerializer(PinTarget.serializer()),
            value,
        )

        assertEquals(1, targets.size)
        val target = targets.first()
        assertEquals("playlist-3", target.id)
        assertEquals("Evening", target.name)
        assertEquals("A Listener", target.subtitle)
        assertEquals("playlist", target.kind)
        assertTrue(target.pinned)
    }

    @Test
    fun aPinnedRowKeepsTheNameAndThePictureItWasPinnedWith() {
        val rows = PinnedRows().withPinned(
            Pin(
                kind = Pin.KIND_ALBUM,
                id = "album-2",
                name = "An Album",
                subtitle = "An Artist",
                cover = "https://example.test/cover.jpg",
            ),
            pinned = true,
        )

        assertTrue(rows.holds(Pin.KIND_ALBUM, "album-2"))
        assertFalse(rows.holds(Pin.KIND_ALBUM, "album-3"))
        assertEquals("An Album", rows.entries.single().name)
        assertEquals("https://example.test/cover.jpg", rows.entries.single().cover)
    }

    @Test
    fun aRowPinnedTwiceIsPinnedOnce() {
        val pin = Pin(kind = Pin.KIND_PLAYLIST, id = "playlist-1", name = "A List")

        val rows = PinnedRows().withPinned(pin, pinned = true).withPinned(pin, pinned = true)

        assertEquals(1, rows.entries.size)
    }

    @Test
    fun aRowTheProviderPinnedJoinsTheList() {
        val rows = PinnedRows().withProviderPins(
            listOf(
                PinTarget(
                    kind = "artist",
                    id = "artist-4",
                    name = "An Artist",
                    pinned = true,
                ),
            ),
        )

        assertTrue(rows.holds(Pin.KIND_ARTIST, "artist-4"))
        assertEquals(setOf("artist:artist-4"), rows.providerKeys)
    }

    @Test
    fun aRowTheProviderDroppedLeavesTheList() {
        val pinned = PinnedRows().withProviderPins(
            listOf(
                PinTarget(
                    kind = "artist",
                    id = "artist-4",
                    name = "An Artist",
                    pinned = true,
                ),
            ),
        )

        val dropped = pinned.withProviderPins(
            listOf(
                PinTarget(
                    kind = "artist",
                    id = "artist-4",
                    name = "An Artist",
                    pinned = false,
                ),
            ),
        )

        assertFalse(dropped.holds(Pin.KIND_ARTIST, "artist-4"))
        assertTrue(dropped.providerKeys.isEmpty())
    }

    @Test
    fun aRowSonoraPinnedItselfStaysPutWhenTheProviderDoesNotListIt() {
        val pinned = PinnedRows().withPinned(
            Pin(kind = Pin.KIND_SONG, id = "track-7", name = "A Song"),
            pinned = true,
        )

        val unchanged = pinned.withProviderPins(emptyList())

        assertTrue(unchanged.holds(Pin.KIND_SONG, "track-7"))
    }

    @Test
    fun aRowTheProviderPinnedIsNotPinnedTwice() {
        val target = PinTarget(
            kind = "playlist",
            id = "playlist-1",
            name = "A List",
            pinned = true,
        )

        val rows = PinnedRows()
            .withPinned(Pin(kind = Pin.KIND_PLAYLIST, id = "playlist-1", name = "A List"), true)
            .withProviderPins(listOf(target))

        assertEquals(1, rows.entries.size)
    }
}
