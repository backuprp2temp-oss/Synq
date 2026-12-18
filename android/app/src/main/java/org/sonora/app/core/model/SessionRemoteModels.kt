package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A member present in the active Sonora listening session. */
@Serializable
data class SessionMember(
    val id: String = "",
    val name: String = "",
    val image: String? = null,
    val host: Boolean = false,
    val provider: String? = null,
    val features: List<String> = emptyList(),
)

/** Shared playback inside a Sonora listening session. */
@Serializable
data class SessionPlayback(
    val track: Track? = null,
    val upcoming: List<Track> = emptyList(),
    val queued: List<Int> = emptyList(),
    val playing: Boolean = false,
    val position: Long = 0L,
    val at: Long = 0L,
    val by: String? = null,
)

/** Current snapshot of the active Sonora listening session. */
@Serializable
data class ListeningSession(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val server: String = "wss://sessions.sonorahq.org/ws",
    val code: String? = null,
    val provider: String? = null,
    @SerialName("self_id")
    val selfId: String? = null,
    @SerialName("is_host")
    val isHost: Boolean = false,
    val members: List<SessionMember> = emptyList(),
    val needs: List<String> = emptyList(),
    val playback: SessionPlayback? = null,
    @SerialName("last_error")
    val lastError: String? = null,
)

/** One controllable device reported by the active provider's remote-control worker. */
@Serializable
data class RemoteDevice(
    val id: String = "",
    val name: String = "",
    val kind: String = "other",
    val volume: Float = 1f,
)

/** A member present in a provider-native Jam (e.g. Spotify Jam). */
@Serializable
data class RemoteJamMember(
    val id: String = "",
    val name: String = "",
    val host: Boolean = false,
    val you: Boolean = false,
)

/** Snapshot of an active provider-native Jam. */
@Serializable
data class RemoteJam(
    val owner: Boolean = false,
    val link: String? = null,
    val members: List<RemoteJamMember> = emptyList(),
)

/** Snapshot of remote-control availability and discovered devices. */
@Serializable
data class RemoteStatus(
    val supported: Boolean = false,
    val enabled: Boolean = false,
    @SerialName("jams_supported")
    val jamsSupported: Boolean = false,
    val devices: List<RemoteDevice> = emptyList(),
    @SerialName("active_device")
    val activeDevice: RemoteDevice? = null,
    val jam: RemoteJam? = null,
)
