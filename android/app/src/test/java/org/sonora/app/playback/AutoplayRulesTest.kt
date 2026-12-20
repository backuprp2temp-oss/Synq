package org.sonora.app.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.RadioContinuation

/** Pins the pure policy rules for Spotify-style autoplay suggestions. */
class AutoplayRulesTest {
    @Test
    fun `local files and live internet stations never seed autoplay`() {
        assertFalse(AutoplayRules.isEligibleTrackId(null))
        assertFalse(AutoplayRules.isEligibleTrackId(""))
        assertFalse(AutoplayRules.isEligibleTrackId("   "))
        assertFalse(AutoplayRules.isEligibleTrackId("local:42"))
        assertFalse(AutoplayRules.isEligibleTrackId("station:https://radio.example/stream"))
        assertTrue(AutoplayRules.isEligibleTrackId("dQw4w9WgXcQ"))
    }

    @Test
    fun `autoplay stops under repeat all, explicit stations, or unsupported providers`() {
        assertTrue(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_OFF,
                stationActive = false,
                supportsRadio = true,
                currentTrackId = "track-1",
                suppressedForTrackId = null,
            ),
        )
        assertTrue(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_ONE,
                stationActive = false,
                supportsRadio = true,
                currentTrackId = "track-1",
                suppressedForTrackId = null,
            ),
        )
        assertFalse(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_ALL,
                stationActive = false,
                supportsRadio = true,
                currentTrackId = "track-1",
                suppressedForTrackId = null,
            ),
        )
        assertFalse(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_OFF,
                stationActive = true,
                supportsRadio = true,
                currentTrackId = "track-1",
                suppressedForTrackId = null,
            ),
        )
        assertFalse(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_OFF,
                stationActive = false,
                supportsRadio = false,
                currentTrackId = "track-1",
                suppressedForTrackId = null,
            ),
        )
        assertFalse(
            AutoplayRules.canSuggest(
                enabled = true,
                repeatMode = Player.REPEAT_MODE_OFF,
                stationActive = false,
                supportsRadio = true,
                currentTrackId = "track-1",
                suppressedForTrackId = "track-1",
            ),
        )
    }

    @Test
    fun `fetch triggers when no suggestions exist or upcoming drops below lookahead`() {
        assertTrue(AutoplayRules.needsFetch(upcomingCount = 15, suggestedCount = 0))
        assertTrue(AutoplayRules.needsFetch(upcomingCount = 9, suggestedCount = 5))
        assertFalse(AutoplayRules.needsFetch(upcomingCount = 10, suggestedCount = 5))
        assertFalse(AutoplayRules.needsFetch(upcomingCount = 20, suggestedCount = 20))
    }

    @Test
    fun `chooseSeed follows continuation then drifts to the last queued track when exhausted`() {
        val continuation = RadioContinuation(provider = "next-token")
        assertEquals(
            AutoplaySeed(trackId = "track-1", continuation = continuation, dry = 1),
            AutoplayRules.chooseSeed(
                currentTrackId = "track-1",
                lastUpcomingTrackId = "track-9",
                seededTrackId = "track-1",
                continuation = continuation,
                dry = 1,
                exhaustedSeeds = emptySet(),
            ),
        )
        assertEquals(
            AutoplaySeed(trackId = "track-9"),
            AutoplayRules.chooseSeed(
                currentTrackId = "track-1",
                lastUpcomingTrackId = "track-9",
                seededTrackId = "track-1",
                continuation = null,
                dry = 0,
                exhaustedSeeds = setOf("track-1"),
            ),
        )
        assertNull(
            AutoplayRules.chooseSeed(
                currentTrackId = "track-1",
                lastUpcomingTrackId = "track-9",
                seededTrackId = "track-1",
                continuation = null,
                dry = 0,
                exhaustedSeeds = setOf("track-1", "track-9"),
            ),
        )
    }
}
