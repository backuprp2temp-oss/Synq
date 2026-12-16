package org.sonora.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pins the stream levels the app asks a service for. */
class StreamQualityTest {
    @Test
    fun `a level is named the way the native core names it`() {
        assertEquals("low", StreamQuality.LOW.id)
        assertEquals("normal", StreamQuality.NORMAL.id)
        assertEquals("high", StreamQuality.HIGH.id)
        assertEquals("lossless", StreamQuality.LOSSLESS.id)
        assertEquals("hi-res", StreamQuality.HI_RES.id)
    }

    @Test
    fun `a known name finds its level and an unknown one finds none`() {
        assertEquals(StreamQuality.HIGH, StreamQuality.fromId("high"))
        assertNull(StreamQuality.fromId("perfect"))
        assertNull(StreamQuality.fromId(null))
    }

    @Test
    fun `the levels are listed best first`() {
        assertEquals(
            listOf(
                StreamQuality.HI_RES,
                StreamQuality.LOSSLESS,
                StreamQuality.HIGH,
                StreamQuality.NORMAL,
                StreamQuality.LOW,
            ),
            StreamQuality.BEST_FIRST,
        )
    }

    @Test
    fun `a level the service has plays as itself`() {
        val offers = listOf(StreamQuality.HIGH, StreamQuality.NORMAL, StreamQuality.LOW)

        assertEquals(StreamQuality.NORMAL, StreamQuality.within(StreamQuality.NORMAL, offers))
        assertEquals(StreamQuality.LOW, StreamQuality.within(StreamQuality.LOW, offers))
    }

    @Test
    fun `a level the service lacks plays as the nearest one it has`() {
        val offers = listOf(StreamQuality.HIGH, StreamQuality.NORMAL, StreamQuality.LOW)

        assertEquals(StreamQuality.HIGH, StreamQuality.within(StreamQuality.HI_RES, offers))
        assertEquals(StreamQuality.HIGH, StreamQuality.within(StreamQuality.LOSSLESS, offers))
    }

    @Test
    fun `a level below every one the service has plays as its lowest`() {
        val offers = listOf(StreamQuality.HIGH, StreamQuality.NORMAL)

        assertEquals(StreamQuality.NORMAL, StreamQuality.within(StreamQuality.LOW, offers))
    }

    @Test
    fun `a service with no levels leaves the choice as it is`() {
        assertEquals(
            StreamQuality.HIGH,
            StreamQuality.within(StreamQuality.HIGH, emptyList()),
        )
    }
}
