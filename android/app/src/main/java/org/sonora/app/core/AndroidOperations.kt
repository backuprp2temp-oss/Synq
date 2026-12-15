package org.sonora.app.core

import org.sonora.app.core.model.SessionSnapshot

/** A listener-facing operation that this Android build may expose. */
enum class AndroidOperation(
    /** The provider capabilities required before the operation can be offered. */
    val requiredProviderCapabilities: Set<String>,
) {
    /** Read the active provider's catalogue and library. */
    BROWSE_LIBRARY(emptySet()),

    /** Search the active provider's catalogue. */
    SEARCH(emptySet()),

    /** Resolve and play provider tracks in Media3. */
    PLAYBACK(emptySet()),

    /** Start a provider radio station from a track or collection. */
    RADIO(setOf("radio")),

    /** Start a provider radio station from a collection. */
    COLLECTION_RADIO(setOf("collection_radio")),

    /** Download provider media for offline playback. */
    DOWNLOADS(setOf("downloads")),

    /** Read and participate in provider comments. */
    COMMENTS(setOf("comments")),

    /** Create and edit provider smart playlists. */
    SMART_PLAYLISTS(setOf("smart_playlists")),
}

/**
 * The Android operations implemented by this build.
 *
 * A provider capability says that the selected provider can perform an operation. It does not
 * say that Android has an implemented flow for that operation, so the two facts are checked
 * separately.
 */
object AndroidOperations {
    private val implemented = setOf(
        AndroidOperation.BROWSE_LIBRARY,
        AndroidOperation.SEARCH,
        AndroidOperation.PLAYBACK,
    )

    /** Whether Android implements [operation] for the provider session. */
    fun supports(session: SessionSnapshot, operation: AndroidOperation): Boolean {
        if (operation !in implemented) return false
        val available = session.providerCapabilities.mapTo(mutableSetOf()) { it.key }
        return operation.requiredProviderCapabilities.all(available::contains)
    }
}
