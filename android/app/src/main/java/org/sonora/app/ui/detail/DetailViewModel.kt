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
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.PlaylistDetail
import org.sonora.app.core.model.Track
import org.sonora.app.ui.navigation.DetailKind

/** The state of one native album, artist, or playlist page. */
data class DetailUiState(
    val kind: DetailKind? = null,
    val id: String? = null,
    val loading: Boolean = true,
    val album: AlbumDetail? = null,
    val artist: ArtistDetail? = null,
    val playlist: PlaylistDetail? = null,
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
                    }
                    DetailKind.Artist -> {
                        val artist = coreClient.artist(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            artist = artist,
                        )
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
}
