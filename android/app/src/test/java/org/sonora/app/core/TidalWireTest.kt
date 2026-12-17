package org.sonora.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.AccountCredential
import org.sonora.app.core.model.TidalLink
import org.sonora.app.core.model.TidalSignIn

/** Pins the wire shape of the Tidal sign-in the native runtime answers with. */
class TidalWireTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    private fun decode(body: String): TidalSignIn {
        val element = json.parseToJsonElement(body) as JsonObject
        return json.decodeFromJsonElement(TidalSignIn.serializer(), element)
    }

    @Test
    fun aSignInThatWaitsForTheListenerCarriesTheCodeAndTheAddress() {
        val state = decode(
            """{"state":"pending","code":"ABCD","url":"https://link.tidal.com/ABCD"}""",
        )

        assertEquals(TidalSignIn.Pending("ABCD", "https://link.tidal.com/ABCD"), state)
    }

    @Test
    fun aSignInThatIsNotRunningIsIdle() {
        val state = decode("""{"state":"idle"}""")

        assertEquals(TidalSignIn.Idle, state)
    }

    @Test
    fun anOpenAccountCarriesTheCredentialTheAppKeeps() {
        val state = decode(
            """{"state":"ready","credential":"{\"refresh_token\":\"refresh\"}",
                "account":"listener"}""",
        )

        val ready = state as TidalSignIn.Ready
        assertEquals("{\"refresh_token\":\"refresh\"}", ready.credential)
        assertEquals("listener", ready.account)
    }

    @Test
    fun anUnknownStateIsRefusedRatherThanGuessed() {
        val refused = runCatching { decode("""{"state":"unknown"}""") }

        assertTrue(refused.isFailure)
    }

    @Test
    fun theSignInCarriesTheCodeAndTheAddressItIsApprovedAt() {
        val element = json.parseToJsonElement(
            """{"code":"ABCD","url":"https://link.tidal.com/ABCD"}""",
        ) as JsonObject
        val link = json.decodeFromJsonElement(TidalLink.serializer(), element)

        assertEquals("ABCD", link.code)
        assertEquals("https://link.tidal.com/ABCD", link.url)
    }

    @Test
    fun theRenewedCredentialIsCarriedAsTheProviderWroteIt() {
        val element = json.parseToJsonElement(
            """{"credential":"{\"refresh_token\":\"renewed\"}"}""",
        ) as JsonObject
        val credential = json.decodeFromJsonElement(AccountCredential.serializer(), element)

        assertEquals("{\"refresh_token\":\"renewed\"}", credential.credential)
    }
}
