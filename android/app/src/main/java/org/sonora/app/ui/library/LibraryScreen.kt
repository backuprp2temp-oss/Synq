package org.sonora.app.ui.library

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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.LibraryShape
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraRow
import org.sonora.app.ui.downloads.DownloadActions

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
    onCreateSmartPlaylist: (() -> Unit)? = null,
    onEditSmartRules: ((Playlist) -> Unit)? = null,
    onOpenHistory: () -> Unit = {},
    onOpenPins: () -> Unit = {},
    onOpenStations: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onUnsavedTrack: (Track) -> Unit = {},
    onUnsavedAlbum: (Album) -> Unit = {},
    onUnsavedArtist: (Artist) -> Unit = {},
    onRenamePlaylist: (Playlist) -> Unit = {},
    onDeletePlaylist: (Playlist) -> Unit = {},
    onChangePlaylistCover: ((Playlist) -> Unit)? = null,
    onResetPlaylistCover: ((Playlist) -> Unit)? = null,
    onUnsavedPlaylist: (Playlist) -> Unit = {},
    onShowSongDetails: (Track) -> Unit = {},
    onStartRadio: ((Track) -> Unit)? = null,
    downloads: DownloadActions? = null,
    onOpenFolder: (String) -> Unit = {},
    onMoveToFolder: ((String, String) -> Unit)? = null,
    onCreateFolder: (() -> Unit)? = null,
    pinnedAlbumIds: Set<String> = emptySet(),
    pinnedArtistIds: Set<String> = emptySet(),
    pinnedPlaylistIds: Set<String> = emptySet(),
    pinnedSongIds: Set<String> = emptySet(),
    onTogglePin: ((Pin, Boolean) -> Unit)? = null,
) {
    val showGuest = session == null || (
        !session.authenticated &&
            session.shape == LibraryShape.SAVED &&
            !state.loading &&
            state.error == null &&
            (state.library == null || state.library.isEmpty)
        )
    if (showGuest) {
        GuestLibrary(
            onBrowseHome = onBrowseHome,
            onBrowseSearch = onBrowseSearch,
            onOpenHistory = onOpenHistory,
            onOpenPins = onOpenPins,
            onOpenStations = onOpenStations,
            onOpenDownloads = onOpenDownloads,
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
            onCreateSmartPlaylist = onCreateSmartPlaylist,
            onEditSmartRules = onEditSmartRules,
            onOpenHistory = onOpenHistory,
            onOpenPins = onOpenPins,
            onOpenStations = onOpenStations,
            onOpenDownloads = onOpenDownloads,
            onUnsavedTrack = onUnsavedTrack,
            onUnsavedAlbum = onUnsavedAlbum,
            onUnsavedArtist = onUnsavedArtist,
            onRenamePlaylist = onRenamePlaylist,
            onDeletePlaylist = onDeletePlaylist,
            onChangePlaylistCover = onChangePlaylistCover,
            onResetPlaylistCover = onResetPlaylistCover,
            onUnsavedPlaylist = onUnsavedPlaylist,
            onShowSongDetails = onShowSongDetails,
            onStartRadio = onStartRadio,
            downloads = downloads,
            onOpenFolder = onOpenFolder,
            onMoveToFolder = onMoveToFolder,
            onCreateFolder = onCreateFolder,
            pinnedAlbumIds = pinnedAlbumIds,
            pinnedArtistIds = pinnedArtistIds,
            pinnedPlaylistIds = pinnedPlaylistIds,
            pinnedSongIds = pinnedSongIds,
            onTogglePin = onTogglePin,
            modifier = modifier,
        )
    }
}

