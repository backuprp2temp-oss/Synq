package org.sonora.app.playback

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track

/** The serializable transport shape of one resolved native source. */
@Serializable
internal data class PlaybackSourcePayload(
    val scope: ProviderScope,
    val sessionEpoch: Long,
    val sourceId: String,
    val trackId: String,
    val kind: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val mimeType: String? = null,
    val userAgent: String? = null,
    val durationMs: Long? = null,
    val codec: String = "",
    val bitrate: Int = 0,
)

/** Encodes queue state for service-owned Media3 session snapshots. */
internal object PlaybackQueueCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Encodes a semantic queue snapshot for a Media3 session extra. */
    fun encodeSnapshot(snapshot: PlaybackQueueSnapshot): String =
        json.encodeToString(snapshot)

    /** Decodes a semantic queue snapshot, returning null for malformed data. */
    fun decodeSnapshot(value: String): PlaybackQueueSnapshot? =
        runCatching { json.decodeFromString<PlaybackQueueSnapshot>(value) }.getOrNull()

    /** Encodes the provider session that owns one queue command. */
    fun encodeOwner(owner: PlaybackQueueOwner): String = json.encodeToString(owner)

    /** Decodes the provider session that owns one queue command. */
    fun decodeOwner(value: String): PlaybackQueueOwner? =
        runCatching { json.decodeFromString<PlaybackQueueOwner>(value) }.getOrNull()

    /** Encodes a track for one queue mutation command. */
    fun encodeTrack(track: Track): String = json.encodeToString(track)

    /** Decodes a track from one queue mutation command. */
    fun decodeTrack(value: String): Track? =
        runCatching { json.decodeFromString<Track>(value) }.getOrNull()

    /** Encodes a resolved source for one in-memory queue mutation command. */
    fun encodeSource(source: StreamSource): String = json.encodeToString(
        PlaybackSourcePayload(
            scope = source.scope,
            sessionEpoch = source.sessionEpoch,
            sourceId = source.sourceId,
            trackId = source.trackId,
            kind = source.kind.wireName,
            url = source.url,
            headers = source.headers,
            mimeType = source.mimeType,
            userAgent = source.userAgent,
            durationMs = source.durationMs,
            codec = source.codec,
            bitrate = source.bitrate,
        ),
    )

    /** Decodes a resolved source from one in-memory queue mutation command. */
    fun decodeSource(value: String): StreamSource? = runCatching {
        val payload = json.decodeFromString<PlaybackSourcePayload>(value)
        StreamSource(
            scope = payload.scope,
            sessionEpoch = payload.sessionEpoch,
            sourceId = payload.sourceId,
            trackId = payload.trackId,
            kind = StreamSourceKind.fromWireName(payload.kind),
            url = payload.url,
            headers = payload.headers,
            mimeType = payload.mimeType,
            userAgent = payload.userAgent,
            durationMs = payload.durationMs,
            codec = payload.codec,
            bitrate = payload.bitrate,
        )
    }.getOrNull()
}
