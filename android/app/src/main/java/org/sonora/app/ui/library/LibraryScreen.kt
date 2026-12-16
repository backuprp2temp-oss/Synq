package org.sonora.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraRow

/** The saved library for a signed-in account, with a guest explanation otherwise. */
@Composable
fun LibraryScreen(
    session: SessionSnapshot?,
    state: LibraryUiState,
    onRetry: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onBrowseHome: () -> Unit,
    onBrowseSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onCreatePlaylist: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onUnsavedTrack: (Track) -> Unit = {},
    onUnsavedAlbum: (Album) -> Unit = {},
    onUnsavedArtist: (Artist) -> Unit = {},
    onRenamePlaylist: (Playlist) -> Unit = {},
    onDeletePlaylist: (Playlist) -> Unit = {},
    onUnsavedPlaylist: (Playlist) -> Unit = {},
    onShowSongDetails: (Track) -> Unit = {},
    onStartRadio: ((Track) -> Unit)? = null,
) {
    if (session?.authenticated != true) {
        GuestLibrary(
            onBrowseHome = onBrowseHome,
            onBrowseSearch = onBrowseSearch,
            onOpenHistory = onOpenHistory,
            modifier = modifier,
        )
        return
    }

    when {
        state.loading && state.library == null -> LoadingState(modifier)
        state.error != null && state.library == null -> ErrorState(
            message = state.error,
            onRetry = onRetry,
            modifier = modifier,
        )
        else -> SignedInLibrary(
            session = session,
            state = state,
            onPlayTrack = onPlayTrack,
            onQueueTrack = onQueueTrack,
            onPlayNextTrack = onPlayNextTrack,
            onPlayLastTrack = onPlayLastTrack,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onOpenPlaylist = onOpenPlaylist,
            onCreatePlaylist = onCreatePlaylist,
            onOpenHistory = onOpenHistory,
            onUnsavedTrack = onUnsavedTrack,
            onUnsavedAlbum = onUnsavedAlbum,
            onUnsavedArtist = onUnsavedArtist,
            onRenamePlaylist = onRenamePlaylist,
            onDeletePlaylist = onDeletePlaylist,
            onUnsavedPlaylist = onUnsavedPlaylist,
            onShowSongDetails = onShowSongDetails,
            onStartRadio = onStartRadio,
            modifier = modifier,
        )
    }
}

@Composable
private fun GuestLibrary(
    onBrowseHome: () -> Unit,
    onBrowseSearch: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.history_title),
                )
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.library_guest_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.library_guest_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FilledTonalButton(
            onClick = onBrowseHome,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Rounded.Home, contentDescription = null)
            Text(
                text = stringResource(R.string.library_browse_home),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        FilledTonalButton(
            onClick = onBrowseSearch,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            Text(
                text = stringResource(R.string.library_browse_search),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun SignedInLibrary(
    session: SessionSnapshot,
    state: LibraryUiState,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenHistory: () -> Unit,
    onUnsavedTrack: (Track) -> Unit,
    onUnsavedAlbum: (Album) -> Unit,
    onUnsavedArtist: (Artist) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onUnsavedPlaylist: (Playlist) -> Unit,
    onShowSongDetails: (Track) -> Unit,
    onStartRadio: ((Track) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val library = state.library
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        R.string.library_tab_tracks,
        R.string.library_tab_albums,
        R.string.library_tab_artists,
        R.string.library_tab_playlists,
    )

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.sonoraHeading(),
                )
                Text(
                    text = session.profile.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.history_title),
                )
            }
            FilledTonalButton(onClick = onCreatePlaylist) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Text(
                    text = stringResource(R.string.library_new_playlist),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(stringResource(label)) },
                )
            }
        }
        when (selectedTab) {
            0 -> TrackLibrary(
                tracks = library?.tracks.orEmpty(),
                onPlayTrack = onPlayTrack,
                onQueueTrack = onQueueTrack,
                onPlayNextTrack = onPlayNextTrack,
                onPlayLastTrack = onPlayLastTrack,
                onUnsavedTrack = onUnsavedTrack,
                onShowSongDetails = onShowSongDetails,
                onStartRadio = onStartRadio,
            )
            1 -> AlbumLibrary(
                albums = library?.albums.orEmpty(),
                onOpen = onOpenAlbum,
                onUnsavedAlbum = onUnsavedAlbum,
            )
            2 -> ArtistLibrary(
                artists = library?.artists.orEmpty(),
                onOpen = onOpenArtist,
                onUnsavedArtist = onUnsavedArtist,
            )
            else -> PlaylistLibrary(
                playlists = library?.playlists.orEmpty(),
                onOpen = onOpenPlaylist,
                onRenamePlaylist = onRenamePlaylist,
                onDeletePlaylist = onDeletePlaylist,
                onUnsavedPlaylist = onUnsavedPlaylist,
            )
        }
    }
}

