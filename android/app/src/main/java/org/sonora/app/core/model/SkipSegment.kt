package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One section of a track that is not music, such as a sponsor read.
 *
 * The section is given in milliseconds from the start of the track, so the player can seek over
 * it without asking the provider again.
 */
@Serializable
data class SkipSegment(
    /** Where the section starts, in milliseconds from the start of the track. */
    @SerialName("start_ms")
    val startMs: Long,
    /** Where the section ends, in milliseconds from the start of the track. */
    @SerialName("end_ms")
    val endMs: Long,
    /**
     * The length of the recording the section was marked on, in milliseconds.
     *
     * The section is only played over when the song playing is that recording, so a section
     * marked on another take never cuts the music short.
     */
    @SerialName("recording_ms")
    val recordingMs: Long = 0,
) {
    /** Whether the position [positionMs] falls inside this section. */
    fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs

    /**
     * Whether this section was marked on a recording of [durationMs], give or take rounding.
     *
     * An unknown or different length must never cause an automatic seek, so a song of another
     * length plays as it is.
     */
    fun matchesDuration(durationMs: Long): Boolean =
        durationMs > 0 && kotlin.math.abs(recordingMs - durationMs) <= DURATION_TOLERANCE_MS
}

/** How far the length of the recording may differ from the length of the song. */
private const val DURATION_TOLERANCE_MS = 2_000L
