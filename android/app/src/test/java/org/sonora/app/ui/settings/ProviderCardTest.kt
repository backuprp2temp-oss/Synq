package org.sonora.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.StoredAccount
import org.sonora.app.core.model.ProviderDescriptor

/** Pins what the provider card offers and what it says about each provider's account. */
class ProviderCardTest {
    private val subsonic = ProviderDescriptor(
        id = "subsonic",
        name = "Subsonic",
        signInMethods = listOf("credentials"),
        keepsSeveralAccounts = true,
    )

    private val jellyfin = ProviderDescriptor(
        id = "jellyfin",
        name = "Jellyfin",
        signInMethods = listOf("credentials"),
        keepsSeveralAccounts = true,
    )

    private val plex = ProviderDescriptor(
        id = "plex",
        name = "Plex",
        signInMethods = listOf("default"),
        keepsSeveralAccounts = true,
    )

    private val tidal = ProviderDescriptor(
        id = "tidal",
        name = "Tidal",
        signInMethods = listOf("default"),
        keepsSeveralAccounts = true,
    )

    private val soundcloud = ProviderDescriptor(
        id = "soundcloud",
        name = "SoundCloud",
        signInMethods = listOf("cookie"),
        keepsSeveralAccounts = true,
    )

    private val youtube = ProviderDescriptor(
        id = "youtube",
        name = "YouTube Music",
        signInMethods = listOf("anonymous", "secret"),
    )

    private val stored = StoredAccount(
        provider = "subsonic",
        server = "https://music.example.test",
        username = "listener",
        password = "secret",
        deviceId = "device-1",
        device = "phone",
    )

    private val storedPlex = StoredAccount(
        provider = "plex",
        server = "Living Room",
        username = "listener",
        password = "",
        deviceId = "",
        device = "",
        credential = "{\"token\":\"plex-token\"}",
    )

    private val storedTidal = StoredAccount(
        provider = "tidal",
        server = "",
        username = "listener",
        password = "",
        deviceId = "",
        device = "",
        credential = "{\"refresh_token\":\"refresh\"}",
    )

    @Test
    fun aServerCanBeConnectedWhenAProviderSignsInWithCredentials() {
        val actions = providerActions(subsonic, null, "youtube")

        assertTrue(actions.connect)
        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
    }

    @Test
    fun everyServerProviderOffersItsOwnConnection() {
        assertTrue(providerActions(subsonic, null, null).connect)
        assertTrue(providerActions(jellyfin, null, null).connect)
        assertFalse(providerActions(youtube, null, null).connect)
    }

    @Test
    fun aProviderThatSignsInInABrowserIsConnectedThatWay() {
        val actions = providerActions(plex, null, "youtube")

        assertTrue(actions.connectBrowser)
        assertFalse(actions.connect)
        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
    }

    @Test
    fun aStoredBrowserAccountIsSignedOutOfLikeAnyOther() {
        val actions = providerActions(plex, storedPlex, "youtube")

        assertTrue(actions.useStored)
        assertTrue(actions.signOut)
    }

    @Test
    fun aStoredServerAccountCanBeUsedWhileAnotherProviderIsActive() {
        val actions = providerActions(subsonic, stored, "youtube")

        assertTrue(actions.useStored)
        assertTrue(actions.signOut)
    }

    @Test
    fun aStoredServerAccountIsNotOfferedWhileItIsTheActiveOne() {
        val actions = providerActions(subsonic, stored, "subsonic")

        assertFalse(actions.useStored)
        assertTrue(actions.signOut)
    }

    @Test
    fun anotherProvidersAccountIsNotOfferedToThisProvider() {
        val actions = providerActions(jellyfin, stored, "youtube")

        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
        assertTrue(actions.connect)
    }

    @Test
    fun theServerAccountNamesTheAccountTheDeviceKeeps() {
        val detail = providerDetail(subsonic, stored)

        assertEquals(ProviderDetail.Stored("listener", "https://music.example.test"), detail)
    }

    @Test
    fun aProviderWithNoAccountSaysSo() {
        assertEquals(ProviderDetail.NotSignedIn, providerDetail(subsonic, null))
        assertEquals(ProviderDetail.Guest, providerDetail(youtube, null))
    }

    @Test
    fun aCommercialAccountIsSignedInToInItsBrowser() {
        val actions = providerActions(tidal, null, "youtube")

        assertTrue(actions.connectBrowser)
        assertFalse(actions.connect)
        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
    }

    @Test
    fun aStoredCommercialAccountIsNamedByTheListenerAlone() {
        val detail = providerDetail(tidal, storedTidal)

        assertEquals(ProviderDetail.Stored("listener", ""), detail)
        val actions = providerActions(tidal, storedTidal, "youtube")
        assertTrue(actions.useStored)
        assertTrue(actions.signOut)
    }

    @Test
    fun aProviderThatSignsInWithCookiesOffersTheImport() {
        val actions = providerActions(soundcloud, null, "youtube")

        assertTrue(actions.importCookies)
        assertFalse(actions.connect)
        assertFalse(actions.connectBrowser)
        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
    }

    @Test
    fun aProviderThatDoesNotSignInWithCookiesOffersNoImport() {
        assertFalse(providerActions(tidal, null, "youtube").importCookies)
        assertFalse(providerActions(subsonic, null, "youtube").importCookies)
        assertFalse(providerActions(youtube, null, "youtube").importCookies)
    }
}
