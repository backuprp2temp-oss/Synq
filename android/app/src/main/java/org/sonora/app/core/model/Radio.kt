package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/** One stretch of a radio station. */
@Serializable
data class RadioStation(
    /** The songs this stretch of the station holds. */
    val tracks: List<Track> = emptyList(),
    /** Where the station goes on from, when it has more to give. */
    val next: RadioContinuation? = null,
    /** How few songs may be left before the next stretch of the station is asked for. */
    val lookahead: Int = 0,
    /** How many stretches in a row have come back without a song the queue has not heard. */
    val dry: Int = 0,
)

/** What the app knows of the station it is following when it asks for the next stretch. */
@Serializable
data class RadioRequest(
    /** Where the station goes on from, when it has more to give. */
    val continuation: RadioContinuation? = null,
    /** How many stretches in a row have come back without a song the queue has not heard. */
    val dry: Int = 0,
    /** The songs the queue already holds, which the next stretch leaves out. */
    val heard: List<String> = emptyList(),
)

/** Where a radio station goes on from. */
@Serializable
data class RadioContinuation(
    /** The provider's own continuation token. */
    val provider: String? = null,
    /** The blend seeds and cursor, when Sonora blends the station itself. */
    val blend: RadioBlend? = null,
)

/** The songs a blended radio was seeded from and where it has got to. */
@Serializable
data class RadioBlend(
    /** The songs the station grew from, in order. */
    val seeds: List<String> = emptyList(),
    /** How many of the seeds the station has already dealt out. */
    val at: Int = 0,
)
