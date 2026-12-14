package org.sonora.app.core

import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.Track

/** Pins the JSON shapes exchanged with the Rust JNI bridge. */
class NativeContractTest {
    @Test
    fun trackDecodesTheRustSnakeCaseShape() {
        val raw =
            """
            {
              "ok": true,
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
    fun homeDecodesTheTaggedShelfShape() {
        val raw =
            """
            {
              "ok": true,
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
    fun streamSourceKeepsPlaybackMetadata() {
        val raw =
            """
            {
              "ok": true,
              "value": {
                "url": "https://example.test/audio",
                "headers": {"User-Agent": "Sonora"},
                "duration_ms": 4321,
                "mime_type": "audio/mp4",
                "codec": "mp4a.40.2",
                "bitrate": 128000
              }
            }
            """.trimIndent()

        val value = CoreJson.envelopeValue(raw)
        val source = CoreJson.json.decodeFromJsonElement(StreamSource.serializer(), value)

        assertEquals("https://example.test/audio", source.url)
        assertEquals("Sonora", source.headers["User-Agent"])
        assertEquals(4321L, source.durationMs)
        assertEquals("audio/mp4", source.mimeType)
        assertEquals("mp4a.40.2", source.codec)
        assertEquals(128000, source.bitrate)
    }
}
