@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/** One scrobbling service, as the settings screen sees it. */
@Serializable
data class ScrobbleService(
    /** The service's slug, which keys its account and its row. */
    val id: String = "",
    /** How the service is linked. */
    val link: ScrobbleLinkKind = ScrobbleLinkKind.BROWSER,
    /** Where the listener goes to create the credentials the link asks for. */
    val signup: String? = null,
    /** Whether an account is linked to the service. */
    val linked: Boolean = false,
    /** The name of the linked account, when the service knows one. */
    val account: String? = null,
    /** Whether listens go to this service. */
    val enabled: Boolean = true,
    /** Whether the service refused the stored key. */
    val refused: Boolean = false,
)

/** How a scrobbling service is linked, which is also what its row asks for. */
@Serializable
enum class ScrobbleLinkKind {
    /** Nothing to type: the browser approves the link. */
    @SerialName("browser")
    BROWSER,

    /** An API key and its secret, then the same browser approval. */
    @SerialName("keys")
    KEYS,

    /** A user token and the server it belongs to. */
    @SerialName("token")
    TOKEN,

    /** A server address and one of that server's API keys. */
    @SerialName("server")
    SERVER,

    /** An ATProto handle and an app password for that account. */
    @SerialName("password")
    PASSWORD,
    ;

    /** Whether the link is approved in a browser rather than typed out. */
    val browsed: Boolean
        get() = this == BROWSER || this == KEYS
}

/** The address one browser-based scrobbling link is approved at. */
@Serializable
data class ScrobbleLink(
    /** The address the listener has to open. */
    val url: String = "",
)

/** Where a browser-based scrobbling link stands. */
@Serializable
data class ScrobbleLinkState(
    /** Where the link stands. */
    val state: ScrobbleLinkStatus = ScrobbleLinkStatus.IDLE,
    /** The address the listener has to open, while the link waits. */
    val url: String? = null,
    /** The linked account, once the link is ready. */
    val account: String? = null,
    /** What went wrong, when the link failed. */
    val error: String? = null,
)

/** The stages a browser-based scrobbling link goes through. */
@Serializable
enum class ScrobbleLinkStatus {
    /** No link is running. */
    @SerialName("idle")
    IDLE,

    /** The listener is asked to approve the link in a browser. */
    @SerialName("waiting")
    WAITING,

    /** The browser came back and the account is ready. */
    @SerialName("ready")
    READY,

    /** The link failed. */
    @SerialName("failed")
    FAILED,
}

/** What the listener typed to link a scrobbling service. */
@Serializable
@JsonClassDiscriminator("kind")
sealed interface ScrobbleSecret {
    /** Nothing to type: the browser approves the link. */
    @Serializable
    @SerialName("none")
    data object None : ScrobbleSecret

    /** An API key and the secret that signs with it. */
    @Serializable
    @SerialName("keys")
    data class Keys(val key: String = "", val secret: String = "") : ScrobbleSecret

    /** A user token and the server it belongs to. */
    @Serializable
    @SerialName("token")
    data class Token(val token: String = "", val server: String = "") : ScrobbleSecret

    /** A server address and one of that server's API keys. */
    @Serializable
    @SerialName("server")
    data class Server(val url: String = "", val key: String = "") : ScrobbleSecret

    /** An ATProto handle and an app password for that account. */
    @Serializable
    @SerialName("password")
    data class Password(val identifier: String = "", val password: String = "") : ScrobbleSecret
}

/** What the player says about the song in hand. */
@Serializable
@JsonClassDiscriminator("kind")
sealed interface ScrobbleEvent {
    /** A song started playing. */
    @Serializable
    @SerialName("begin")
    data class Begin(
        /** The song in hand. */
        val track: Track,
        /** Whether the queue was in random order when the song began. */
        val shuffle: Boolean = false,
        /** Whether the provider that served the song already scrobbles it on its own. */
        val muted: Boolean = false,
        /** Where the play stands, in milliseconds. */
        @SerialName("position_ms")
        val positionMs: Long = 0,
    ) : ScrobbleEvent

    /** The play moved, or paused. */
    @Serializable
    @SerialName("moved")
    data class Moved(
        /** Whether the song is playing. */
        val playing: Boolean = false,
        /** Where the play stands, in milliseconds. */
        @SerialName("position_ms")
        val positionMs: Long = 0,
    ) : ScrobbleEvent

    /** The clock moved while the song plays. */
    @Serializable
    @SerialName("tick")
    data class Tick(
        /** Where the play stands, in milliseconds. */
        @SerialName("position_ms")
        val positionMs: Long = 0,
    ) : ScrobbleEvent

    /** The song ended or was left. */
    @Serializable
    @SerialName("end")
    data class End(
        /** Whether the listener moved on to another song rather than letting this one run out. */
        val skipped: Boolean = false,
    ) : ScrobbleEvent
}
