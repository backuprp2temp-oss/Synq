package org.sonora.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** JSON decoding shared by every native call. */
internal object CoreJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    /** Returns the value from a successful `{ok:true,value:…}` envelope. */
    fun envelopeValue(raw: String): JsonElement {
        val root = try {
            json.parseToJsonElement(raw)
        } catch (error: Exception) {
            throw SonoraCoreException("The native bridge returned invalid JSON", error)
        }

        val envelope = root as? JsonObject
            ?: throw SonoraCoreException("The native bridge returned a JSON value instead of an envelope")
        val ok = (envelope["ok"] as? JsonPrimitive)?.booleanOrNull
            ?: throw SonoraCoreException("The native bridge envelope has no boolean ok field")
        if (!ok) {
            throw SonoraCoreException(envelopeError(envelope))
        }

        return envelope["value"]
            ?: throw SonoraCoreException("The native bridge envelope has no value")
    }

    private fun envelopeError(envelope: JsonObject): String {
        val error = envelope["error"] ?: return "The native bridge reported an unknown error"
        val primitive = error as? JsonPrimitive
        return primitive?.contentOrNull ?: error.toString()
    }
}
