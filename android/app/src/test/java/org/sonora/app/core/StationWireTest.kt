package org.sonora.app.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.core.model.StationKeeper
import org.sonora.app.ui.stations.streams

/** Pins the JSON shapes of the radio stations and the rules the list of them follows. */
class StationWireTest {
    @Test
    fun stationsDecodeTheRustShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": [
                {
                  "id": "station-1",
                  "name": "Example Radio",
                  "address": "https://example.test/stream.mp3",
                  "homepage": "https://example.test/",
                  "cover": "https://example.test/logo.png"
                }
              ]
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val stations = CoreJson.json.decodeFromJsonElement(
            ListSerializer(Station.serializer()),
            value,
        )

        assertEquals(1, stations.size)
        val station = stations.first()
        assertEquals("station-1", station.id)
        assertEquals("Example Radio", station.name)
        assertEquals("https://example.test/stream.mp3", station.address)
        assertEquals("https://example.test/", station.homepage)
        assertEquals("https://example.test/logo.png", station.cover)
        assertEquals(StationKeeper.OWN, station.keeper)
    }

    @Test
    fun aStationListDecodesTheRustShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": [
                {
                  "name": "Example Radio",
                  "address": "https://example.test/stream.mp3",
                  "homepage": null,
                  "cover": null
                }
              ]
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val drafts = CoreJson.json.decodeFromJsonElement(
            ListSerializer(StationDraft.serializer()),
            value,
        )

        assertEquals(1, drafts.size)
        assertEquals("Example Radio", drafts.first().name)
        assertEquals("https://example.test/stream.mp3", drafts.first().address)
        assertNull(drafts.first().homepage)
    }

    @Test
    fun aStationPlaysFromTheAddressItNames() {
        val station = Station(
            id = "station-1",
            name = "Example Radio",
            address = "https://example.test/stream.mp3",
        )

        val track = station.track()

        assertEquals("station:https://example.test/stream.mp3", track.id)
        assertEquals("Example Radio", track.name)
        assertTrue(track.playable)
    }

    @Test
    fun aStationShowsTheHostItPlaysFrom() {
        val station = Station(
            id = "station-1",
            name = "Example Radio",
            address = "https://www.example.test/stream.mp3",
        )

        assertEquals("example.test", station.caption)
    }

    @Test
    fun aStationWithAWebsiteOfItsOwnShowsThat() {
        val station = Station(
            id = "station-1",
            name = "Example Radio",
            address = "https://stream.example.test/stream.mp3",
            homepage = "https://example.test/",
        )

        assertEquals("example.test", station.caption)
    }

    @Test
    fun aStationOfTheProviderAndOneOfTheAppAreToldApart() {
        val own = Station(id = "station-1", name = "Own", address = "https://own.test/s")
        val provider = own.copy(keeper = StationKeeper.PROVIDER)

        assertFalse(own.key == provider.key)
    }

    @Test
    fun onlyAWebAddressCanBePlayed() {
        assertTrue(streams("https://example.test/stream.mp3"))
        assertTrue(streams("http://example.test/stream.mp3"))
        assertFalse(streams("example.test/stream.mp3"))
        assertFalse(streams("ftp://example.test/stream.mp3"))
        assertFalse(streams(""))
    }
}
