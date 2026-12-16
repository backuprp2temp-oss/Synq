package org.sonora.app.ui.detail

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pins how the comments of a song show when they were written. */
class CommentAgeTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private val now = 1_700_000_000L

    @Test
    fun `a comment without a time shows none`() {
        assertNull(commentAge(null, now, zone))
    }

    @Test
    fun `a comment written now shows just now`() {
        assertEquals(CommentAge.JustNow, commentAge(now, now, zone))
    }

    @Test
    fun `a comment written a minute ago is counted in minutes`() {
        assertEquals(CommentAge.Minutes(1L), commentAge(now - 60L, now, zone))
    }

    @Test
    fun `a comment written minutes ago is counted in minutes`() {
        assertEquals(CommentAge.Minutes(5L), commentAge(now - 5L * 60L, now, zone))
    }

    @Test
    fun `a comment written an hour ago shows the day and the time`() {
        val age = commentAge(now - 3L * 3_600L, now, zone)

        val earlier = age as CommentAge.Earlier
        val written = java.time.Instant.ofEpochSecond(now - 3L * 3_600L).atZone(zone)
        assertEquals(written.toLocalDate(), earlier.date)
        assertEquals(written.toLocalTime(), earlier.time)
    }

    @Test
    fun `a comment dated in the future is shown as just now`() {
        assertEquals(CommentAge.JustNow, commentAge(now + 600L, now, zone))
    }

    @Test
    fun `the moment a comment was left at is shown as a clock`() {
        assertEquals("0:42", commentMomentLabel(42_000L))
        assertEquals("1:05", commentMomentLabel(65_000L))
        assertEquals("1:01:05", commentMomentLabel(3_665_000L))
    }

    @Test
    fun `the day a comment was written keeps its own date`() {
        val age = CommentAge.Earlier(LocalDate.of(2023, 11, 14), LocalTime.of(21, 13))

        assertEquals(LocalDate.of(2023, 11, 14), age.date)
        assertEquals(LocalTime.of(21, 13), age.time)
    }
}
