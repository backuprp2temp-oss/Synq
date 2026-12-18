package org.sonora.app.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ArtistRef
import org.sonora.app.core.model.Track

/** Pins the reading of an artist's biography and of the songs favorited by an artist. */
class AboutArtistTest {
    @Test
    fun aBiographyWithNoMarkupIsReadAsItIs() {
        val biography = readBiography("A singer from Bristol.")

        assertEquals("A singer from Bristol.", biography.text)
        assertTrue(biography.italics.isEmpty())
    }

    @Test
    fun aBiographyWithNoTextIsEmpty() {
        assertEquals("", readBiography(null).text)
        assertEquals("", readBiography("").text)
    }

    @Test
    fun theMarkedWordsOfABiographyAreSlanted() {
        val biography = readBiography("He plays <i>Jazz</i> and <i>Blues</i>.")

        assertEquals("He plays Jazz and Blues.", biography.text)
        assertEquals(listOf(9 until 13, 18 until 23), biography.italics)
    }

    @Test
    fun aTagThatIsNeverClosedIsDropped() {
        val biography = readBiography("He plays <i>Jazz.")

        assertEquals("He plays Jazz.", biography.text)
        assertTrue(biography.italics.isEmpty())
    }

    @Test
    fun aClosingTagWithoutAnOpeningOneIsDropped() {
        val biography = readBiography("He plays Jazz</i>.")

        assertEquals("He plays Jazz.", biography.text)
        assertTrue(biography.italics.isEmpty())
    }

    @Test
    fun theSongsOfAnArtistAreTheOnesCreditingIt() {
        val songs = listOf(
            song("track-1", artistId = "artist-1"),
            song("track-2", artistId = "artist-2"),
            song("track-3", artistId = null),
        )

        val favorites = favoritesByArtist(songs, "artist-1")

        assertEquals(listOf("track-1"), favorites.mapNotNull { it.id })
    }

    @Test
    fun aSongOfNoArtistBelongsToNobody() {
        val songs = listOf(song("track-1", artistId = null))

        assertTrue(favoritesByArtist(songs, "artist-1").isEmpty())
        assertTrue(favoritesByArtist(songs, null).isEmpty())
        assertTrue(favoritesByArtist(songs, "").isEmpty())
    }

    private fun song(id: String, artistId: String?): Track = Track(
        id = id,
        name = "A Song",
        artistRefs = listOf(ArtistRef(name = "An Artist", id = artistId)),
    )
}
