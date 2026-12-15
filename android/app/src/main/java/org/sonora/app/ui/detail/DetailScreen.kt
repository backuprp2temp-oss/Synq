package org.sonora.app.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.navigation.DetailKind

/** One native detail page for an album, artist, or playlist. */
@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
    savedAlbum: Boolean = false,
    savedArtist: Boolean = false,
    savedPlaylist: Boolean = false,
    savedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onToggleAlbumSaved: ((Album) -> Unit)? = null,
    onToggleArtistSaved: ((Artist) -> Unit)? = null,
    onRenamePlaylist: ((Playlist) -> Unit)? = null,
    onDeletePlaylist: ((Playlist) -> Unit)? = null,
    onTogglePlaylistVisibility: ((Playlist) -> Unit)? = null,
    onSavePlaylist: ((Playlist) -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(
            kind = state.kind,
            onBack = onBack,
            actions = {
                when (state.kind) {
                    DetailKind.Album -> state.album?.album?.let { album ->
                        if (onToggleAlbumSaved != null) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    album.name,
                                ),
                            ) { dismiss ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (savedAlbum) {
                                                    R.string.common_remove_saved
                                                } else {
                                                    R.string.common_save
                                                },
                                            ),
                                        )
                                    },
                                    onClick = {
                                        dismiss()
                                        onToggleAlbumSaved(album)
                                    },
                                )
                            }
                        }
                    }
                    DetailKind.Artist -> state.artist?.let { detail ->
                        val artist = detail.artist
                        if (onToggleArtistSaved != null) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    artist.name,
                                ),
                            ) { dismiss ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (savedArtist) {
                                                    R.string.common_remove_saved
                                                } else {
                                                    R.string.common_save
                                                },
                                            ),
                                        )
                                    },
                                    onClick = {
                                        dismiss()
                                        onToggleArtistSaved(artist)
                                    },
                                )
                            }
                        }
                    }
                    DetailKind.Playlist -> state.playlist?.playlist?.let { playlist ->
                        if (
                            onRenamePlaylist != null ||
                            onDeletePlaylist != null ||
                            onTogglePlaylistVisibility != null ||
                            onSavePlaylist != null
                        ) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    playlist.name,
                                ),
                            ) { dismiss ->
                                if (playlist.owned && onRenamePlaylist != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.playlist_rename)) },
                                        onClick = {
                                            dismiss()
                                            onRenamePlaylist(playlist)
                                        },
                                    )
                                }
                                if (playlist.owned && onTogglePlaylistVisibility != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (playlist.isPublic) {
                                                        R.string.playlist_make_private
                                                    } else {
                                                        R.string.playlist_make_public
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onTogglePlaylistVisibility(playlist)
                                        },
                                    )
                                }
                                if (playlist.owned && onDeletePlaylist != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.playlist_delete)) },
                                        onClick = {
                                            dismiss()
                                            onDeletePlaylist(playlist)
                                        },
                                    )
                                }
                                if (!playlist.owned && onSavePlaylist != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (savedPlaylist) {
                                                        R.string.common_remove_saved
                                                    } else {
                                                        R.string.common_save
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onSavePlaylist(playlist)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    null -> Unit
                }
            },
        )
        HorizontalDivider()
        when {
            state.loading -> LoadingState()
            state.error != null -> ErrorState(message = state.error, onRetry = onRetry)
            else -> DetailContent(
                state = state,
                onPlayTrack = onPlayTrack,
                onQueueTrack = onQueueTrack,
                onPlayNextTrack = onPlayNextTrack,
                onPlayLastTrack = onPlayLastTrack,
                onOpenAlbum = onOpenAlbum,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                savedTrackIds = savedTrackIds,
                onToggleTrackSaved = onToggleTrackSaved,
                onMoveTrack = onMoveTrack,
            )
        }
    }
}

