package org.sonora.app.playback

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sonora.app.core.model.Loudness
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
    val cipher: String? = null,
    val key: String? = null,
    val loudness: Loudness? = null,
)

/** One song of a radio station and the source it plays from. */
@Serializable
internal data class PlaybackStationItem(
    val track: Track,
    val source: PlaybackSourcePayload,
    /** Whether autoplay added this song as a similar track after the listener's own queue. */
    val suggested: Boolean = false,
)

/** One song of a queue kept across restarts, with the source it plays from again. */
@Serializable
internal data class PlaybackRestoreItem(
    /** The occurrence id the song had in the queue it was saved from. */
    val occurrenceId: String,
    /** The song itself. */
    val track: Track,
    /** The source the provider gave again. */
    val source: PlaybackSourcePayload,
    /** Whether autoplay added this song as a similar track after the listener's own queue. */
    val suggested: Boolean = false,
)

/** A queue kept across restarts, with the sources the provider gave again. */
@Serializable
internal data class PlaybackRestoredQueue(
    /** The occurrence that was playing. */
    val currentOccurrenceId: String? = null,
    /** How far into the playing song the listener had come, in milliseconds. */
    val positionMillis: Long = 0L,
    /** The songs of the queue, in the order they were queued. */
    val items: List<PlaybackRestoreItem> = emptyList(),
    /** Optional label naming the album, playlist, or collection the queue started from. */
    val contextLabel: String? = null,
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

    /** Encodes a list of tracks for starting playback from an album or playlist. */
    fun encodeTracks(tracks: List<Track>): String = json.encodeToString(tracks)

    /** Decodes a list of tracks for starting playback from an album or playlist. */
    fun decodeTracks(value: String): List<Track>? =
        runCatching { json.decodeFromString<List<Track>>(value) }.getOrNull()

    /** Encodes a resolved source for one in-memory queue mutation command. */
    fun encodeSource(source: StreamSource): String = json.encodeToString(sourcePayload(source))

    /** Decodes a resolved source from one in-memory queue mutation command. */
    fun decodeSource(value: String): StreamSource? = runCatching {
        sourceFrom(json.decodeFromString<PlaybackSourcePayload>(value))
    }.getOrNull()

    /** Encodes the songs of a radio station for one queue mutation command. */
    fun encodeStationItems(items: List<PlaybackStationItem>): String =
        json.encodeToString(items)

    /** Decodes the songs of a radio station from one queue mutation command. */
    fun decodeStationItems(value: String): List<PlaybackStationItem>? = runCatching {
        json.decodeFromString<List<PlaybackStationItem>>(value)
    }.getOrNull()

    /** Encodes the radio station the queue is following. */
    fun encodeStation(station: PlaybackStation): String = json.encodeToString(station)

    /** Decodes the radio station the queue is following. */
    fun decodeStation(value: String): PlaybackStation? = runCatching {
        json.decodeFromString<PlaybackStation>(value)
    }.getOrNull()

    /** Encodes a queue kept across restarts for one queue mutation command. */
    fun encodeRestoredQueue(queue: PlaybackRestoredQueue): String = json.encodeToString(queue)

    /** Decodes a queue kept across restarts from one queue mutation command. */
    fun decodeRestoredQueue(value: String): PlaybackRestoredQueue? = runCatching {
        json.decodeFromString<PlaybackRestoredQueue>(value)
    }.getOrNull()

    /** Reads the transport shape of one resolved source. */
    fun sourcePayload(source: StreamSource): PlaybackSourcePayload = PlaybackSourcePayload(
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
        cipher = source.cipher,
        key = source.key,
        loudness = source.loudness,
    )

    /** Reads a resolved source from its transport shape. */
    fun sourceFrom(payload: PlaybackSourcePayload): StreamSource = StreamSource(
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
        cipher = payload.cipher,
        key = payload.key,
        loudness = payload.loudness,
    )
}
