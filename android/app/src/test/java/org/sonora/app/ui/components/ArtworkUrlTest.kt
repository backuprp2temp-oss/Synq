package org.sonora.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pins Google cover URL resizing for crisp Now Playing art and fast list scrolling. */
class ArtworkUrlTest {
    @Test
    fun upgradesSmallSquareThumbnailForHero() {
        val raw = "https://lh3.googleusercontent.com/abc123=w120-h120-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w1200-h1200-l90-rj",
            artworkUrlForSize(raw, 1200),
        )
    }

    @Test
    fun preservesAspectRatioOnWideThumbnails() {
        val raw = "https://lh3.googleusercontent.com/abc123=w320-h180-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w1200-h675-l90-rj",
            artworkUrlForSize(raw, 1200),
        )
    }

    @Test
    fun rewritesSingleSizeOptionAndGgPhtHost() {
        val raw = "https://yt3.ggpht.com/xyz=s60-c-k-c0x00ffffff-no-rj"
        assertEquals(
            "https://yt3.ggpht.com/xyz=s1200-c-k-c0x00ffffff-no-rj",
            artworkUrlForSize(raw, 1200),
        )
    }

    @Test
    fun shrinksLargeThumbnailForCompactRow() {
        val raw = "https://lh3.googleusercontent.com/abc123=w1200-h1200-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w192-h192-l90-rj",
            artworkUrlForSize(raw, 192),
        )
    }

    @Test
    fun leavesNonGoogleUrlsAndBlankUrlsUntouched() {
        val other = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
        assertEquals(other, artworkUrlForSize(other, 1200))
        assertNull(artworkUrlForSize(null, 1200))
        assertEquals("", artworkUrlForSize("", 1200))
    }
}
