package org.sonora.app.ui.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.AlbumCatalogue
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.ArtistCatalogue
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.PlaylistDetail
import org.sonora.app.core.model.SongComments
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.TrackDetail
import org.sonora.app.ui.navigation.DetailKind

/** The state of one native album, artist, playlist, or song page. */
data class DetailUiState(
    val kind: DetailKind? = null,
    val id: String? = null,
    val loading: Boolean = true,
    val album: AlbumDetail? = null,
    val artist: ArtistDetail? = null,
    val playlist: PlaylistDetail? = null,
    val song: TrackDetail? = null,
    /** The releases a release page lists as related, loaded after the page itself. */
    val albumCatalogue: AlbumCatalogue? = null,
    /** The rest of an artist page, loaded after the page itself. */
    val artistCatalogue: ArtistCatalogue? = null,
    /** The comments listeners left on the song, loaded after the page itself. */
    val comments: SongComments? = null,
    /** Whether the comments of the song could not be read. */
    val commentsFailed: Boolean = false,
    val error: String? = null,
) {
    val tracks: List<Track>
        get() = album?.tracks ?: artist?.topTracks ?: playlist?.tracks.orEmpty()
}

/** Loads a detail page from the route arguments and native bridge. */
class DetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val kind = savedStateHandle.get<String>("kind")
        ?.lowercase()
        ?.let { value -> DetailKind.entries.firstOrNull { it.name.lowercase() == value } }
    private val id = savedStateHandle.get<String>("id").orEmpty()
    private val mutableState = MutableStateFlow(DetailUiState(kind = kind, id = id))

    /** The current detail-page state. */
    val state: StateFlow<DetailUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    /** Reloads the current detail page. */
    fun refresh() {
        val pageKind = kind
        if (pageKind == null || id.isBlank()) {
            mutableState.value = DetailUiState(
                kind = pageKind,
                id = id,
                loading = false,
                error = getApplication<Application>().getString(R.string.detail_missing_id),
            )
            return
        }

        viewModelScope.launch {
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                when (pageKind) {
                    DetailKind.Album -> {
                        val album = coreClient.album(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            album = album,
                        )
                        loadAlbumCatalogue(album)
                    }
                    DetailKind.Artist -> {
                        val artist = coreClient.artist(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            artist = artist,
                        )
                        loadArtistCatalogue()
                    }
                    DetailKind.Playlist -> {
                        val playlist = coreClient.playlist(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            playlist = playlist,
                        )
                    }
                    DetailKind.Song -> {
                        val song = coreClient.track(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            song = song,
                        )
                        loadComments()
                    }
                }
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: error::class.java.simpleName,
                    )
                }
            }
        }
    }

    /**
     * Loads the releases a release page lists as related.
     *
     * The rail is a second read that may fail on its own, so a page whose songs are already
     * on screen keeps them rather than turning into an error.
     */
    private suspend fun loadAlbumCatalogue(album: AlbumDetail) {
        val artistId = album.album.artistRefs.firstNotNullOfOrNull { it.id }
        val catalogue = runCatching { coreClient.albumCatalogue(id, artistId) }.getOrNull()
        if (catalogue != null) {
            mutableState.update { it.copy(albumCatalogue = catalogue) }
        }
    }

    /**
     * Loads the rest of an artist page.
     *
     * The discography is a second read that may fail on its own, so a page whose overview is
     * already on screen keeps it rather than turning into an error.
     */
    private suspend fun loadArtistCatalogue() {
        val catalogue = runCatching { coreClient.artistCatalogue(id) }.getOrNull()
        if (catalogue != null) {
            mutableState.update { it.copy(artistCatalogue = catalogue) }
        }
    }

    /**
     * Loads the comments listeners left on the song.
     *
     * The comments are a second read that may fail on its own, so a page whose song is already
     * on screen keeps it rather than turning into an error.
     */
    private suspend fun loadComments() {
        try {
            val comments = coreClient.songComments(id)
            mutableState.update { it.copy(comments = comments, commentsFailed = false) }
        } catch (_: Exception) {
            mutableState.update { it.copy(commentsFailed = true) }
        }
    }
}
