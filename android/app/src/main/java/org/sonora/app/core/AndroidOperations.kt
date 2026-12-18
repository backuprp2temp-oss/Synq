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

    /** Start a provider radio station from a track. */
    RADIO(setOf("radio")),

    /**
     * Start a provider radio station from a collection.
     *
     * A provider that builds such a radio itself answers with its own songs. One that does
     * not still offers a station, blended from the track radios of the collection's songs.
     */
    COLLECTION_RADIO(setOf("radio")),

    /**
     * Download provider media for offline playback.
     *
     * The app keeps the songs itself, so every provider that hands its audio over can be
     * downloaded from. One that will not hand it over is refused rather than unlocked.
     */
    DOWNLOADS(emptySet()),

    /** Read and participate in provider comments. */
    COMMENTS(setOf("comments")),

    /** Like a comment on a song, or take the like back. */
    COMMENT_LIKES(setOf("comment_likes")),

    /** Write a comment on a song, answer one, and delete one's own. */
    COMMENT_WRITING(setOf("comment_writing")),

    /** Create and edit provider smart playlists. */
    SMART_PLAYLISTS(setOf("smart_playlists")),

    /** Put a playlist's songs in the order the listener chose. */
    PLAYLIST_ORDER(setOf("playlist_order")),

    /** Change whether other listeners may see a playlist. */
    PLAYLIST_VISIBILITY(setOf("playlist_visibility")),

    /** Change a playlist's cover. */
    PLAYLIST_COVERS(setOf("playlist_covers")),

    /** Read the folders a listener files playlists into. */
    PLAYLIST_FOLDERS(setOf("playlist_folders")),

    /** Make, rename, delete and move the folders a listener files playlists into. */
    FOLDER_EDITS(setOf("folder_edits")),

    /** Keep the provider's own list of pinned rows in step with Sonora's. */
    PROVIDER_PINS(setOf("pins")),

    /** Keep the internet radio stations the provider's own server holds. */
    RADIO_STATIONS(setOf("radio_stations")),

    /** Repost tracks to the listener's followers where the provider supports reposts. */
    REPOSTS(setOf("reposts")),

    /** Look up tracks by ISRC across the active provider's catalogue. */
    ISRC_LOOKUP(setOf("isrc_lookup")),

    /** List recent releases from followed artists. */
    NEW_RELEASES(setOf("new_releases")),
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
        AndroidOperation.RADIO,
        AndroidOperation.COLLECTION_RADIO,
        AndroidOperation.DOWNLOADS,
        AndroidOperation.COMMENT_LIKES,
        AndroidOperation.COMMENT_WRITING,
        AndroidOperation.PLAYLIST_ORDER,
        AndroidOperation.PLAYLIST_VISIBILITY,
        AndroidOperation.PLAYLIST_COVERS,
        AndroidOperation.PLAYLIST_FOLDERS,
        AndroidOperation.FOLDER_EDITS,
        AndroidOperation.PROVIDER_PINS,
        AndroidOperation.RADIO_STATIONS,
        AndroidOperation.SMART_PLAYLISTS,
        AndroidOperation.REPOSTS,
        AndroidOperation.ISRC_LOOKUP,
        AndroidOperation.NEW_RELEASES,
    )

    /** Whether Android implements [operation] for the provider session. */
    fun supports(session: SessionSnapshot, operation: AndroidOperation): Boolean {
        if (operation !in implemented) return false
        val available = session.providerCapabilities.mapTo(mutableSetOf()) { it.key }
        return operation.requiredProviderCapabilities.all(available::contains)
    }
}
