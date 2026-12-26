package org.sonora.app.ui.library

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.PlaylistOrderRequest
import org.sonora.app.core.model.Track

/** The state of the signed-in provider library. */
data class LibraryUiState(
    /** Whether the library is being loaded. */
    val loading: Boolean = false,
    /** The library last read from the provider. */
    val library: Library? = null,
    /** The folders the provider files playlists into, and the playlists in them. */
    val outline: List<OutlineEntry> = emptyList(),
    /**
     * Whether an ordinary playlist can be turned into a smart one.
     *
     * A provider that fills its playlists from rules on its own refuses to give rules to a
     * playlist filled by hand, so the action is only offered where it takes.
     */
    val smartConverts: Boolean = false,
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

    /** A folder was made. */
    data class FolderCreated(val name: String) : LibraryMessage

    /** A folder took a new name. */
    data class FolderRenamed(val name: String) : LibraryMessage

    /** A folder was deleted. */
    data object FolderDeleted : LibraryMessage

    /** A playlist or a folder moved into a folder. */
    data class MovedToFolder(val folder: String) : LibraryMessage

    /** A playlist or a folder moved back to the top level. */
    data object FolderLeft : LibraryMessage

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
    is LibraryMessage.FolderCreated -> R.string.library_folder_created
    is LibraryMessage.FolderRenamed -> R.string.library_folder_renamed
    LibraryMessage.FolderDeleted -> R.string.library_folder_deleted
    is LibraryMessage.MovedToFolder -> R.string.library_folder_moved
    LibraryMessage.FolderLeft -> R.string.library_folder_left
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
            // the library is read again only when a scan changes what the device holds.
            var lastCount: Int? = null
            localLibrary.state
                .map { it.songs }
                .distinctUntilChanged()
                .collect { count ->
                    val previous = lastCount
                    lastCount = count
                    if (previous != null && previous != count && count > 0) {
                        refresh()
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
                // Fetch library, folder outline, and smart-playlist support in parallel.
                val (library, outline, smartConverts) = coroutineScope {
                    val libraryDeferred = async { coreClient.library() }
                    val outlineDeferred = async { readOutline() }
                    val smartDeferred = async { readSmartConverts() }
                    Triple(
                        libraryDeferred.await(),
                        outlineDeferred.await(),
                        smartDeferred.await(),
                    )
                }
                mutableState.value = LibraryUiState(
                    loading = false,
                    library = library,
                    outline = outline,
                    smartConverts = smartConverts,
                )
                mutablePlaylists.value = library.playlists
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = LibraryUiState(
                    loading = false,
                    library = mutableState.value.library,
                    outline = mutableState.value.outline,
                    smartConverts = mutableState.value.smartConverts,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }

    /**
     * Whether the provider turns an ordinary playlist into a smart one when it takes rules.
     *
     * A provider without smart playlists is never asked, and a failed read keeps the answer
     * the library already had, so a provider that cannot be reached leaves the library as it
     * is.
     */
    private suspend fun readSmartConverts(): Boolean {
        val session = coreClient.session.value ?: return false
        val keeps = session.providerCapabilities.any { it.key == "smart_playlists" }
        if (!keeps) return false
        return try {
            coreClient.smartVocabulary().converts
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("library", "Cannot read the provider's smart playlist rules", error)
            mutableState.value.smartConverts
        }
    }

    /**
     * Reads the folders the provider files playlists into.
     *
     * A provider without folders is never asked, and a failed read keeps the folders already
     * there, so a provider that cannot list them leaves the library as it is.
     */
    private suspend fun readOutline(): List<OutlineEntry> {
        val session = coreClient.session.value ?: return emptyList()
        val files = session.providerCapabilities.any { it.key == "playlist_folders" }
        if (!files) return emptyList()
        return try {
            coreClient.playlistOutline()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("library", "Cannot read the playlist folders", error)
            mutableState.value.outline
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /**
     * Makes an empty playlist folder, and answers its id.
     *
     * The folder goes inside the parent the listener named, or at the top level when there is
     * none.
     */
    fun createFolder(name: String, parent: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            mutableMessages.tryEmit(LibraryMessage.Invalid(R.string.library_failed_folder_name))
            return
        }
        viewModelScope.launch {
            try {
                coreClient.createPlaylistFolder(trimmed, parent)
                mutableMessages.emit(LibraryMessage.FolderCreated(trimmed))
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Renames a playlist folder. */
    fun renameFolder(folder: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            mutableMessages.tryEmit(LibraryMessage.Invalid(R.string.library_failed_folder_name))
            return
        }
        viewModelScope.launch {
            try {
                coreClient.renamePlaylistFolder(folder, trimmed)
                mutableMessages.emit(LibraryMessage.FolderRenamed(trimmed))
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /** Deletes a playlist folder, leaving the playlists in it in the library. */
    fun deleteFolder(folder: String) {
        viewModelScope.launch {
            try {
                coreClient.deletePlaylistFolder(folder)
                mutableMessages.emit(LibraryMessage.FolderDeleted)
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableMessages.emit(LibraryMessage.Failed(error.message ?: failureDetail(error)))
            }
        }
    }

    /**
     * Moves a playlist or a folder into a folder, or back to the top level.
     *
     * The kind says what moves, since a playlist and a folder are told apart by the provider.
     * The folder's name is what the listener is told, so it names the folder it went into.
     */
    fun moveToFolder(kind: String, entry: String, folder: String?, folderName: String?) {
        viewModelScope.launch {
            try {
                coreClient.moveToFolder(kind, entry, folder)
                if (folderName == null) {
                    mutableMessages.emit(LibraryMessage.FolderLeft)
                } else {
                    mutableMessages.emit(LibraryMessage.MovedToFolder(folderName))
                }
                mutableChanges.tryEmit(Unit)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
