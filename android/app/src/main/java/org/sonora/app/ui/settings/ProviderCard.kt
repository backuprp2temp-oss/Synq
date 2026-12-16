package org.sonora.app.ui.settings

import org.sonora.app.core.ServerStoredAccount
import org.sonora.app.core.model.ProviderDescriptor

/**
 * What the provider card offers for one provider.
 *
 * The card is drawn from the provider list the native runtime sends, so a provider the app does
 * not know about yet still shows up with the account it keeps.
 */
data class ProviderActions(
    /** Whether the card offers to connect a server with an address and a password. */
    val connect: Boolean,
    /** Whether the card offers to sign in through a page the listener opens in a browser. */
    val connectBrowser: Boolean,
    /** Whether the card offers to switch to the stored server account. */
    val useStored: Boolean,
    /** Whether the card offers to sign out of the server account. */
    val signOut: Boolean,
)

/**
 * Works out what the provider card offers one provider.
 *
 * A server can be connected when a provider signs in with credentials, and a provider that
 * signs in through a browser is connected that way instead. A stored server account can be used
 * while another provider is active, and it can be signed out of as long as the device keeps
 * one. An account belongs to the provider that owns it, so another provider's account is never
 * offered here.
 */
fun providerActions(
    provider: ProviderDescriptor,
    stored: ServerStoredAccount?,
    activeProvider: String?,
): ProviderActions {
    val own = stored?.takeIf { it.provider == provider.id }
    return ProviderActions(
        connect = provider.usesCredentials,
        connectBrowser = provider.usesBrowserSignIn,
        useStored = own != null && activeProvider != provider.id,
        signOut = own != null,
    )
}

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
    stored: ServerStoredAccount?,
): ProviderDetail = when {
    stored != null && stored.provider == provider.id ->
        ProviderDetail.Stored(stored.username, stored.server)
    provider.usesCredentials -> ProviderDetail.NotSignedIn
    provider.signInMethods.contains("anonymous") -> ProviderDetail.Guest
    else -> ProviderDetail.NotSignedIn
}
