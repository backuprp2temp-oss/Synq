package org.sonora.app.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Typed envelope for single-pass JSON decoding without building a DOM tree. */
@Serializable
internal data class TypedEnvelope<T>(
    val ok: Boolean,
    val version: Int,
    val value: T? = null,
    val error: String? = null,
    val code: String = "provider",
    val retryable: Boolean = false,
)

/** The decoded result of one native JSON envelope. */
internal sealed interface NativeEnvelope {
    /** The native operation succeeded and returned its value. */
    data class Success(val value: JsonElement) : NativeEnvelope

    /** The native operation reported a stable failure before it returned a value. */
    data class Failure(val error: SonoraCoreException) : NativeEnvelope
}

/** JSON decoding shared by every native call. */
internal object CoreJson {
    /** The JSON contract version this Kotlin app understands. */
    const val PROTOCOL_VERSION = 2

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    /**
     * The encoder for requests the native bridge reads field by field.
     *
     * Every field is written even when it holds its default, so the native side reads the
     * request the app meant to send rather than guessing what a missing field meant.
     */
    val requestJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    /**
     * Decodes a typed value directly from the native JSON string in a single pass,
     * avoiding the intermediate `JsonElement` DOM allocation of [envelopeValue].
     */
    fun <T> decodeValue(raw: String, serializer: KSerializer<T>): T {
        val envelope = try {
            json.decodeFromString(TypedEnvelope.serializer(serializer), raw)
        } catch (error: Exception) {
            throw SonoraCoreException("The native bridge returned invalid JSON", error)
        }
        if (envelope.version != PROTOCOL_VERSION) {
            throw SonoraCoreException(
                "The native bridge uses protocol version ${envelope.version}, but this app uses $PROTOCOL_VERSION",
            )
        }
        if (!envelope.ok) {
            throw SonoraCoreException(
                message = envelope.error ?: "The native bridge reported an unknown error",
                code = envelope.code,
                retryable = envelope.retryable,
            )
        }
        return envelope.value
            ?: throw SonoraCoreException("The native bridge envelope has no value")
    }

    /** Returns the value from a successful `{ok:true,value:…}` envelope. */
    fun envelopeValue(raw: String): JsonElement = when (val envelope = decodeEnvelope(raw)) {
        is NativeEnvelope.Success -> envelope.value
        is NativeEnvelope.Failure -> throw envelope.error
    }

    /** Decodes one native envelope without losing a reported failure. */
    fun decodeEnvelope(raw: String): NativeEnvelope {
        val root = try {
            json.parseToJsonElement(raw)
        } catch (error: Exception) {
            throw SonoraCoreException("The native bridge returned invalid JSON", error)
        }

        val envelope = root as? JsonObject
            ?: throw SonoraCoreException("The native bridge returned a JSON value instead of an envelope")
        val ok = (envelope["ok"] as? JsonPrimitive)?.booleanOrNull
            ?: throw SonoraCoreException("The native bridge envelope has no boolean ok field")
        val version = (envelope["version"] as? JsonPrimitive)?.intOrNull
            ?: throw SonoraCoreException("The native bridge envelope has no integer version field")
        if (version != PROTOCOL_VERSION) {
            throw SonoraCoreException(
                "The native bridge uses protocol version $version, but this app uses $PROTOCOL_VERSION",
            )
        }
        if (!ok) {
            return NativeEnvelope.Failure(envelopeException(envelope))
        }

        val value = envelope["value"]
            ?: throw SonoraCoreException("The native bridge envelope has no value")
        return NativeEnvelope.Success(value)
    }

    private fun envelopeException(envelope: JsonObject): SonoraCoreException {
        val error = envelope["error"]
        val message = when (error) {
            null -> "The native bridge reported an unknown error"
            is JsonPrimitive -> error.contentOrNull ?: error.toString()
            else -> error.toString()
        }
        val code = (envelope["code"] as? JsonPrimitive)?.contentOrNull ?: "provider"
        val retryable = (envelope["retryable"] as? JsonPrimitive)?.booleanOrNull ?: false
        return SonoraCoreException(
            message = message,
            code = code,
            retryable = retryable,
        )
    }
}
