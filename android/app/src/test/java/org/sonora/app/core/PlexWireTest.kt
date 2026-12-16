package org.sonora.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.PlexSection
import org.sonora.app.core.model.PlexServer
import org.sonora.app.core.model.PlexSignIn

/** Pins the wire shape of the Plex sign-in the native runtime answers with. */
class PlexWireTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    private fun decode(body: String): PlexSignIn {
        val element = json.parseToJsonElement(body) as JsonObject
        return json.decodeFromJsonElement(PlexSignIn.serializer(), element)
    }

    @Test
    fun aSignInThatWaitsForTheListenerCarriesTheCode() {
        val state = decode("""{"state":"pending","code":"ABCD"}""")

        assertEquals(PlexSignIn.Pending("ABCD"), state)
    }

    @Test
    fun anAccountWithSeveralServersAsksWhichOneToUse() {
        val state = decode(
            """{"state":"choose_server","servers":[{"id":"machine-1","name":"Living Room",
                "detail":"A Friend"},{"id":"machine-2","name":"Attic","detail":null}]}""",
        )

        val servers = (state as PlexSignIn.ChooseServer).servers
        assertEquals(2, servers.size)
        assertEquals(PlexServer("machine-1", "Living Room", "A Friend"), servers[0])
        assertEquals(PlexServer("machine-2", "Attic", null), servers[1])
    }

    @Test
    fun aServerWithSeveralLibrariesAsksWhichOneToShow() {
        val state = decode(
            """{"state":"choose_section","sections":[{"key":"3","title":"Music"},
                {"key":"4","title":"Podcasts"}]}""",
        )

        val sections = (state as PlexSignIn.ChooseSection).sections
        assertEquals(2, sections.size)
        assertEquals(PlexSection("3", "Music"), sections[0])
    }

    @Test
    fun anOpenAccountCarriesTheCredentialTheAppKeeps() {
        val state = decode(
            """{"state":"ready","credential":"{\"token\":\"plex-token\"}",
                "server":"Living Room","account":"listener",
                "session":{"scope":{"provider":"plex","account":"plex","profile":"plex"}}}""",
        )

        val ready = state as PlexSignIn.Ready
        assertEquals("{\"token\":\"plex-token\"}", ready.credential)
        assertEquals("Living Room", ready.server)
        assertEquals("listener", ready.account)
    }

    @Test
    fun anUnknownStateIsRefusedRatherThanGuessed() {
        val refused = runCatching { decode("""{"state":"unknown"}""") }

        assertTrue(refused.isFailure)
    }
}