@Composable
private fun GuestLibrary(
    onBrowseHome: () -> Unit,
    onBrowseSearch: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPins: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenDownloads: () -> Unit,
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
            IconButton(onClick = onOpenPins) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = stringResource(R.string.pins_title),
                )
            }
            IconButton(onClick = onOpenStations) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = stringResource(R.string.stations_title),
                )
            }
            IconButton(onClick = onOpenDownloads) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.downloads_title),
                )
            }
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
    onCreateSmartPlaylist: (() -> Unit)? = null,
    onEditSmartRules: ((Playlist) -> Unit)? = null,
    onOpenHistory: () -> Unit,
    onOpenPins: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenDownloads: () -> Unit,
    onUnsavedTrack: (Track) -> Unit,
    onUnsavedAlbum: (Album) -> Unit,
    onUnsavedArtist: (Artist) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onChangePlaylistCover: ((Playlist) -> Unit)?,
    onResetPlaylistCover: ((Playlist) -> Unit)?,
    onUnsavedPlaylist: (Playlist) -> Unit,
    onShowSongDetails: (Track) -> Unit,
    onStartRadio: ((Track) -> Unit)?,
    downloads: DownloadActions?,
    onOpenFolder: (String) -> Unit = {},
    onMoveToFolder: ((String, String) -> Unit)? = null,
    onCreateFolder: (() -> Unit)? = null,
    pinnedAlbumIds: Set<String> = emptySet(),
    pinnedArtistIds: Set<String> = emptySet(),
    pinnedPlaylistIds: Set<String> = emptySet(),
    pinnedSongIds: Set<String> = emptySet(),
    onTogglePin: ((Pin, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val library = state.library
    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(LibraryFilter.DEFAULT) }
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
            IconButton(onClick = onOpenPins) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = stringResource(R.string.pins_title),
                )
            }
            IconButton(onClick = onOpenStations) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = stringResource(R.string.stations_title),
                )
            }
            IconButton(onClick = onOpenDownloads) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.downloads_title),
                )
            }
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.history_title),
                )
            }
            if (onCreateFolder != null) {
                FilledTonalButton(onClick = onCreateFolder) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                    )
                    Text(
                        text = stringResource(R.string.folder_new),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (onCreateSmartPlaylist != null) {
                FilledTonalButton(onClick = onCreateSmartPlaylist) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                    )
                    Text(
                        text = stringResource(R.string.smart_rules_create_title),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            FilledTonalButton(onClick = onCreatePlaylist) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Text(
                    text = stringResource(R.string.library_new_playlist),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (!session.authenticated) {
            GuestNotice(modifier = Modifier.padding(horizontal = 16.dp))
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
        if (selectedTab != 3) {
            LibraryFilterRow(filter = filter, onFilter = { filter = it })
        }
        when (selectedTab) {
            0 -> TrackLibrary(
                tracks = libraryRows(
                    library?.tracks.orEmpty(),
                    filter,
                ) { it.local },
                onPlayTrack = onPlayTrack,
                onQueueTrack = onQueueTrack,
                onPlayNextTrack = onPlayNextTrack,
                onPlayLastTrack = onPlayLastTrack,
                onUnsavedTrack = onUnsavedTrack,
                onShowSongDetails = onShowSongDetails,
                onStartRadio = onStartRadio,
                downloads = downloads,
                pinnedIds = pinnedSongIds,
                onTogglePin = onTogglePin,
            )
            1 -> AlbumLibrary(
                albums = libraryRows(
                    library?.albums.orEmpty(),
                    filter,
                ) { it.local },
                onOpen = onOpenAlbum,
                onUnsavedAlbum = onUnsavedAlbum,
                pinnedIds = pinnedAlbumIds,
                onTogglePin = onTogglePin,
            )
            2 -> ArtistLibrary(
                artists = libraryRows(
                    library?.artists.orEmpty(),
                    filter,
                ) { it.local },
                onOpen = onOpenArtist,
                onUnsavedArtist = onUnsavedArtist,
                pinnedIds = pinnedArtistIds,
                onTogglePin = onTogglePin,
            )
            else -> PlaylistLibrary(
                playlists = library?.playlists.orEmpty(),
                folders = state.outline.filter { it.isFolder },
                onOpen = onOpenPlaylist,
                onOpenFolder = onOpenFolder,
                onRenamePlaylist = onRenamePlaylist,
                onDeletePlaylist = onDeletePlaylist,
                onChangePlaylistCover = onChangePlaylistCover,
                onResetPlaylistCover = onResetPlaylistCover,
                onUnsavedPlaylist = onUnsavedPlaylist,
                onMoveToFolder = onMoveToFolder,
                onEditSmartRules = onEditSmartRules,
                smartConverts = state.smartConverts,
                pinnedIds = pinnedPlaylistIds,
                onTogglePin = onTogglePin,
            )
        }
    }
}

/**
 * The notice that tells the listener what the guest session cannot do.
 *
 * The files the device holds are in the library beside the provider's own rows, so the
 * guest session still shows them while it says what it keeps for itself.
 */
@Composable
private fun GuestNotice(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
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
}

/**
 * The chips that narrow the library to the files of the device or to the streaming rows.
 *
 * The files the device holds sit beside the provider's own rows, so the listener chooses
 * which of the two they are looking at.
 */
@Composable
private fun LibraryFilterRow(
    filter: LibraryFilter,
    onFilter: (LibraryFilter) -> Unit,
) {
    val choices = listOf(
        LibraryFilter.ALL to R.string.library_filter_all,
        LibraryFilter.LOCAL to R.string.library_filter_local,
        LibraryFilter.STREAMING to R.string.library_filter_streaming,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { (choice, label) ->
            FilterChip(
                selected = filter == choice,
                onClick = { onFilter(choice) },
                label = { Text(stringResource(label)) },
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
    downloads: DownloadActions?,
    pinnedIds: Set<String>,
    onTogglePin: ((Pin, Boolean) -> Unit)?,
) {
    if (tracks.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = tracks,
            key = { index, track -> "${index}:${track.id ?: "${track.name}:${track.artistNames}"}" },
        ) { index, track ->
            TrackRow(
                track = track,
                onPlay = { onPlayTrack(track) },
                onQueue = { onQueueTrack(track) },
                onPlayNext = { onPlayNextTrack(track) },
                onPlayLast = { onPlayLastTrack(track) },
                saved = true,
                onToggleSaved = { onUnsavedTrack(track) },
                pinned = track.id in pinnedIds,
                onTogglePin = onTogglePin?.let { action ->
                    {
                        val id = track.id
                        if (id != null) {
                            action(
                                Pin(
                                    kind = Pin.KIND_SONG,
                                    id = id,
                                    name = track.name,
                                    subtitle = track.artistNames,
                                    cover = track.cover,
                                ),
                                id !in pinnedIds,
                            )
                        }
                    }
                },
                onShowDetails = { onShowSongDetails(track) },
                onStartRadio = onStartRadio?.let { action ->
                    { action(track) }
                },
                downloadState = downloads?.stateOf(track) ?: DownloadState.NONE,
                onDownload = downloads?.let { action ->
                    { action.onToggle(track) }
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
    pinnedIds: Set<String>,
    onTogglePin: ((Pin, Boolean) -> Unit)?,
) {
    if (albums.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = albums,
            key = { index, album -> "${index}:${album.id ?: album.name}" },
        ) { index, album ->
            CatalogRow(
                name = album.name,
                detail = album.artistNames,
                cover = album.cover,
                tag = "album:${album.id ?: album.name}",
                position = RowPosition(index, albums.size),
                onClick = { album.id?.let(onOpen) },
                actions = if (album.local) {
                    // A release of the listener's own files is not in the provider's library,
                    // so the provider cannot take it back out of it.
                    null
                } else {
                    { dismiss ->
                        if (onTogglePin != null && album.id != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (album.id in pinnedIds) {
                                                R.string.common_unpin
                                            } else {
                                                R.string.common_pin
                                            },
                                        ),
                                    )
                                },
                                onClick = {
                                    dismiss()
                                    onTogglePin(
                                        Pin(
                                            kind = Pin.KIND_ALBUM,
                                            id = album.id,
                                            name = album.name,
                                            subtitle = album.artistNames,
                                            cover = album.cover,
                                        ),
                                        album.id !in pinnedIds,
                                    )
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_remove_saved)) },
                            onClick = {
                                dismiss()
                                onUnsavedAlbum(album)
                            },
                        )
                    }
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
    pinnedIds: Set<String>,
    onTogglePin: ((Pin, Boolean) -> Unit)?,
) {
    if (artists.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = artists,
            key = { index, artist -> "${index}:${artist.id ?: artist.name}" },
        ) { index, artist ->
            CatalogRow(
                name = artist.name,
                detail = "",
                cover = artist.artworkUrl,
                tag = "artist:${artist.id ?: artist.name}",
                position = RowPosition(index, artists.size),
                onClick = { artist.id?.let(onOpen) },
                actions = if (artist.local) {
                    // An artist of the listener's own files is not in the provider's library,
                    // so the provider cannot take them back out of it.
                    null
                } else {
                    { dismiss ->
                        if (onTogglePin != null && artist.id != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (artist.id in pinnedIds) {
                                                R.string.common_unpin
                                            } else {
                                                R.string.common_pin
                                            },
                                        ),
                                    )
                                },
                                onClick = {
                                    dismiss()
                                    onTogglePin(
                                        Pin(
                                            kind = Pin.KIND_ARTIST,
                                            id = artist.id,
                                            name = artist.name,
                                            cover = artist.artworkUrl,
                                        ),
                                        artist.id !in pinnedIds,
                                    )
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_remove_saved)) },
                            onClick = {
                                dismiss()
                                onUnsavedArtist(artist)
                            },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun PlaylistLibrary(
    playlists: List<Playlist>,
    folders: List<OutlineEntry>,
    onOpen: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onChangePlaylistCover: ((Playlist) -> Unit)?,
    onResetPlaylistCover: ((Playlist) -> Unit)?,
    onUnsavedPlaylist: (Playlist) -> Unit,
    onMoveToFolder: ((String, String) -> Unit)? = null,
    onEditSmartRules: ((Playlist) -> Unit)? = null,
    smartConverts: Boolean = false,
    pinnedIds: Set<String> = emptySet(),
    onTogglePin: ((Pin, Boolean) -> Unit)? = null,
) {
    if (playlists.isEmpty() && folders.isEmpty()) {
        EmptyState(message = stringResource(R.string.library_empty_tab))
        return
    }
    val rows = playlists.size + folders.size
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(
            items = playlists,
            key = { index, playlist -> "${index}:${playlist.id ?: playlist.name}" },
        ) { index, playlist ->
            CatalogRow(
                name = playlist.name,
                detail = playlist.owner,
                cover = playlist.artworkUrl,
                tag = "playlist:${playlist.id ?: playlist.name}",
                position = RowPosition(index, rows),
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
                        if (onChangePlaylistCover != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.playlist_change_cover)) },
                                onClick = {
                                    dismiss()
                                    onChangePlaylistCover(playlist)
                                },
                            )
                        }
                        if (onResetPlaylistCover != null && playlist.cover != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.playlist_remove_cover)) },
                                onClick = {
                                    dismiss()
                                    onResetPlaylistCover(playlist)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_delete)) },
                            onClick = {
                                dismiss()
                                onDeletePlaylist(playlist)
                            },
                        )
                        if (
                            onEditSmartRules != null &&
                            playlist.owned &&
                            (smartConverts || playlist.readOnly)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.smart_rules_edit_title)) },
                                onClick = {
                                    dismiss()
                                    onEditSmartRules(playlist)
                                },
                            )
                        }
                    }
                    if (onMoveToFolder != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.folder_move_to)) },
                            onClick = {
                                dismiss()
                                playlist.id?.let { id -> onMoveToFolder("playlist", id) }
                            },
                        )
                    }
                    if (onTogglePin != null && playlist.id != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (playlist.id in pinnedIds) {
                                            R.string.common_unpin
                                        } else {
                                            R.string.common_pin
                                        },
                                    ),
                                )
                            },
                            onClick = {
                                dismiss()
                                onTogglePin(
                                    Pin(
                                        kind = Pin.KIND_PLAYLIST,
                                        id = playlist.id,
                                        name = playlist.name,
                                        subtitle = playlist.owner,
                                        cover = playlist.artworkUrl,
                                    ),
                                    playlist.id !in pinnedIds,
                                )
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
        itemsIndexed(
            items = folders,
            key = { index, folder -> "${index}:${folder.id}" },
        ) { index, folder ->
            CatalogRow(
                name = folder.name,
                detail = folderDetail(folder),
                cover = null,
                tag = "folder:${folder.id}",
                position = RowPosition(playlists.size + index, rows),
                onClick = { onOpenFolder(folder.id) },
                actions = if (onMoveToFolder != null) {
                    { dismiss ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.folder_move_to)) },
                            onClick = {
                                dismiss()
                                onMoveToFolder("folder", folder.id)
                            },
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}
