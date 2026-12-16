package org.sonora.app.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ServerSignInRequest

/** Pins the request the native runtime reads a self-hosted account from. */
class ServerSignInRequestTest {
    @Test
    fun theRequestNamesTheProviderAndTheCredential() {
        val request = ServerSignInRequest(
            provider = "jellyfin",
            server = "https://media.example.test",
            username = "listener",
            password = "secret",
            deviceId = "device-1",
            device = "phone",
        )

        val json = CoreJson.requestJson.encodeToString(
            ServerSignInRequest.serializer(),
            request,
        )
        val body = CoreJson.json.parseToJsonElement(json) as JsonObject

        assertEquals("jellyfin", body["provider"].toString().trim('"'))
        assertEquals("https://media.example.test", body["server"].toString().trim('"'))
        assertEquals("listener", body["username"].toString().trim('"'))
        assertEquals("secret", body["password"].toString().trim('"'))
        // The native side reads a snake_case key, so a camelCase one would be read as empty.
        assertTrue(body.containsKey("device_id"))
        assertFalse(body.containsKey("deviceId"))
        assertEquals("device-1", body["device_id"].toString().trim('"'))
        assertEquals("phone", body["device"].toString().trim('"'))
    }

    @Test
    fun aRequestWithoutADeviceStillCarriesTheKeys() {
        val request = ServerSignInRequest(
            provider = "subsonic",
            server = "https://music.example.test",
            username = "listener",
            password = "secret",
        )

        val json = CoreJson.requestJson.encodeToString(
            ServerSignInRequest.serializer(),
            request,
        )
        val body = CoreJson.json.parseToJsonElement(json) as JsonObject

        assertEquals(JsonPrimitive(""), body["device_id"])
        assertEquals(JsonPrimitive(""), body["device"])
    }
}
