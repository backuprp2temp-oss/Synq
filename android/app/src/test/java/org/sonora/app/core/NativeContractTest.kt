package org.sonora.app.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.CapabilityEncoding
import org.sonora.app.core.model.CapabilityValue
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.InitializeSnapshot
import org.sonora.app.core.model.Library
import org.sonora.app.core.model.LibraryShape
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.PlaylistAppearance
import org.sonora.app.core.model.SearchResults
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track

/** Pins the JSON shapes exchanged with the Rust JNI bridge. */
class NativeContractTest {
    @Test
    fun trackDecodesTheRustSnakeCaseShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "id": "track-7",
                "title": "A Song",
                "artists": ["An Artist"],
                "artist_refs": [{"id": "artist-3", "name": "An Artist", "is_channel": false}],
                "album": "An Album",
                "album_id": "album-9",
                "artwork": "https://example.test/cover.jpg",
                "duration_ms": 1234,
                "playable": true
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val track = CoreJson.json.decodeFromJsonElement(Track.serializer(), value)

        assertEquals("track-7", track.id)
        assertEquals("A Song", track.name)
        assertEquals("An Artist", track.artistNames)
        assertEquals("album-9", track.albumId)
        assertEquals(1234L, track.durationMillis)
        assertTrue(track.playable)
    }

    @Test
    fun aTrackCarriesThePlaysTheProviderCounted() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "id": "track-7",
                "title": "A Song",
                "artists": ["An Artist"],
                "artist_refs": [],
                "album": "",
                "album_id": null,
                "artwork": null,
                "duration_ms": 1234,
                "playable": true,
                "playcount": 4321
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val track = CoreJson.json.decodeFromJsonElement(Track.serializer(), value)

        assertEquals(4321L, track.playCount)
    }

    @Test
    fun homeDecodesTheTaggedShelfShape() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "listen_again": [],
                "quick_picks": [],
                "sections": [{
                  "title": "Songs",
                  "items": [{
                    "kind": "track",
                    "track": {
                      "id": "track-7",
                      "title": "A Song",
                      "artists": ["An Artist"],
                      "artist_refs": [],
                      "album": "",
                      "album_id": null,
                      "artwork": null,
                      "duration_ms": 1234,
                      "playable": true
                    }
                  }]
                }]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val feed = CoreJson.json.decodeFromJsonElement(HomeFeed.serializer(), value)

        assertEquals(1, feed.sections.size)
        assertEquals("A Song", feed.sections.single().items.single().track?.name)
    }

    @Test
    fun homeKeepsArtistAndPlaylistArtwork() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "listen_again": [],
                "quick_picks": [],
                "sections": [{
                  "title": "Guest picks",
                  "items": [
                    {
                      "kind": "artist",
                      "artist": {
                        "id": "artist-3",
                        "title": "An Artist",
                        "artwork": "https://example.test/artist.jpg"
                      }
                    },
                    {
                      "kind": "playlist",
                      "playlist": {
                        "id": "playlist-5",
                        "title": "A Playlist",
                        "owner": "A Curator",
                        "owner_id": "curator-2",
                        "artwork": "https://example.test/playlist.jpg",
                        "track_count": 12,
                        "owned": false,
                        "collaborative": false,
                        "is_public": true
                      }
                    }
                  ]
                }]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val feed = CoreJson.json.decodeFromJsonElement(HomeFeed.serializer(), value)
        val items = feed.sections.single().items

        assertEquals("https://example.test/artist.jpg", items[0].cover)
        assertEquals("https://example.test/playlist.jpg", items[1].cover)
    }

    @Test
    fun searchKeepsEveryResultCategory() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "tracks": [{"id": "track-7", "title": "A Song"}],
                "albums": [{"id": "album-9", "title": "An Album"}],
                "artists": [{"id": "artist-3", "title": "An Artist"}],
                "playlists": [{"id": "playlist-5", "title": "A Playlist"}]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val results = CoreJson.json.decodeFromJsonElement(SearchResults.serializer(), value)

        assertEquals("A Song", results.tracks.single().name)
        assertEquals("An Album", results.albums.single().name)
        assertEquals("An Artist", results.artists.single().name)
        assertEquals("A Playlist", results.playlists.single().name)
    }

    @Test
    fun libraryKeepsEveryLibraryTab() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "tracks": [{"id": "track-7", "title": "A Song"}],
                "albums": [{"id": "album-9", "title": "An Album"}],
                "artists": [{"id": "artist-3", "title": "An Artist"}],
                "playlists": [{"id": "playlist-5", "title": "A Playlist"}]
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val library = CoreJson.json.decodeFromJsonElement(Library.serializer(), value)

        assertEquals(1, library.tracks.size)
        assertEquals(1, library.albums.size)
        assertEquals(1, library.artists.size)
        assertEquals(1, library.playlists.size)
    }

    @Test
    fun initializeMatchesTheSharedRustFixture() {
        val raw = requireNotNull(javaClass.getResourceAsStream("/session.json"))
            .bufferedReader()
            .use { it.readText() }

        val value = CoreJson.envelopeValue(raw)
        val initialized = CoreJson.json.decodeFromJsonElement(
            InitializeSnapshot.serializer(),
            value,
        )
        val session = requireNotNull(initialized.session)

        assertTrue(initialized.ready)
        assertEquals("youtube", session.scope.provider)
        assertEquals("youtube-guest", session.scope.account)
        assertEquals("guest", session.scope.profile)
        assertEquals(LibraryShape.SAVED, session.shape)
        assertEquals(1, session.capabilitiesVersion)
        assertEquals(
            listOf(
                "ai_marks",
                "artist_bios",
                "collection_radio",
                "comments",
                "public_service",
                "qualities",
                "radio",
                "skip_segments",
                "song_arrival",
                "song_pages",
            ),
            session.providerCapabilities.map { it.key },
        )
    }

    @Test
    fun initializeKeepsTheProviderAccountScopeAndCapabilities() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "ready": true,
                "session": {
                  "scope": {
                    "provider": "youtube",
                    "account": "youtube-guest",
                    "profile": "guest"
                  },
                  "profile": {
                    "id": "guest",
                    "display_name": "YouTube Music guest",
                    "avatar": null
                  },
                  "authenticated": false,
                  "shape": "saved",
                  "capabilities_version": 1,
                  "capabilities": [
                    {"key": "radio", "value": {"type": "unit"}}
                  ]
                }
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val initialized = CoreJson.json.decodeFromJsonElement(
            InitializeSnapshot.serializer(),
            value,
        )
        val session = requireNotNull(initialized.session)

        assertTrue(initialized.ready)
        assertEquals("youtube", session.scope.provider)
        assertEquals("youtube-guest", session.scope.account)
        assertEquals("guest", session.scope.profile)
        assertEquals("YouTube Music guest", session.profile.displayName)
        assertEquals(LibraryShape.SAVED, session.shape)
        assertEquals("radio", session.providerCapabilities.single().key)
    }

    @Test
    fun sessionRejectsAnUnsupportedCapabilityVersion() {
        assertThrows(IllegalArgumentException::class.java) {
            decodeSession(capabilitiesVersion = 2)
        }
    }

    @Test
    fun sessionRejectsDuplicateCapabilityKeys() {
        assertThrows(IllegalArgumentException::class.java) {
            decodeSession(
                capabilities = """
                    [
                      {"key": "radio", "value": {"type": "unit"}},
                      {"key": "radio", "value": {"type": "unit"}}
                    ]
                """.trimIndent(),
            )
        }
    }

    @Test
    fun sessionRejectsAValueThatDoesNotMatchItsCapabilityKey() {
        assertThrows(IllegalArgumentException::class.java) {
            decodeSession(
                capabilities = """
                    [{"key": "song_arrival", "value": {"type": "unit"}}]
                """.trimIndent(),
            )
        }
    }

    @Test
    fun sessionPreservesAnUnknownProviderCapability() {
        val session = decodeSession(
            capabilities = """
                [{"key": "future_capability", "value": {"type": "future_value", "count": 3}}]
            """.trimIndent(),
        )

        assertEquals("future_capability", session.providerCapabilities.single().key)
        val value = session.providerCapabilities.single().typedValue
        assertTrue(value is CapabilityValue.Unknown)
        assertEquals("future_value", (value as CapabilityValue.Unknown).type)
    }

    @Test
    fun sessionPreservesTheStreamLevelsAProviderServes() {
        val session = decodeSession(
            capabilities = """
                [
                  {
                    "key": "qualities",
                    "value": {
                      "type": "qualities",
                      "offers": [
                        {
                          "quality": "high",
                          "encoding": {"type": "aac", "kbps": 256},
                          "up_to": true
                        },
                        {
                          "quality": "normal",
                          "encoding": {"type": "aac", "kbps": 128},
                          "up_to": false
                        }
                      ]
                    }
                  }
                ]
            """.trimIndent(),
        )

        val value = session.providerCapabilities.single().typedValue
        assertTrue(value is CapabilityValue.Qualities)
        val offers = (value as CapabilityValue.Qualities).offers
        assertEquals(listOf("high", "normal"), offers.map { offer -> offer.quality })
        assertEquals(CapabilityEncoding.Aac(256), offers.first().encoding)
        assertTrue(offers.first().upTo)
        assertEquals(CapabilityEncoding.Aac(128), offers.last().encoding)
        assertFalse(offers.last().upTo)
    }

    @Test
    fun aChangedPlaylistCoverKeepsTheCoverTheProviderNamed() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "cover": "https://example.test/cover.jpg"
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val appearance = CoreJson.json.decodeFromJsonElement(
            PlaylistAppearance.serializer(),
            value,
        )

        assertEquals("https://example.test/cover.jpg", appearance.cover)
    }

    @Test
    fun aRemovedPlaylistCoverNamesNoCover() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": {
                "cover": null
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val appearance = CoreJson.json.decodeFromJsonElement(
            PlaylistAppearance.serializer(),
            value,
        )

        assertNull(appearance.cover)
    }

    @Test
    fun aPlaylistOutlineNamesWhatSitsInsideAFolder() {
        val raw =
            """
            {
              "ok": true,
              "version": 2,
              "value": [
                {"kind": "playlist", "id": "playlist-5"},
                {
                  "kind": "folder",
                  "id": "folder-2",
                  "name": "Road Trip",
                  "entries": [
                    {"kind": "playlist", "id": "playlist-7"},
                    {
                      "kind": "folder",
                      "id": "folder-3",
                      "name": "Night",
                      "entries": [{"kind": "playlist", "id": "playlist-9"}]
                    }
                  ]
                }
              ]
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val outline = CoreJson.json.decodeFromJsonElement(
            ListSerializer(OutlineEntry.serializer()),
            value,
        )

        assertTrue(outline[0].isPlaylist)
        assertEquals("playlist-5", outline[0].id)
        assertTrue(outline[1].isFolder)
        assertEquals("Road Trip", outline[1].name)
        assertEquals(2, outline[1].entries.size)
        assertTrue(outline[1].entries[0].isPlaylist)
        assertTrue(outline[1].entries[1].isFolder)
        assertEquals("playlist-9", outline[1].entries[1].entries.single().id)
    }

    @Test
    fun streamSourceMatchesTheSharedRustFixture() {        val raw = requireNotNull(javaClass.getResourceAsStream("/source.json"))
            .bufferedReader()
            .use { it.readText() }

        val value = CoreJson.envelopeValue(raw)
        val source = CoreJson.json.decodeFromJsonElement(StreamSource.serializer(), value)

        assertEquals("source-7", source.sourceId)
        assertEquals("youtube", source.scope.provider)
        assertEquals("youtube-guest", source.scope.account)
        assertEquals("guest", source.scope.profile)
        assertEquals("track-9", source.trackId)
        assertEquals(StreamSourceKind.HTTP, source.kind)
        assertEquals("https://example.test/audio", source.url)
        assertEquals("Bearer secret", source.headers["Authorization"])
        assertEquals(1234L, source.durationMs)
        assertEquals("audio/mp4", source.mimeType)
        assertEquals("opus", source.codec)
        assertEquals(96000, source.bitrate)
        assertEquals(-12.5f, source.loudness?.lufs)
        assertEquals(0.75f, source.loudness?.peak)
    }

    private fun decodeSession(
        capabilitiesVersion: Int = 1,
        capabilities: String = "[]",
    ): SessionSnapshot {
        val raw =
            """
            {
              "scope": {
                "provider": "youtube",
                "account": "youtube-guest",
                "profile": "guest"
              },
              "profile": {
                "id": "guest",
                "display_name": "YouTube Music guest",
                "avatar": null
              },
              "authenticated": false,
              "shape": "saved",
              "capabilities_version": $capabilitiesVersion,
              "capabilities": $capabilities
            }
            """.trimIndent()
        val value = CoreJson.json.parseToJsonElement(raw)

        return CoreJson.json.decodeFromJsonElement(SessionSnapshot.serializer(), value)
    }
}
