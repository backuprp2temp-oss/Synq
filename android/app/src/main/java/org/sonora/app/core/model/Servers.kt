package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The credential one self-hosted server account is opened with.
 *
 * The app keeps the credential encrypted and sends it here, so the native runtime never writes
 * one itself.
 */
@Serializable
data class ServerSignInRequest(
    /** The provider that owns the account, such as `subsonic` or `jellyfin`. */
    val provider: String,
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
