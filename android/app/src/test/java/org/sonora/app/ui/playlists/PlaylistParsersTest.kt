package org.sonora.app.ui.playlists

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Track

class PlaylistParsersTest {
    @Test
    fun `extracts spotify playlist id from common link formats`() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            parseSpotifyPlaylistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"),
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            parseSpotifyPlaylistId("https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            parseSpotifyPlaylistId("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            parseSpotifyPlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertNull(parseSpotifyPlaylistId("https://example.com/playlist/123"))
    }

    @Test
    fun `parses spotify embed html and flags 100 track limit`() {
        val trackItems = (1..100).joinToString(",") { i ->
            """{"title":"Song $i","subtitle":"Artist $i","duration":200000}"""
        }
        val html = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {"props":{"pageProps":{"state":{"data":{"entity":{"name":"Road Trip","trackList":[$trackItems]}}}}}}
            </script>
            </body></html>
        """.trimIndent()

        val parsed = parseSpotifyEmbedHtml(html)
        assertNotNull(parsed)
        assertEquals("Road Trip", parsed!!.name)
        assertEquals(100, parsed.tracks.size)
        assertTrue(parsed.truncatedAtEmbedLimit)
        assertEquals("Song 1", parsed.tracks.first().title)
        assertEquals("Artist 1", parsed.tracks.first().artist)
        assertEquals(200000L, parsed.tracks.first().durationMillis)
    }

    @Test
    fun `parses quoted exportify csv rows with isrc and duration`() {
        val csv = listOf(
            "\"Track Name\",\"Artist Name(s)\",\"Album Name\",\"Duration (ms)\",\"ISRC\"",
            "\"Hello, World\",\"Ada; Grace\",\"First Album\",\"215000\",\"USRC17607839\"",
            "\"Night \"\"Drive\"\"\",\"Kavinsky\",\"OutRun\",\"258000\",\"FRZ111000240\"",
        ).joinToString("\n")

        val parsed = parseCsvPlaylist(csv, "Favorites")
        assertEquals("Favorites", parsed.name)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Hello, World", parsed.tracks[0].title)
        assertEquals("Ada, Grace", parsed.tracks[0].artist)
        assertEquals("USRC17607839", parsed.tracks[0].isrc)
        assertEquals(215000L, parsed.tracks[0].durationMillis)
        assertEquals("Night \"Drive\"", parsed.tracks[1].title)
    }

    @Test
    fun `parses m3u playlists with extinf and playlist title`() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Late Night
            #EXTINF:240,The Weeknd - Blinding Lights
            /music/blinding_lights.mp3
            #EXTINF:195,Dua Lipa - Levitating
            /music/levitating.mp3
        """.trimIndent()

        val parsed = parseM3uPlaylist(m3u, "Fallback")
        assertEquals("Late Night", parsed.name)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Blinding Lights", parsed.tracks[0].title)
        assertEquals("The Weeknd", parsed.tracks[0].artist)
        assertEquals(240_000L, parsed.tracks[0].durationMillis)
        assertFalse(parsed.truncatedAtEmbedLimit)
    }

    @Test
    fun `parses plain text track lists stripping bullets and numbers`() {
        val raw = """
            1. Starboy - The Weeknd
            - Levitating — Dua Lipa
            Midnight City by M83
        """.trimIndent()

        val parsed = parseTextTrackList(raw, "Mix")
        assertEquals(3, parsed.tracks.size)
        assertEquals("Starboy", parsed.tracks[0].title)
        assertEquals("The Weeknd", parsed.tracks[0].artist)
        assertEquals("Levitating", parsed.tracks[1].title)
        assertEquals("Midnight City", parsed.tracks[2].title)
        assertEquals("M83", parsed.tracks[2].artist)
    }

    @Test
    fun `scores exact title artist and duration higher than loose match`() {
        val seed = ImportedTrackSeed("Blinding Lights", "The Weeknd", durationMillis = 200_000L)
        val exact = Track(id = "1", name = "Blinding Lights", artists = listOf("The Weeknd"), durationMs = 200_000L)
        val wrong = Track(id = "2", name = "Blinding Lights Cover", artists = listOf("Random Band"), durationMs = 320_000L)

        assertTrue(scoreTrackMatch(seed, exact) > scoreTrackMatch(seed, wrong))
        assertTrue(scoreTrackMatch(seed, exact) >= 95)
    }

    @Test
    fun `cleans noisy titles and builds multi-query fallbacks`() {
        assertEquals("Khairiyat", cleanTitleForSearch("Khairiyat (Bonus Track)"))
        assertEquals("Tum Hi Ho", cleanTitleForSearch("Tum Hi Ho (From \"Aashiqui 2\")"))
        assertEquals("Starboy", cleanTitleForSearch("Starboy (feat. Daft Punk) [Official Video]"))
        assertEquals("Arijit Singh", primaryArtist("Arijit Singh, Mithoon, Pritam"))

        val seed = ImportedTrackSeed(
            title = "Khairiyat (Bonus Track)",
            artist = "Arijit Singh, Pritam",
        )
        val queries = searchQueriesForSeed(seed)
        assertEquals(
            listOf(
                "Khairiyat Arijit Singh",
                "Khairiyat (Bonus Track) Arijit Singh, Pritam",
                "Khairiyat",
                "Khairiyat (Bonus Track)",
            ),
            queries,
        )
    }
}