@Composable
private fun TrackLibrary(
    tracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onUnsavedTrack: (Track) -> Unit,
    onShowSongDetails: (Track) -> Unit,
    onStartRadio: ((Track) -> Unit)?,
) {
    if (tracks.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = tracks,
            key = { _, track -> track.id ?: "${track.name}:${track.artistNames}" },
        ) { index, track ->
            TrackRow(
                track = track,
                onPlay = { onPlayTrack(track) },
                onQueue = { onQueueTrack(track) },
                onPlayNext = { onPlayNextTrack(track) },
                onPlayLast = { onPlayLastTrack(track) },
                saved = true,
                onToggleSaved = { onUnsavedTrack(track) },
                onShowDetails = { onShowSongDetails(track) },
                onStartRadio = onStartRadio?.let { action ->
                    { action(track) }
                },
                position = RowPosition(index, tracks.size),
            )
        }
    }
}

@Composable
private fun AlbumLibrary(
    albums: List<Album>,
    onOpen: (String) -> Unit,
    onUnsavedAlbum: (Album) -> Unit,
) {
    if (albums.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = albums,
            key = { _, album -> album.id ?: album.name },
        ) { index, album ->
            CatalogRow(
                name = album.name,
                detail = album.artistNames,
                cover = album.cover,
                tag = "album:${album.id ?: album.name}",
                position = RowPosition(index, albums.size),
                onClick = { album.id?.let(onOpen) },
                actions = { dismiss ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_remove_saved)) },
                        onClick = {
                            dismiss()
                            onUnsavedAlbum(album)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun ArtistLibrary(
    artists: List<Artist>,
    onOpen: (String) -> Unit,
    onUnsavedArtist: (Artist) -> Unit,
) {
    if (artists.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = artists,
            key = { _, artist -> artist.id ?: artist.name },
        ) { index, artist ->
            CatalogRow(
                name = artist.name,
                detail = "",
                cover = artist.artworkUrl,
                tag = "artist:${artist.id ?: artist.name}",
                position = RowPosition(index, artists.size),
                onClick = { artist.id?.let(onOpen) },
                actions = { dismiss ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_remove_saved)) },
                        onClick = {
                            dismiss()
                            onUnsavedArtist(artist)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun PlaylistLibrary(
    playlists: List<Playlist>,
    onOpen: (String) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onUnsavedPlaylist: (Playlist) -> Unit,
) {
    if (playlists.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = playlists,
            key = { _, playlist -> playlist.id ?: playlist.name },
        ) { index, playlist ->
            CatalogRow(
                name = playlist.name,
                detail = playlist.owner,
                cover = playlist.artworkUrl,
                tag = "playlist:${playlist.id ?: playlist.name}",
                position = RowPosition(index, playlists.size),
                onClick = { playlist.id?.let(onOpen) },
                actions = { dismiss ->
                    if (playlist.owned) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_rename)) },
                            onClick = {
                                dismiss()
                                onRenamePlaylist(playlist)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_delete)) },
                            onClick = {
                                dismiss()
                                onDeletePlaylist(playlist)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_remove_saved)) },
                        onClick = {
                            dismiss()
                            onUnsavedPlaylist(playlist)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun CatalogRow(
    name: String,
    detail: String,
    cover: String?,
    tag: String,
    position: RowPosition,
    onClick: () -> Unit,
    actions: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .sonoraRow(position, tag)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = cover,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actions != null) {
            MoreActionsMenu(
                contentDescription = stringResource(R.string.common_row_options, name),
                actions = actions,
            )
        }
    }
}
