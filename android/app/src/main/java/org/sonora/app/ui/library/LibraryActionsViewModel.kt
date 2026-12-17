package org.sonora.app.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.Library
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.PlaylistOrderRequest
import org.sonora.app.core.model.Track

/** The state of the signed-in provider library. */
data class LibraryUiState(
    /** Whether the library is being loaded. */
    val loading: Boolean = false,
    /** The library last read from the provider. */
    val library: Library? = null,
    /** The last library failure, when one happened. */
    val error: String? = null,
)

/** What one library edit reported to the listener. */
sealed interface LibraryMessage {
    /** The song joined a playlist. */
    data class AddedToPlaylist(val track: String, val playlist: String) : LibraryMessage

    /** A new playlist was created. */
    data class CreatedPlaylist(val name: String) : LibraryMessage

    /** A playlist took a new name. */
    data class RenamedPlaylist(val name: String) : LibraryMessage

    /** A playlist was deleted. */
    data object DeletedPlaylist : LibraryMessage

    /** A playlist left the saved library. */
    data class PlaylistUnsaved(val name: String) : LibraryMessage

    /** An item joined the saved library. */
    data class Saved(val name: String) : LibraryMessage

    /** An item left the saved library. */
    data class Unsaved(val name: String) : LibraryMessage

    /** A song left a playlist. */
    data class RemovedFromPlaylist(val name: String) : LibraryMessage

    /** A playlist became public or private. */
    data class PlaylistVisibilityChanged(val name: String, val isPublic: Boolean) : LibraryMessage

    /** A playlist took a picture of the listener's own as its cover. */
    data class PlaylistCoverChanged(val name: String) : LibraryMessage

    /** A playlist took the provider's own cover back. */
    data class PlaylistCoverRemoved(val name: String) : LibraryMessage

    /** The listener's request made no sense before it reached the provider. */
    data class Invalid(val resource: Int) : LibraryMessage

    /** The edit did not reach the provider. */
    data class Failed(val detail: String) : LibraryMessage
}

/** The string resource that reports one library edit to the listener. */
internal fun libraryMessageResource(message: LibraryMessage): Int = when (message) {
    is LibraryMessage.AddedToPlaylist -> R.string.library_added_to_playlist
    is LibraryMessage.CreatedPlaylist -> R.string.library_created_playlist
    is LibraryMessage.RenamedPlaylist -> R.string.library_renamed_playlist
    LibraryMessage.DeletedPlaylist -> R.string.library_deleted_playlist
    is LibraryMessage.PlaylistUnsaved -> R.string.library_unsaved_item
    is LibraryMessage.Saved -> R.string.library_saved_item
    is LibraryMessage.Unsaved -> R.string.library_unsaved_item
    is LibraryMessage.RemovedFromPlaylist -> R.string.library_removed_from_playlist
    is LibraryMessage.PlaylistVisibilityChanged -> R.string.library_playlist_visibility
    is LibraryMessage.PlaylistCoverChanged -> R.string.library_cover_changed
    is LibraryMessage.PlaylistCoverRemoved -> R.string.library_cover_removed
    is LibraryMessage.Invalid -> message.resource
    is LibraryMessage.Failed -> R.string.library_failed
}

/**
 * The order a playlist's songs take when one of them moves.
 *
 * Answers the order the playlist held before the move and the order the listener left it in,
 * or nothing when the move has no place to land.
 */
internal fun playlistOrderAfterMove(
    ids: List<String>,
    from: Int,
    to: Int,
): Pair<List<String>, List<String>>? {
    if (from !in ids.indices || to !in ids.indices || from == to) return null
    val wanted = ids.toMutableList()
    wanted.add(to, wanted.removeAt(from))
    return ids to wanted
}

/**
 * The library the listener sees and the edits the listener can make, shared by every destination.
 *
 * The playlist picker, the playlist editor, and the saved-item toggles all reach the provider
 * through this one view model, so every screen agrees on what the library holds.
 */
class LibraryActionsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val localLibrary = (application as SonoraApplication).localLibrary
    private val mutableState = MutableStateFlow(LibraryUiState())
    private val mutablePlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    private val mutablePickerTrack = MutableStateFlow<Track?>(null)
    private val mutableMessages = MutableSharedFlow<LibraryMessage>(extraBufferCapacity = 8)
    private val mutableChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    private var loadJob: Job? = null

    /** The current library state. */
    val state: StateFlow<LibraryUiState> = mutableState.asStateFlow()

    /** The playlists the signed-in account may add songs to. */
    val playlists: StateFlow<List<Playlist>> = mutablePlaylists.asStateFlow()

    /** The song waiting for a playlist while the picker is open. */
    val pickerTrack: StateFlow<Track?> = mutablePickerTrack.asStateFlow()

    /** What each library edit reported to the listener. */
    val messages: SharedFlow<LibraryMessage> = mutableMessages.asSharedFlow()

    /**
     * Emits after every library edit that reached the provider.
     *
     * An open page watches this to reload the provider state it shows, because a rename or a
     * visibility change in the provider is invisible until the page reads it again.
     */
    val changes: SharedFlow<Unit> = mutableChanges.asSharedFlow()

    init {
        viewModelScope.launch {
            coreClient.session
                .filterNotNull()
                .distinctUntilChangedBy { session ->
                    "${session.scope.provider}:${session.scope.account}:${session.profile.id}"
                }
                .collect { session ->
                    // A guest session has no saved library of its own, but the files the
                    // device holds are in the library beside whatever the provider serves.
                    loadJob?.cancel()
                    mutablePlaylists.value = emptyList()
                    refresh()
                }
        }
        viewModelScope.launch {
            // The files on the device join the library beside the provider's own rows, so
            // the library is read again whenever a scan has changed what the device holds.
            var seen = false
            localLibrary.state
                .map { it.songs }
                .distinctUntilChanged()
                .collect { songs ->
                    if (seen) {
                        refresh()
                    } else {
                        seen = true
                    }
                }
        }
    }

    /** Reloads the saved library and the playlists the account may add songs to. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val library = coreClient.library()
                mutableState.value = LibraryUiState(loading = false, library = library)
                mutablePlaylists.value = library.playlists
            } catch (error: Exception) {
                mutableState.value = LibraryUiState(
                    loading = false,
                    library = mutableState.value.library,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }

    /** Opens the playlist picker for one song. */
    fun requestAddToPlaylist(track: Track) {
        mutablePickerTrack.value = track
    }

    /** Closes the playlist picker. */
    fun dismissPicker() {
        mutablePickerTrack.value = null
    }

    /** Adds the picked song to one playlist. */
    fun addToPlaylist(playlist: Playlist) {
        val track = mutablePickerTrack.value ?: return
        val trackId = track.id
        val playlistId = playlist.id
        if (trackId == null || playlistId == null) {
            mutableMessages.tryEmit(
                LibraryMessage.Invalid(R.string.library_failed_track_id),
            )
            return
        }
        viewModelScope.launch {
            try {
                coreClient.addTrackToPlaylist(playlistId, trackId)
                mutablePickerTrack.value = null
                mutableMessages.emit(LibraryMessage.AddedToPlaylist(track.name, playlist.name))
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Creates a playlist, and adds the picked song to it when the picker is open. */
    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            mutableMessages.tryEmit(
                LibraryMessage.Invalid(R.string.library_failed_playlist_name),
            )
            return
        }
        viewModelScope.launch {
            try {
                val playlistId = coreClient.createPlaylist(trimmed)
                mutableMessages.emit(LibraryMessage.CreatedPlaylist(trimmed))
                mutableChanges.tryEmit(Unit)
                val track = mutablePickerTrack.value
                val trackId = track?.id
                if (track != null && trackId != null) {
                    coreClient.addTrackToPlaylist(playlistId, trackId)
                    mutablePickerTrack.value = null
                    mutableMessages.emit(LibraryMessage.AddedToPlaylist(track.name, trimmed))
                }
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Gives a playlist a new name. */
    fun renamePlaylist(playlistId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            mutableMessages.tryEmit(
                LibraryMessage.Invalid(R.string.library_failed_playlist_name),
            )
            return
        }
        viewModelScope.launch {
            try {
                coreClient.renamePlaylist(playlistId, trimmed)
                mutableMessages.emit(LibraryMessage.RenamedPlaylist(trimmed))
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Deletes a playlist from the provider's library. */
    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            try {
                coreClient.deletePlaylist(playlistId)
                mutableMessages.emit(LibraryMessage.DeletedPlaylist)
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Saves or unsaves a playlist in the provider's library. */
    fun setPlaylistSaved(playlistId: String, saved: Boolean, name: String) {
        viewModelScope.launch {
            try {
                coreClient.setPlaylistSaved(playlistId, saved)
                mutableMessages.emit(
                    if (saved) {
                        LibraryMessage.Saved(name)
                    } else {
                        LibraryMessage.PlaylistUnsaved(name)
                    },
                )
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Saves or unsaves one song in the provider's library. */
    fun setTrackSaved(trackId: String, saved: Boolean, name: String) {
        viewModelScope.launch {
            try {
                coreClient.setTrackSaved(trackId, saved)
                mutableMessages.emit(
                    if (saved) LibraryMessage.Saved(name) else LibraryMessage.Unsaved(name),
                )
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Saves or unsaves one release in the provider's library. */
    fun setAlbumSaved(albumId: String, saved: Boolean, name: String) {
        viewModelScope.launch {
            try {
                coreClient.setAlbumSaved(albumId, saved)
                mutableMessages.emit(
                    if (saved) LibraryMessage.Saved(name) else LibraryMessage.Unsaved(name),
                )
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Saves or unsaves one artist in the provider's library. */
    fun setArtistSaved(artistId: String, saved: Boolean, name: String) {
        viewModelScope.launch {
            try {
                coreClient.setArtistSaved(artistId, saved)
                mutableMessages.emit(
                    if (saved) LibraryMessage.Saved(name) else LibraryMessage.Unsaved(name),
                )
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Makes a playlist public or private. */
    fun setPlaylistPublic(playlistId: String, isPublic: Boolean, name: String) {
        viewModelScope.launch {
            try {
                coreClient.setPlaylistPublic(playlistId, isPublic)
                mutableMessages.emit(LibraryMessage.PlaylistVisibilityChanged(name, isPublic))
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /**
     * Gives a playlist a picture of the listener's own as its cover.
     *
     * The picture is read from the place the listener chose it in, and handed to the provider
     * as the bytes it is. A picture too large to hold, or one that cannot be opened, is
     * refused before it reaches the provider.
     */
    fun setPlaylistCover(playlistId: String, name: String, picture: Uri) {
        viewModelScope.launch {
            val read = withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                readCoverPicture { resolver.openInputStream(picture) }
            }
            val bytes = when (read) {
                is CoverPicture.Bytes -> read.value
                CoverPicture.TooLarge -> {
                    mutableMessages.emit(LibraryMessage.Invalid(R.string.library_cover_too_large))
                    return@launch
                }
                CoverPicture.Unopenable -> {
                    mutableMessages.emit(LibraryMessage.Invalid(R.string.library_cover_unopenable))
                    return@launch
                }
            }
            try {
                coreClient.editPlaylistAppearance(playlistId = playlistId, image = bytes)
                mutableMessages.emit(LibraryMessage.PlaylistCoverChanged(name))
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Puts the provider's own cover back on a playlist. */
    fun resetPlaylistCover(playlistId: String, name: String) {
        viewModelScope.launch {
            try {
                coreClient.editPlaylistAppearance(playlistId = playlistId, image = null)
                mutableMessages.emit(LibraryMessage.PlaylistCoverRemoved(name))
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Removes one song from one playlist. */
    fun removeTrackFromPlaylist(playlistId: String, trackId: String, name: String) {
        viewModelScope.launch {
            try {
                coreClient.removeTrackFromPlaylist(playlistId, trackId)
                mutableMessages.emit(LibraryMessage.RemovedFromPlaylist(name))
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Puts one playlist's songs in the order the listener chose. */
    fun reorderPlaylist(playlistId: String, seen: List<String>, wanted: List<String>) {
        viewModelScope.launch {
            try {
                coreClient.reorderPlaylist(
                    PlaylistOrderRequest(
                        playlistId = playlistId,
                        seen = seen,
                        wanted = wanted,
                    ),
                )
                mutableChanges.tryEmit(Unit)
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /**
     * Moves one song to another place in a playlist.
     *
     * The provider receives the order the playlist held before the move and the order the
     * listener left it in, so a playlist that changed underneath refuses the move rather than
     * land the song somewhere else.
     */
    fun moveTrackInPlaylist(
        playlistId: String,
        tracks: List<Track>,
        from: Int,
        to: Int,
    ) {
        val ids = tracks.map { it.id }
        if (ids.any { it == null }) {
            mutableMessages.tryEmit(
                LibraryMessage.Invalid(R.string.library_failed_track_order),
            )
            return
        }
        val order = playlistOrderAfterMove(ids.filterNotNull(), from, to) ?: return
        reorderPlaylist(playlistId, order.first, order.second)
    }

    private fun failureDetail(error: Exception): String =
        error.message?.takeIf { it.isNotBlank() }
            ?: getApplication<Application>().getString(R.string.library_failed_unknown)
}
