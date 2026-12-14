package org.sonora.app.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Reads an id that Rust may encode as text, a tagged enum, or an object with an id field. */
internal object FlexibleIdSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleId", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return null
        return idFrom(element)
    }

    override fun serialize(encoder: Encoder, value: String?) {
        encoder.encodeString(value.orEmpty())
    }

    private fun idFrom(element: JsonElement): String? = when (element) {
        JsonNull -> null
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> {
            val preferred = sequenceOf("provider", "id", "value")
                .mapNotNull { key -> element[key] }
                .firstOrNull()
            preferred?.let { idFrom(it) }
                ?: element.values.firstNotNullOfOrNull { idFrom(it) }
        }
        is JsonArray -> element.firstNotNullOfOrNull { idFrom(it) }
    }
}

/** Reads artist names from either one joined string or a list of strings or artist objects. */
internal object FlexibleArtistNamesSerializer : KSerializer<List<String>> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleArtistNames", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): List<String> {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return emptyList()
        return namesFrom(element)
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        encoder.encodeString(value.joinToString(", "))
    }

    private fun namesFrom(element: JsonElement): List<String> = when (element) {
        JsonNull -> emptyList()
        is JsonPrimitive -> listOfNotNull(element.contentOrNull)
        is JsonArray -> element.mapNotNull { name ->
            when (name) {
                is JsonPrimitive -> name.contentOrNull
                is JsonObject -> (name["name"] ?: name["title"])?.let {
                    (it as? JsonPrimitive)?.contentOrNull
                }
                else -> null
            }
        }
        is JsonObject -> listOfNotNull(
            (element["name"] ?: element["title"])?.let {
                (it as? JsonPrimitive)?.contentOrNull
            },
        )
    }
}

/** Reads a Rust duration expressed as seconds, milliseconds, or `{secs,nanos}`. */
internal object FlexibleSecondsSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleSeconds", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return null
        return secondsFrom(element)
    }

    override fun serialize(encoder: Encoder, value: Long?) {
        encoder.encodeLong(value ?: 0)
    }

    private fun secondsFrom(element: JsonElement): Long? = when (element) {
        JsonNull -> null
        is JsonPrimitive -> element.longOrNull ?: element.doubleOrNull?.toLong()
        is JsonObject -> {
            val seconds = element["secs"] ?: element["seconds"]
            val nanos = element["nanos"] ?: element["nanoseconds"]
            val whole = (seconds as? JsonPrimitive)?.longOrNull ?: 0
            val fraction = (nanos as? JsonPrimitive)?.longOrNull ?: 0
            whole + if (fraction > 0) 1 else 0
        }
        else -> null
    }
}

/** Reads a duration already expressed in milliseconds. */
internal object FlexibleMillisecondsSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleMilliseconds", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return null
        return when (element) {
            JsonNull -> null
            is JsonPrimitive -> element.longOrNull ?: element.doubleOrNull?.toLong()
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: Long?) {
        encoder.encodeLong(value ?: 0)
    }
}
