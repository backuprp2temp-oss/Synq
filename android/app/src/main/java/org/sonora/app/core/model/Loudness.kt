package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/**
 * How loud a track is, as its source measured it.
 *
 * The numbers are the provider's own, so the core decides what gain they take and the player
 * only multiplies the sound with it.
 */
@Serializable
data class Loudness(
    /** The integrated loudness in LUFS. */
    val lufs: Float,
    /** The peak as a fraction of full scale, when the source says one. */
    val peak: Float? = null,
)
