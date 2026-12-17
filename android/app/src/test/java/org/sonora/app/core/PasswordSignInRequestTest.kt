package org.sonora.app.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.PasswordSignInRequest

/** Pins the request the native runtime reads an account with a password from. */
class PasswordSignInRequestTest {
    @Test
    fun theRequestCarriesTheCredential() {
        val request = PasswordSignInRequest(
            server = "https://media.example.test",
            username = "listener",
            password = "secret",
            deviceId = "device-1",
            device = "phone",
        )

        val json = CoreJson.requestJson.encodeToString(
            PasswordSignInRequest.serializer(),
            request,
        )
        val body = CoreJson.json.parseToJsonElement(json) as JsonObject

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
        val request = PasswordSignInRequest(
            server = "https://music.example.test",
            username = "listener",
            password = "secret",
        )

        val json = CoreJson.requestJson.encodeToString(
            PasswordSignInRequest.serializer(),
            request,
        )
        val body = CoreJson.json.parseToJsonElement(json) as JsonObject

        assertEquals(JsonPrimitive(""), body["device_id"])
        assertEquals(JsonPrimitive(""), body["device"])
    }
}
