package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * The credential one account with a password is opened with.
 *
 * The app keeps the credential encrypted and sends it here, so the native runtime never writes
 * one itself.
 */
@Serializable
data class PasswordSignInRequest(
    /** The server's address. */
    val server: String,
    /** The account's name on that server. */
    val username: String,
    /** The account's password. */
    val password: String,
    /** The id this installation signs in under, for a server that keeps one device per id. */
    @SerialName("device_id") val deviceId: String = "",
    /** The name this installation goes by on the server's device list. */
    val device: String = "",
)

/**
 * The code a Tidal sign-in waits for.
 *
 * The listener approves the code in a browser, which is where the account's tokens come from.
 */
@Serializable
data class TidalLink(
    /** The code the listener approves. */
    val code: String,
    /** The address the listener approves the code at. */
    val url: String,
)

/**
 * Where a Tidal sign-in stands.
 *
 * The sign-in waits for the listener in a browser and is ready once the code has been approved.
 */
@Serializable
@JsonClassDiscriminator("state")
sealed interface TidalSignIn {
    /** No Tidal sign-in is running. */
    @Serializable
    @SerialName("idle")
    data object Idle : TidalSignIn

    /** The listener has not approved the code yet. */
    @Serializable
    @SerialName("pending")
    data class Pending(
        /** The code the listener approves. */
        val code: String,
        /** The address the listener approves the code at. */
        val url: String,
    ) : TidalSignIn

    /** The account is open, and the credential is ready to keep. */
    @Serializable
    @SerialName("ready")
    data class Ready(
        /** The credential the app keeps encrypted, as Tidal wrote it. */
        val credential: String,
        /** The name of the account on Tidal. */
        val account: String,
    ) : TidalSignIn
}

/**
 * The credential one provider's session holds now.
 *
 * A provider that renews its session replaces the credential, and the app keeps the new one.
 */
@Serializable
data class AccountCredential(
    /** The credential, as the provider wrote it. */
    val credential: String,
)

/**
 * The pin a Plex sign-in waits for.
 *
 * The listener approves the code in a browser, which is where the account's token comes from.
 */
@Serializable
data class PlexLink(
    /** The code the listener approves. */
    val code: String,
    /** The address the listener approves the code at. */
    val url: String,
)

/** One server a Plex account can use. */
@Serializable
data class PlexServer(
    /** The server's machine identifier. */
    val id: String,
    /** The name the server is shown by. */
    val name: String,
    /** Who shares the server with the account, when it is not the account's own. */
    val detail: String? = null,
)

/** One music library of a Plex server. */
@Serializable
data class PlexSection(
    /** The library's key. */
    val key: String,
    /** The library's title. */
    val title: String,
)

/**
 * Where a Plex sign-in stands.
 *
 * The sign-in waits for the listener in a browser, asks which server to read when the account
 * has several, asks which library to show when the server has several, and is ready once both
 * are settled.
 */
@Serializable
@JsonClassDiscriminator("state")
sealed interface PlexSignIn {
    /** The listener has not approved the pin yet. */
    @Serializable
    @SerialName("pending")
    data class Pending(val code: String) : PlexSignIn

    /** The account has several servers, and the listener has to pick one. */
    @Serializable
    @SerialName("choose_server")
    data class ChooseServer(val servers: List<PlexServer>) : PlexSignIn

    /** The server has several music libraries, and the listener has to pick one. */
    @Serializable
    @SerialName("choose_section")
    data class ChooseSection(val sections: List<PlexSection>) : PlexSignIn

    /** The account is open, and the credential is ready to keep. */
    @Serializable
    @SerialName("ready")
    data class Ready(
        /** The credential the app keeps encrypted, as Plex wrote it. */
        val credential: String,
        /** The name of the server the account reads. */
        val server: String,
        /** The name of the account on plex.tv. */
        val account: String,
    ) : PlexSignIn
}
