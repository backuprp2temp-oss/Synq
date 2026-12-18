package org.sonora.app.playback

import androidx.media3.datasource.cache.CacheSpan
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the order the songs are made room in when the cache is full. */
class PlaybackCacheEvictionTest {
    @Test
    fun theSongPlayedLongestAgoMakesRoomFirst() {
        val spans = listOf(
            span("played-lately", touched = 300),
            span("played-long-ago", touched = 100),
            span("played-in-between", touched = 200),
        )

        val order = leastRecentlyPlayedFirst(spans).map { it.key }

        assertEquals(
            listOf("played-long-ago", "played-in-between", "played-lately"),
            order,
        )
    }

    @Test
    fun songsPlayedAtTheSameMomentAreOrderedByTheirName() {
        val spans = listOf(
            span("second", touched = 100),
            span("first", touched = 100),
        )

        val order = leastRecentlyPlayedFirst(spans).map { it.key }

        assertEquals(listOf("first", "second"), order)
    }

    private fun span(key: String, touched: Long): CacheSpan =
        CacheSpan(key, 0, 100, touched, null)
}
