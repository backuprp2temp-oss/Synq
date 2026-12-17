package org.sonora.app.core

import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Providers

/** Pins the provider and account list exchanged with the Rust JNI bridge. */
class ProviderListTest {
    @Test
    fun theProviderListDecodesTheRustSnakeCaseShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "providers": [
                  {
                    "id": "deezer",
                    "name": "Deezer",
                    "sign_in_methods": ["cookie"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "jellyfin",
                    "name": "Jellyfin",
                    "sign_in_methods": ["credentials"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "plex",
                    "name": "Plex",
                    "sign_in_methods": ["default"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "soundcloud",
                    "name": "SoundCloud",
                    "sign_in_methods": ["cookie"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "subsonic",
                    "name": "Subsonic",
                    "sign_in_methods": ["credentials"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "tidal",
                    "name": "Tidal",
                    "sign_in_methods": ["default"],
                    "keeps_several_accounts": true,
                    "protected": false,
                    "public_artwork": false
                  },
                  {
                    "id": "youtube",
                    "name": "YouTube Music",
                    "sign_in_methods": ["anonymous", "secret"],
                    "keeps_several_accounts": false,
                    "protected": false,
                    "public_artwork": true
                  }
                ],
                "accounts": [
                  {
                    "provider": "deezer",
                    "slot": "deezer",
                    "name": "Deezer",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "jellyfin",
                    "slot": "jellyfin",
                    "name": "Jellyfin",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "plex",
                    "slot": "plex",
                    "name": "Plex",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "subsonic",
                    "slot": "subsonic",
                    "name": "Subsonic",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "soundcloud",
                    "slot": "soundcloud",
                    "name": "SoundCloud",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "tidal",
                    "slot": "tidal",
                    "name": "Tidal",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": false
                  },
                  {
                    "provider": "youtube",
                    "slot": "youtube-guest",
                    "name": "Guest",
                    "detail": null,
                    "location": null,
                    "stored": false,
                    "guest": true
                  }
                ]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val providers = CoreJson.json.decodeFromJsonElement(Providers.serializer(), value)

        assertEquals(
            listOf("deezer", "jellyfin", "plex", "soundcloud", "subsonic", "tidal", "youtube"),
            providers.providers.map { it.id },
        )
        val subsonic = providers.providers[4]
        assertEquals("Subsonic", subsonic.name)
        assertEquals(listOf("credentials"), subsonic.signInMethods)
        assertTrue(subsonic.keepsSeveralAccounts)
        assertFalse(subsonic.protected)
        assertFalse(subsonic.publicArtwork)
        assertTrue(subsonic.usesCredentials)

        val jellyfin = providers.providers[1]
        assertEquals("Jellyfin", jellyfin.name)
        assertTrue(jellyfin.usesCredentials)

        val plex = providers.providers[2]
        assertEquals("Plex", plex.name)
        assertEquals(listOf("default"), plex.signInMethods)
        assertTrue(plex.usesBrowserSignIn)
        assertFalse(plex.usesCredentials)
        assertTrue(plex.keepsDeviceAccount)

        val soundcloud = providers.providers[3]
        assertEquals("SoundCloud", soundcloud.name)
        assertEquals(listOf("cookie"), soundcloud.signInMethods)
        assertTrue(soundcloud.usesCookieImport)
        assertFalse(soundcloud.usesBrowserSignIn)
        assertTrue(soundcloud.keepsDeviceAccount)

        val deezer = providers.providers.first()
        assertEquals("Deezer", deezer.name)
        assertEquals(listOf("cookie"), deezer.signInMethods)
        assertTrue(deezer.usesCookieImport)
        assertFalse(deezer.usesBrowserSignIn)
        assertTrue(deezer.keepsDeviceAccount)

        val tidal = providers.providers[5]
        assertEquals("Tidal", tidal.name)
        assertEquals(listOf("default"), tidal.signInMethods)
        assertTrue(tidal.usesBrowserSignIn)
        assertFalse(tidal.usesCredentials)
        assertTrue(tidal.keepsDeviceAccount)

        val youtube = providers.providers.last()
        assertFalse(youtube.usesCredentials)
        assertFalse(youtube.usesBrowserSignIn)
        assertFalse(youtube.usesCookieImport)
        assertFalse(youtube.keepsDeviceAccount)
        assertTrue(youtube.publicArtwork)

        assertEquals(7, providers.accounts.size)
        val guest = providers.accounts.last()
        assertEquals("youtube", guest.provider)
        assertEquals("youtube-guest", guest.slot)
        assertTrue(guest.guest)
        assertFalse(guest.stored)
    }

    @Test
    fun anEmptyProviderListIsStillDecoded() {
        val raw =
            """
            {"ok": true, "version": 2, "value": {"providers": [], "accounts": []}}
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val providers = CoreJson.json.decodeFromJsonElement(Providers.serializer(), value)

        assertTrue(providers.providers.isEmpty())
        assertTrue(providers.accounts.isEmpty())
    }
}
