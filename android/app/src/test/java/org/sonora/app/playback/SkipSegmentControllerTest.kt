package org.sonora.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.Track

/** Pins the rule the player follows when a song carries sections that are not music. */
class SkipSegmentControllerTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private fun song(id: String = "track-1", durationMs: Long = 180_000): Track =
        Track(id = id, name = "Song", durationMs = durationMs)

    @Test
    fun aSectionIsSeekedOverOnce() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = {
                listOf(SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 180_000))
            },
        )
        controller.start(song())

        assertEquals(2_000L, controller.seekTarget(1_500))
        assertNull(controller.seekTarget(1_500))
    }

    @Test
    fun aSectionOfAnotherRecordingIsLeftAlone() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = {
                listOf(SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 200_000))
            },
        )
        controller.start(song())

        assertNull(controller.seekTarget(1_500))
    }

    @Test
    fun aSongOfUnknownLengthIsLeftAlone() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = {
                listOf(SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 0))
            },
        )
        controller.start(song(durationMs = 0))

        assertNull(controller.seekTarget(1_500))
    }

    @Test
    fun touchingSectionsAreSkippedInOneGo() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = {
                listOf(
                    SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 180_000),
                    SkipSegment(startMs = 2_000, endMs = 3_000, recordingMs = 180_000),
                )
            },
        )
        controller.start(song())

        assertEquals(3_000L, controller.seekTarget(1_500))
    }

    @Test
    fun aSongWithoutSectionsPlaysAsItIs() {
        val controller = SkipSegmentController(scope = scope, lookup = { emptyList() })
        controller.start(song())

        assertNull(controller.seekTarget(1_500))
    }

    @Test
    fun anotherSongStartsWithNoSectionsOfItsOwn() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = { track ->
                if (track.id == "track-1") {
                    listOf(SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 180_000))
                } else {
                    emptyList()
                }
            },
        )
        controller.start(song("track-1"))
        assertEquals(2_000L, controller.seekTarget(1_500))

        controller.start(song("track-2"))

        assertNull(controller.seekTarget(1_500))
    }

    @Test
    fun thePlayerIsToldWhichSectionsToDraw() {
        val controller = SkipSegmentController(
            scope = scope,
            lookup = {
                listOf(
                    SkipSegment(startMs = 1_000, endMs = 2_000, recordingMs = 180_000),
                    SkipSegment(startMs = 2_000, endMs = 3_000, recordingMs = 180_000),
                    SkipSegment(startMs = 9_000, endMs = 10_000, recordingMs = 180_000),
                )
            },
        )
        controller.start(song())

        val ranges = controller.ranges()

        assertEquals(2, ranges.size)
        assertEquals(1_000L, ranges[0].startMs)
        assertEquals(3_000L, ranges[0].endMs)
        assertEquals(9_000L, ranges[1].startMs)
    }
}
