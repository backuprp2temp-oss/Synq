package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One provider family the app can sign in to. */
@Serializable
data class ProviderDescriptor(
    /** The stable provider id, such as `youtube` or `subsonic`. */
    val id: String,
    /** The name the provider is shown by. */
    val name: String,
    /** The ways this provider can be signed in to. */
    @SerialName("sign_in_methods")
    val signInMethods: List<String> = emptyList(),
    /** Whether the provider keeps more than one account. */
    @SerialName("keeps_several_accounts")
    val keepsSeveralAccounts: Boolean = false,
    /** Whether the provider's catalogue needs a widevine licence. */
    val protected: Boolean = false,
    /** Whether the provider's artwork may be shown outside its own app. */
    @SerialName("public_artwork")
    val publicArtwork: Boolean = false,
) {
    /** Whether the provider signs in with a server, a username and a password. */
    val usesCredentials: Boolean
        get() = signInMethods.contains("credentials")

    /** Whether the provider signs in through a page the listener opens in a browser. */
    val usesBrowserSignIn: Boolean
        get() = signInMethods.contains("default")

    /**
     * Whether the provider signs in with the cookies of a browser session.
     *
     * The listener signs in at the provider's own site and hands the session's cookies over,
     * which the provider validates before the account is kept.
     */
    val usesCookieImport: Boolean
        get() = signInMethods.contains("cookie")

    /**
     * Whether the device keeps an account of this provider.
     *
     * A provider the listener signs in to keeps its credential on the device, whichever way it
     * is opened: with an address and a password, with a token a browser handed out, or with the
     * cookies of a browser session.
     */
    val keepsDeviceAccount: Boolean
        get() = usesCredentials || usesBrowserSignIn || usesCookieImport
}

/** One account slot of a provider. */
@Serializable
data class AccountDescriptor(
    /** The provider family that owns the account. */
    val provider: String,
    /** The local slot of the account within that provider. */
    val slot: String,
    /** The name the account is shown by. */
    val name: String? = null,
    /** The line under the name. */
    val detail: String? = null,
    /** Where the account lives, such as the server's address. */
    val location: String? = null,
    /** Whether the account has a sign-in kept. */
    val stored: Boolean = false,
    /** Whether the account is anonymous rather than signed in. */
    val guest: Boolean = false,
)

/** Every provider and account the app knows about. */
@Serializable
data class Providers(
    /** The provider families the app can sign in to. */
    val providers: List<ProviderDescriptor> = emptyList(),
    /** The account slots those providers expose. */
    val accounts: List<AccountDescriptor> = emptyList(),
)
