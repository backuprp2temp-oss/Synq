package org.sonora.app.ui.settings

import org.sonora.app.core.SubsonicStoredAccount
import org.sonora.app.core.model.ProviderDescriptor
import org.sonora.app.core.model.Providers

/** The provider id of the self-hosted music server family. */
const val SUBSONIC_PROVIDER = "subsonic"

/**
 * What the provider card offers the listener.
 *
 * The card is drawn from the provider list the native runtime sends, so a provider the app does
 * not know about yet still shows up with the account it keeps.
 */
data class ProviderActions(
    /** Whether the card offers to connect a server. */
    val connect: Boolean,
    /** Whether the card offers to switch to the stored server account. */
    val useStored: Boolean,
    /** Whether the card offers to sign out of the server account. */
    val signOut: Boolean,
)

/**
 * Works out what the provider card offers.
 *
 * A server can be connected when a provider signs in with credentials. A stored server account
 * can be used while another provider is active, and it can be signed out of as long as the
 * device keeps one.
 */
fun providerActions(
    providers: Providers,
    storedServer: SubsonicStoredAccount?,
    activeProvider: String?,
): ProviderActions = ProviderActions(
    connect = providers.providers.any { it.usesCredentials },
    useStored = storedServer != null && activeProvider != SUBSONIC_PROVIDER,
    signOut = storedServer != null,
)

/** What the line under one provider's name says. */
sealed interface ProviderDetail {
    /** The account the device keeps for the provider. */
    data class Stored(val username: String, val server: String) : ProviderDetail

    /** The provider has an account that asks for no sign-in. */
    data object Guest : ProviderDetail

    /** The provider has no account yet. */
    data object NotSignedIn : ProviderDetail
}

/**
 * The line under one provider's name: where its account lives, or that it has none.
 *
 * The self-hosted server names the account it keeps, while a provider that signs in with a
 * cookie says that it has no account until one is signed in.
 */
fun providerDetail(
    provider: ProviderDescriptor,
    storedServer: SubsonicStoredAccount?,
): ProviderDetail = when {
    provider.id == SUBSONIC_PROVIDER && storedServer != null ->
        ProviderDetail.Stored(storedServer.username, storedServer.server)
    provider.usesCredentials -> ProviderDetail.NotSignedIn
    provider.signInMethods.contains("anonymous") -> ProviderDetail.Guest
    else -> ProviderDetail.NotSignedIn
}
