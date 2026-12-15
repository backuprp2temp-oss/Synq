package org.sonora.app.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Pins the native JSON envelope behavior used by every bridge call. */
class CoreJsonTest {
    @Test
    fun `successful envelope returns its value`() {
        val value = CoreJson.envelopeValue(
            """{"ok":true,"version":2,"value":{"name":"Song"}}""",
        )

        assertEquals("Song", (value as JsonObject)["name"]?.jsonPrimitive?.content)
    }

    @Test
    fun `failed envelope surfaces the native error`() {
        val error = assertThrows(SonoraCoreException::class.java) {
            CoreJson.envelopeValue(
                """{"ok":false,"version":2,"error":"network unavailable"}""",
            )
        }

        assertEquals("network unavailable", error.message)
    }

    @Test
    fun `failed envelope keeps its error category`() {
        val error = assertThrows(SonoraCoreException::class.java) {
            CoreJson.envelopeValue(
                """{"ok":false,"version":2,"error":"offline","code":"network","retryable":true}""",
            )
        }

        assertEquals("network", error.code)
        assertEquals(true, error.retryable)
    }

    @Test
    fun `unsupported protocol version is rejected`() {
        val error = assertThrows(SonoraCoreException::class.java) {
            CoreJson.envelopeValue(
                """{"ok":true,"version":${CoreJson.PROTOCOL_VERSION + 1},"value":{}}""",
            )
        }

        assertEquals(
            "The native bridge uses protocol version ${CoreJson.PROTOCOL_VERSION + 1}, " +
                "but this app uses ${CoreJson.PROTOCOL_VERSION}",
            error.message,
        )
    }

    @Test
    fun `malformed envelope is rejected`() {
        assertThrows(SonoraCoreException::class.java) {
            CoreJson.envelopeValue("not json")
        }
    }
}
