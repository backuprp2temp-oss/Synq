package org.sonora.app.core

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.sonora.app.core.model.LocalPlaylist
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.UnmatchedTrack

/**
 * Keeps on-device playlists in a private JSON file under the app's files directory.
 *
 * Storing imported playlists locally lets guest listeners keep and play imported collections
 * without signing in, and keeps large track lists out of SharedPreferences.
 */
class LocalPlaylistStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val tempFile = File(context.applicationContext.filesDir, "$FILE_NAME.tmp")
    private val mutablePlaylists = MutableStateFlow(read())

    /** Every local playlist, newest first. */
    val playlists: StateFlow<List<LocalPlaylist>> = mutablePlaylists.asStateFlow()

    /** Finds one local playlist by [id], or null if it has been removed. */
    @Synchronized
    fun find(id: String): LocalPlaylist? = mutablePlaylists.value.firstOrNull { it.id == id }

    /** Saves a new local playlist and returns it. */
    @Synchronized
    fun create(
        name: String,
        tracks: List<Track>,
        sourceLabel: String? = null,
        unmatchedTracks: List<UnmatchedTrack> = emptyList(),
    ): LocalPlaylist {
        val playlist = LocalPlaylist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { DEFAULT_NAME },
            createdAt = System.currentTimeMillis(),
            tracks = tracks,
            sourceLabel = sourceLabel,
            unmatchedTracks = unmatchedTracks,
        )
        write(listOf(playlist) + mutablePlaylists.value)
        return playlist
    }

    /** Renames an existing local playlist. */
    @Synchronized
    fun rename(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        write(
            mutablePlaylists.value.map { playlist ->
                if (playlist.id == id) playlist.copy(name = trimmed) else playlist
            },
        )
    }

    /** Deletes one local playlist from the device. */
    @Synchronized
    fun delete(id: String) {
        write(mutablePlaylists.value.filterNot { it.id == id })
    }

    /** Removes one track occurrence at [index] from a local playlist. */
    @Synchronized
    fun removeTrackAt(id: String, index: Int) {
        write(
            mutablePlaylists.value.map { playlist ->
                if (playlist.id == id && index in playlist.tracks.indices) {
                    val kept = playlist.tracks.toMutableList().apply { removeAt(index) }
                    playlist.copy(tracks = kept)
                } else {
                    playlist
                }
            },
        )
    }

    /** Removes one unmatched placeholder at [index] from a local playlist. */
    @Synchronized
    fun removeUnmatchedAt(id: String, index: Int) {
        write(
            mutablePlaylists.value.map { playlist ->
                if (playlist.id == id && index in playlist.unmatchedTracks.indices) {
                    val kept = playlist.unmatchedTracks.toMutableList().apply { removeAt(index) }
                    playlist.copy(unmatchedTracks = kept)
                } else {
                    playlist
                }
            },
        )
    }

    /**
     * Toggles [track] in the on-device Liked songs playlist so guests can like songs without
     * signing in. Returns true if the song is now liked.
     */
    @Synchronized
    fun toggleLiked(track: Track, likedTitle: String): Boolean {
        val trackId = track.id?.takeIf { it.isNotBlank() } ?: return false
        val current = mutablePlaylists.value
        val existing = current.firstOrNull { it.id == LIKED_PLAYLIST_ID }
        if (existing == null) {
            val created = LocalPlaylist(
                id = LIKED_PLAYLIST_ID,
                name = likedTitle,
                createdAt = System.currentTimeMillis(),
                tracks = listOf(track),
                sourceLabel = "Favorites",
            )
            write(listOf(created) + current)
            return true
        }
        val alreadyLiked = existing.tracks.any { it.id == trackId }
        val updatedTracks = if (alreadyLiked) {
            existing.tracks.filterNot { it.id == trackId }
        } else {
            listOf(track) + existing.tracks
        }
        val updatedPlaylist = existing.copy(tracks = updatedTracks)
        write(
            current.map { playlist ->
                if (playlist.id == LIKED_PLAYLIST_ID) updatedPlaylist else playlist
            },
        )
        return !alreadyLiked
    }

    /** Replaces an unmatched placeholder at [unmatchedIndex] with a matched [track]. */
    @Synchronized
    fun resolveUnmatched(id: String, unmatchedIndex: Int, track: Track) {
        write(
            mutablePlaylists.value.map { playlist ->
                if (playlist.id == id && unmatchedIndex in playlist.unmatchedTracks.indices) {
                    val keptUnmatched = playlist.unmatchedTracks.toMutableList().apply {
                        removeAt(unmatchedIndex)
                    }
                    playlist.copy(
                        tracks = playlist.tracks + track,
                        unmatchedTracks = keptUnmatched,
                    )
                } else {
                    playlist
                }
            },
        )
    }

    private fun read(): List<LocalPlaylist> {
        if (!file.isFile) return emptyList()
        return try {
            val raw = file.bufferedReader(Charsets.UTF_8).use { it.readText() }
            CoreJson.json.decodeFromString(StoredLocalPlaylists.serializer(), raw).playlists
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun write(playlists: List<LocalPlaylist>) {
        try {
            val raw = CoreJson.json.encodeToString(
                StoredLocalPlaylists.serializer(),
                StoredLocalPlaylists(playlists = playlists),
            )
            tempFile.bufferedWriter(Charsets.UTF_8).use { it.write(raw) }
            if (!tempFile.renameTo(file)) {
                file.bufferedWriter(Charsets.UTF_8).use { it.write(raw) }
                tempFile.delete()
            }
        } catch (_: Exception) {
            tempFile.delete()
        }
        mutablePlaylists.value = playlists
    }

    @Serializable
    private data class StoredLocalPlaylists(
        val playlists: List<LocalPlaylist> = emptyList(),
    )

    companion object {
        /** Stable id for the on-device Liked songs playlist used by guests. */
        const val LIKED_PLAYLIST_ID = "local_liked_songs"

        private const val FILE_NAME = "local_playlists.json"
        private const val DEFAULT_NAME = "Imported playlist"
    }
}
