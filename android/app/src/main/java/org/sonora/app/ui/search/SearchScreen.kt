package org.sonora.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.TrackRow

/** Debounced search over the guest YouTube Music catalog. */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    savedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.search_title)) },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = stringResource(R.string.search_clear),
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        )

        Box(modifier = Modifier.weight(1f)) {
            when {
                state.loading && state.results == null -> LoadingState()
                state.error != null && state.results == null -> ErrorState(
                    message = state.error,
                    onRetry = { onQueryChange(state.query) },
                )
                state.results == null || !state.searched -> EmptyState(
                    message = stringResource(R.string.search_empty),
                )
                state.results.isEmpty -> EmptyState(
                    message = stringResource(R.string.search_no_results, state.query),
                )
                else -> SearchResultsContent(
                    state = state,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                    savedTrackIds = savedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    onShowSongDetails = onShowSongDetails,
                    onStartRadio = onStartRadio,
                )
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    state: SearchUiState,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    savedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onShowSongDetails: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
) {
    val results = state.results ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        if (results.tracks.isNotEmpty()) {
            item(key = "tracks-title") {
                ResultTitle(stringResource(R.string.detail_tracks))
            }
            items(
                items = results.tracks,
                key = { track -> "track:${track.id ?: "${track.name}:${track.artistNames}"}" },
            ) { track ->
                TrackRow(
                    track = track,
                    onPlay = { onPlayTrack(track) },
                    onQueue = { onQueueTrack(track) },
                    onPlayNext = { onPlayNextTrack(track) },
                    onPlayLast = { onPlayLastTrack(track) },
                    saved = track.id in savedTrackIds,
                    onToggleSaved = onToggleTrackSaved?.let { action ->
                        { action(track) }
                    },
                    onAddToPlaylist = onAddTrackToPlaylist?.let { action ->
                        { action(track) }
                    },
                    onShowDetails = onShowSongDetails?.let { action ->
                        { action(track) }
                    },
                    onStartRadio = onStartRadio?.let { action ->
                        { action(track) }
                    },
                )
            }
        }
        if (results.albums.isNotEmpty()) {
            item(key = "albums-title") {
                ResultTitle(stringResource(R.string.detail_albums))
            }
            items(
                items = results.albums,
                key = { album -> "album:${album.id ?: album.name}" },
            ) { album ->
                AlbumResultRow(
                    album = album,
                    onClick = { album.id?.let(onOpenAlbum) },
                )
            }
        }
        if (results.artists.isNotEmpty()) {
            item(key = "artists-title") {
                ResultTitle(stringResource(R.string.detail_artist))
            }
            items(
                items = results.artists,
                key = { artist -> "artist:${artist.id ?: artist.name}" },
            ) { artist ->
                ArtistResultRow(
                    artist = artist,
                    onClick = { artist.id?.let(onOpenArtist) },
                )
            }
        }
        if (results.playlists.isNotEmpty()) {
            item(key = "playlists-title") {
                ResultTitle(stringResource(R.string.detail_playlist))
            }
            items(
                items = results.playlists,
                key = { playlist -> "playlist:${playlist.id ?: playlist.name}" },
            ) { playlist ->
                PlaylistResultRow(
                    playlist = playlist,
                    onClick = { playlist.id?.let(onOpenPlaylist) },
                )
            }
        }
    }
}

@Composable
private fun ResultTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun AlbumResultRow(
    album: Album,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = album.coverLarge ?: album.cover,
        title = album.name,
        subtitle = album.artistNames,
        fallbackIcon = Icons.Rounded.Album,
        description = stringResource(R.string.common_artist_artwork, album.name),
        onClick = onClick,
    )
}

@Composable
private fun ArtistResultRow(
    artist: Artist,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = artist.artworkUrl,
        title = artist.name,
        subtitle = "",
        fallbackIcon = Icons.Rounded.Person,
        description = stringResource(R.string.common_artist_artwork, artist.name),
        onClick = onClick,
    )
}

@Composable
private fun PlaylistResultRow(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = playlist.artworkUrl,
        title = playlist.name,
        subtitle = playlist.owner,
        fallbackIcon = Icons.Rounded.LibraryMusic,
        description = stringResource(R.string.common_artist_artwork, playlist.name),
        onClick = onClick,
    )
}

@Composable
private fun ResultRow(
    artwork: String?,
    title: String,
    subtitle: String,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (artwork != null) {
            Artwork(
                url = artwork,
                contentDescription = description,
                modifier = Modifier.size(48.dp),
            )
        } else {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = fallbackIcon, contentDescription = null)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
