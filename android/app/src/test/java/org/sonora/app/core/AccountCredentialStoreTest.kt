package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins what the encrypted store keeps of one provider account. */
class AccountCredentialStoreTest {
    private val plex = StoredAccount(
        provider = "plex",
        server = "Living Room",
        username = "listener",
        password = "",
        deviceId = "",
        device = "",
        credential = "{\"token\":\"plex-token\"}",
    )

    @Test
    fun theProviderCredentialIsKeptAsItIs() {
        val payload = CoreJson.json.encodeToString(
            AccountCredentialPayload.serializer(),
            AccountCredentialPayload(
                server = plex.server,
                username = plex.username,
                password = plex.password,
                deviceId = plex.deviceId,
                device = plex.device,
                credential = plex.credential,
            ),
        )

        val read = CoreJson.json.decodeFromString(
            AccountCredentialPayload.serializer(),
            payload,
        )

        assertEquals("{\"token\":\"plex-token\"}", read.credential)
        assertEquals("Living Room", read.server)
    }

    @Test
    fun theSecretsStayOutOfDiagnosticOutput() {
        val shown = plex.toString()

        assertFalse(shown.contains("plex-token"))
        assertTrue(shown.contains("credential=<redacted>"))
    }
}