@Composable
private fun DetailTopBar(
    kind: DetailKind?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
            )
        }
        Text(
            text = when (kind) {
                DetailKind.Album -> stringResource(R.string.detail_album)
                DetailKind.Artist -> stringResource(R.string.detail_artist)
                DetailKind.Playlist -> stringResource(R.string.detail_playlist)
                null -> stringResource(R.string.app_name)
            },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
private fun DetailContent(
    state: DetailUiState,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)?,
    savedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onMoveTrack: ((Int, Int) -> Unit)?,
) {
    when (state.kind) {
        DetailKind.Album -> state.album?.let { album ->
            DetailBody {
                DetailHeader(
                    title = album.album.name.ifBlank {
                        stringResource(R.string.detail_unknown_title)
                    },
                    subtitle = album.album.artistNames,
                    artwork = album.album.coverLarge ?: album.album.cover,
                )
                TrackList(
                    title = stringResource(R.string.detail_tracks),
                    tracks = album.tracks,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    savedTrackIds = savedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                )
            }
        }
        DetailKind.Artist -> state.artist?.let { artist ->
            DetailBody {
                DetailHeader(
                    title = artist.name.ifBlank {
                        stringResource(R.string.detail_unknown_title)
                    },
                    subtitle = null,
                    artwork = artist.coverLarge ?: artist.banner,
                )
                if (!artist.biography.isNullOrBlank()) {
                    Text(
                        text = artist.biography,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (artist.albums.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.detail_albums),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = artist.albums,
                            key = { album -> album.id ?: album.name },
                        ) { album ->
                            AlbumCard(album = album, onClick = { album.id?.let(onOpenAlbum) })
                        }
                    }
                }
                TrackList(
                    title = stringResource(R.string.detail_top_tracks),
                    tracks = artist.topTracks,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    savedTrackIds = savedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                )
            }
        }
        DetailKind.Playlist -> state.playlist?.let { playlist ->
            DetailBody {
                DetailHeader(
                    title = playlist.playlist.name.ifBlank {
                        stringResource(R.string.detail_unknown_title)
                    },
                    subtitle = playlist.playlist.owner,
                    artwork = playlist.playlist.artworkUrl,
                )
                TrackList(
                    title = stringResource(R.string.detail_tracks),
                    tracks = playlist.tracks,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                    playlistId = playlist.playlist.id,
                    savedTrackIds = savedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                    onMoveTrack = onMoveTrack,
                )
            }
        }
        null -> EmptyState(message = stringResource(R.string.detail_empty))
    }
}

@Composable
private fun DetailBody(content: @Composable () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        item { content() }
    }
}

@Composable
private fun DetailHeader(
    title: String,
    subtitle: String?,
    artwork: String?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Artwork(
            url = artwork,
            contentDescription = stringResource(R.string.common_artist_artwork, title),
            modifier = Modifier
                .size(144.dp)
                .aspectRatio(1f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TrackList(
    title: String,
    tracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)? = null,
    playlistId: String? = null,
    savedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
) {
    Column {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        if (tracks.isEmpty()) {
            EmptyState(message = stringResource(R.string.detail_empty))
        } else {
            tracks.forEachIndexed { index, track ->
                TrackRow(
                    track = track,
                    onPlay = { onPlayTrack(track) },
                    onQueue = { onQueueTrack(track) },
                    onPlayNext = { onPlayNextTrack(track) },
                    onPlayLast = { onPlayLastTrack(track) },
                    onAddToPlaylist = if (onAddTrackToPlaylist != null) {
                        { onAddTrackToPlaylist(track) }
                    } else {
                        null
                    },
                    onRemoveFromPlaylist = if (playlistId != null) {
                        { onRemoveTrackFromPlaylist?.invoke(playlistId, track) }
                    } else {
                        null
                    },
                    saved = track.id in savedTrackIds,
                    onToggleSaved = if (onToggleTrackSaved != null) {
                        { onToggleTrackSaved(track) }
                    } else {
                        null
                    },
                    onMoveUp = if (onMoveTrack != null && index > 0) {
                        { onMoveTrack(index, index - 1) }
                    } else {
                        null
                    },
                    onMoveDown = if (onMoveTrack != null && index < tracks.lastIndex) {
                        { onMoveTrack(index, index + 1) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(width = 160.dp, height = 196.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = MaterialTheme.shapes.medium,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Artwork(
                    url = album.coverLarge ?: album.cover,
                    contentDescription = stringResource(R.string.common_artist_artwork, album.name),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = album.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artistNames,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
