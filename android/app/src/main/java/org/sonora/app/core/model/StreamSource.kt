package org.sonora.app.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** A resolved network stream and the HTTP headers required to fetch it. */
@Serializable(with = StreamSourceSerializer::class)
data class StreamSource(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val mimeType: String? = null,
    val userAgent: String? = null,
    val durationMs: Long? = null,
    val codec: String = "",
    val bitrate: Int = 0,
)

/** Reads flat and nested stream-source shapes from the native bridge. */
@OptIn(ExperimentalSerializationApi::class)
internal object StreamSourceSerializer : KSerializer<StreamSource> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("StreamSource")

    override fun deserialize(decoder: Decoder): StreamSource {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("StreamSource can only be decoded from JSON")
        val element = jsonDecoder.decodeJsonElement()
        val primitive = element as? JsonPrimitive
        if (primitive != null) {
            return StreamSource(url = primitive.contentOrNull.orEmpty())
        }

        var value = element as? JsonObject ?: throw SerializationException("A stream source must be an object")
        val nested = value["source"] as? JsonObject
        if (nested != null) value = nested

        val url = sequenceOf("url", "uri", "stream_url", "streamUrl")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.contentOrNull }
            ?.takeIf { it.isNotBlank() }
            ?: throw SerializationException("A stream source has no URL")
        val headers = headersFrom(value["headers"])
        val mimeType = sequenceOf("mime_type", "mimeType", "content_type", "contentType")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.contentOrNull }
        val userAgent = sequenceOf("user_agent", "userAgent")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.contentOrNull }
        val durationMs = sequenceOf("duration_ms", "durationMs")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.longOrNull }
        val codec = sequenceOf("codec")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.contentOrNull }.orEmpty()
        val bitrate = sequenceOf("bitrate")
            .firstNotNullOfOrNull { key -> (value[key] as? JsonPrimitive)?.intOrNull } ?: 0

        return StreamSource(
            url = url,
            headers = headers,
            mimeType = mimeType,
            userAgent = userAgent,
            durationMs = durationMs,
            codec = codec,
            bitrate = bitrate,
        )
    }

    override fun serialize(encoder: Encoder, value: StreamSource) {
        throw UnsupportedOperationException("StreamSource is read from the native bridge")
    }

    private fun headersFrom(element: JsonElement?): Map<String, String> = when (element) {
        null, JsonNull -> emptyMap()
        is JsonObject -> buildMap {
            element.forEach { (name, header) ->
                val content = when (header) {
                    is JsonPrimitive -> header.contentOrNull
                    is JsonArray -> header.firstNotNullOfOrNull {
                        (it as? JsonPrimitive)?.contentOrNull
                    }
                    else -> null
                }
                if (content != null) put(name, content)
            }
        }
        else -> emptyMap()
    }
}
