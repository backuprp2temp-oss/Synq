package org.sonora.app.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** The media shape carried by a resolved playback source. */
enum class StreamSourceKind(val wireName: String) {
    HTTP("http"),
    HLS("hls"),
    DASH("dash"),
    LOCAL("local"),
    ENCRYPTED("encrypted"),
    PROTECTED("protected"),
    ;

    companion object {
        /** Returns the source kind named by the native bridge. */
        fun fromWireName(value: String): StreamSourceKind = entries.firstOrNull { kind ->
            kind.wireName.equals(value, ignoreCase = true)
        } ?: throw SerializationException("Unsupported playback source kind: $value")
    }
}

/** A resolved network source and the HTTP headers required to fetch it. */
@Serializable(with = StreamSourceSerializer::class)
data class StreamSource(
    /** The provider and profile that own this source's track id. */
    val scope: ProviderScope,
    /** The Android-local provider session that resolved this source. */
    val sessionEpoch: Long = 0L,
    /** The opaque identifier used only by the live source registry. */
    val sourceId: String,
    /** The provider track this source plays. */
    val trackId: String,
    /** The media shape the Android player should open. */
    val kind: StreamSourceKind,
    /** The current provider URL, which may expire and must never be persisted. */
    val url: String,
    /** Request headers that stay in memory for this source only. */
    val headers: Map<String, String> = emptyMap(),
    /** The source MIME type when the provider reports one. */
    val mimeType: String? = null,
    /** The user agent required by the source host when it is separate. */
    val userAgent: String? = null,
    /** The source duration when the provider reports one. */
    val durationMs: Long? = null,
    /** The source codec when the provider reports one. */
    val codec: String = "",
    /** The source bitrate when the provider reports one. */
    val bitrate: Int = 0,
    /** The name of the cipher the body is encrypted in, for an encrypted source. */
    val cipher: String? = null,
    /** The key the body is decrypted with, as hex, for an encrypted source. */
    val key: String? = null,
    /** License server URL for a DRM-protected source (e.g. Widevine via Android MediaDrm). */
    val licenseUrl: String? = null,
    /** Request headers sent only to the DRM license server. */
    val licenseHeaders: Map<String, String> = emptyMap(),
    /** DRM scheme name (`widevine`) for a DRM-protected source. */
    val drmScheme: String? = null,
    /** How loud the track is, when the source says how loud it plays. */
    val loudness: Loudness? = null,
)

/** Reads the tagged playback-source shape from the native bridge. */
@OptIn(ExperimentalSerializationApi::class)
internal object StreamSourceSerializer : KSerializer<StreamSource> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("StreamSource")

    override fun deserialize(decoder: Decoder): StreamSource {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("StreamSource can only be decoded from JSON")
        val element = jsonDecoder.decodeJsonElement()
        var value = element as? JsonObject
            ?: throw SerializationException("A stream source must be an object")
        val nested = value["source"] as? JsonObject
        if (nested != null) value = nested

        val scopeValue = value["scope"] as? JsonObject
            ?: throw SerializationException("A stream source has no provider scope")
        val scope = ProviderScope(
            provider = string(scopeValue, "provider")
                ?: throw SerializationException("A stream source scope has no provider"),
            account = string(scopeValue, "account")
                ?: throw SerializationException("A stream source scope has no account"),
            profile = string(scopeValue, "profile")
                ?: throw SerializationException("A stream source scope has no profile"),
        )
        val sessionEpoch = long(value, "session_epoch", "sessionEpoch") ?: 0L
        val sourceId = string(value, "source_id", "sourceId")
            ?: throw SerializationException("A stream source has no source id")
        val trackId = string(value, "track_id", "trackId")
            ?: throw SerializationException("A stream source has no track id")
        val kind = string(value, "kind")
            ?.let(StreamSourceKind::fromWireName)
            ?: throw SerializationException("A stream source has no kind")
        val url = string(value, "url", "uri", "stream_url", "streamUrl")
            ?.takeIf { it.isNotBlank() }
            ?: throw SerializationException("A stream source has no URL")
        val headers = headersFrom(value["headers"])
        val mimeType = string(value, "mime_type", "mimeType", "content_type", "contentType")
        val userAgent = string(value, "user_agent", "userAgent")
        val durationMs = long(value, "duration_ms", "durationMs")
        val codec = string(value, "codec").orEmpty()
        val bitrate = int(value, "bitrate") ?: 0
        val cipher = string(value, "cipher")
        val key = string(value, "key")
        val licenseUrl = string(value, "license_url", "licenseUrl")
        val licenseHeaders = headersFrom(value["license_headers"] ?: value["licenseHeaders"])
        val drmScheme = string(value, "drm_scheme", "drmScheme")
        val loudness = loudnessFrom(value["loudness"])

        return StreamSource(
            scope = scope,
            sessionEpoch = sessionEpoch,
            sourceId = sourceId,
            trackId = trackId,
            kind = kind,
            url = url,
            headers = headers,
            mimeType = mimeType,
            userAgent = userAgent,
            durationMs = durationMs,
            codec = codec,
            bitrate = bitrate,
            cipher = cipher,
            key = key,
            licenseUrl = licenseUrl,
            licenseHeaders = licenseHeaders,
            drmScheme = drmScheme,
            loudness = loudness,
        )
    }

    override fun serialize(encoder: Encoder, value: StreamSource) {
        throw UnsupportedOperationException("StreamSource is read from the native bridge")
    }

    private fun string(value: JsonObject, vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
        (value[key] as? JsonPrimitive)?.contentOrNull
    }

    private fun long(value: JsonObject, vararg keys: String): Long? = keys.firstNotNullOfOrNull { key ->
        (value[key] as? JsonPrimitive)?.longOrNull
    }

    private fun int(value: JsonObject, vararg keys: String): Int? = keys.firstNotNullOfOrNull { key ->
        (value[key] as? JsonPrimitive)?.intOrNull
    }

    /** Reads how loud the source says the track is. */
    private fun loudnessFrom(element: JsonElement?): Loudness? {
        val value = element as? JsonObject ?: return null
        val lufs = (value["lufs"] as? JsonPrimitive)?.floatOrNull ?: return null
        val peak = (value["peak"] as? JsonPrimitive)?.floatOrNull
        return Loudness(lufs = lufs, peak = peak)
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
