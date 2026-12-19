package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ScrobbleEvent
import org.sonora.app.core.model.ScrobbleLinkKind
import org.sonora.app.core.model.ScrobbleLinkStatus
import org.sonora.app.core.model.ScrobbleSecret
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.core.model.Track

/** Pins the wire shape of the scrobbling the native bridge serves. */
class ScrobbleWireTest {
    private val json = CoreJson.json

    @Test
    fun `the services say how each one is linked and whether it is linked already`() {
        val services = json.decodeFromString<List<ScrobbleService>>(
            """
            [
              {
                "id": "lastfm",
                "link": "keys",
                "signup": "https://www.last.fm/api/account/create",
                "linked": true,
                "account": "A Listener",
                "enabled": true,
                "refused": false
              },
              {
                "id": "librefm",
                "link": "browser",
                "signup": null,
                "linked": false,
                "account": null,
                "enabled": false,
                "refused": true
              }
            ]
            """.trimIndent(),
        )

        assertEquals(2, services.size)
        val lastfm = services.first()
        assertEquals("lastfm", lastfm.id)
        assertEquals(ScrobbleLinkKind.KEYS, lastfm.link)
        assertEquals("https://www.last.fm/api/account/create", lastfm.signup)
        assertTrue(lastfm.linked)
        assertEquals("A Listener", lastfm.account)
        assertTrue(lastfm.enabled)
        assertFalse(lastfm.refused)

        val librefm = services.last()
        assertEquals(ScrobbleLinkKind.BROWSER, librefm.link)
        assertNull(librefm.signup)
        assertFalse(librefm.linked)
        assertFalse(librefm.enabled)
        assertTrue(librefm.refused)
    }

    @Test
    fun `a link that waits for the browser says where it is approved`() {
        val state = json.decodeFromString<org.sonora.app.core.model.ScrobbleLinkState>(
            """
            {
              "state": "waiting",
              "url": "https://www.last.fm/api/auth/?api_key=key",
              "account": null,
              "error": null
            }
            """.trimIndent(),
        )

        assertEquals(ScrobbleLinkStatus.WAITING, state.state)
        assertEquals("https://www.last.fm/api/auth/?api_key=key", state.url)
        assertNull(state.account)
    }

    @Test
    fun `a link that came back carries the account the app keeps encrypted`() {
        val state = json.decodeFromString<org.sonora.app.core.model.ScrobbleLinkState>(
            """
            {
              "state": "ready",
              "url": null,
              "account": "{\"session\":\"a-session\"}",
              "error": null
            }
            """.trimIndent(),
        )

        assertEquals(ScrobbleLinkStatus.READY, state.state)
        assertEquals("{\"session\":\"a-session\"}", state.account)
    }

    @Test
    fun `a link that failed says what went wrong`() {
        val state = json.decodeFromString<org.sonora.app.core.model.ScrobbleLinkState>(
            """
            {
              "state": "failed",
              "url": null,
              "account": null,
              "error": "the browser did not come back in time"
            }
            """.trimIndent(),
        )

        assertEquals(ScrobbleLinkStatus.FAILED, state.state)
        assertEquals("the browser did not come back in time", state.error)
    }

    @Test
    fun `the secret a service is given says what kind it is`() {
        val keys = CoreJson.requestJson.encodeToString(
            ScrobbleSecret.serializer(),
            ScrobbleSecret.Keys(key = "a-key", secret = "a-secret"),
        )
        assertEquals("""{"kind":"keys","key":"a-key","secret":"a-secret"}""", keys)

        val none = CoreJson.requestJson.encodeToString(
            ScrobbleSecret.serializer(),
            ScrobbleSecret.None,
        )
        assertEquals("""{"kind":"none"}""", none)
    }

    @Test
    fun `the event the player sends says which song began and where it stands`() {
        val body = CoreJson.requestJson.encodeToString(
            ScrobbleEvent.serializer(),
            ScrobbleEvent.Begin(
                track = Track(
                    id = "track-1",
                    name = "A song",
                    artists = listOf("An artist"),
                    durationMs = 180_000,
                ),
                shuffle = true,
                muted = false,
                positionMs = 42_000,
            ),
        )

        assertTrue(body.contains("\"kind\":\"begin\""))
        assertTrue(body.contains("\"position_ms\":42000"))
        assertTrue(body.contains("\"shuffle\":true"))
        assertTrue(body.contains("\"muted\":false"))
        assertTrue(body.contains("\"artists\":[\"An artist\"]"))
    }

    @Test
    fun `track serialization preserves artists array and nullable fields`() {
        val encoding = kotlinx.serialization.json.Json { encodeDefaults = true }
        val body = encoding.encodeToString(
            Track.serializer(),
            Track(
                id = null,
                name = "A song",
                artists = listOf("Daft Punk", "Julian Casablancas"),
                durationMs = null,
            ),
        )

        assertTrue(body.contains("\"artists\":[\"Daft Punk\",\"Julian Casablancas\"]"))
        assertTrue(body.contains("\"id\":null"))
        assertTrue(body.contains("\"durationMs\":null"))
        assertFalse(body.contains("\"id\":\"\""))
        assertFalse(body.contains("\"durationMs\":0"))
    }

    @Test
    fun `the end of a play says whether the listener moved on`() {
        val skipped = CoreJson.requestJson.encodeToString(
            ScrobbleEvent.serializer(),
            ScrobbleEvent.End(skipped = true),
        )
        assertEquals("""{"kind":"end","skipped":true}""", skipped)

        val finished = CoreJson.requestJson.encodeToString(
            ScrobbleEvent.serializer(),
            ScrobbleEvent.End(skipped = false),
        )
        assertEquals("""{"kind":"end","skipped":false}""", finished)
    }
}
