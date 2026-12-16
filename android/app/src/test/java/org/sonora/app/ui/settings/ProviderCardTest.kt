package org.sonora.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.SubsonicStoredAccount
import org.sonora.app.core.model.ProviderDescriptor
import org.sonora.app.core.model.Providers

/** Pins what the provider card offers and what it says about each provider's account. */
class ProviderCardTest {
    private val subsonic = ProviderDescriptor(
        id = "subsonic",
        name = "Subsonic",
        signInMethods = listOf("credentials"),
        keepsSeveralAccounts = true,
    )

    private val youtube = ProviderDescriptor(
        id = "youtube",
        name = "YouTube Music",
        signInMethods = listOf("anonymous", "secret"),
    )

    private val stored = SubsonicStoredAccount(
        server = "https://music.example.test",
        username = "listener",
        password = "secret",
    )

    @Test
    fun aServerCanBeConnectedWhenAProviderSignsInWithCredentials() {
        val actions = providerActions(Providers(providers = listOf(subsonic, youtube)), null, "youtube")

        assertTrue(actions.connect)
        assertFalse(actions.useStored)
        assertFalse(actions.signOut)
    }

    @Test
    fun aStoredServerAccountCanBeUsedWhileAnotherProviderIsActive() {
        val actions = providerActions(Providers(providers = listOf(subsonic, youtube)), stored, "youtube")

        assertTrue(actions.useStored)
        assertTrue(actions.signOut)
    }

    @Test
    fun aStoredServerAccountIsNotOfferedWhileItIsTheActiveOne() {
        val actions = providerActions(Providers(providers = listOf(subsonic, youtube)), stored, "subsonic")

        assertFalse(actions.useStored)
        assertTrue(actions.signOut)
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
}
