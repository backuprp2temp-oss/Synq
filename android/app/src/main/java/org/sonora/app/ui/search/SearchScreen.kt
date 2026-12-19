package org.sonora.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.SearchHit
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asSearchHit
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraRow
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.theme.rememberCoverTint

/**
 * Searches the selected provider: quick suggestions while a query is typed, the whole answer
 * once it is submitted, and the history of the hits the listener chose.
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onRememberHit: (SearchHit) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    savedTrackIds: Set<String> = emptySet(),
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onToggleTrackPin: ((Track) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    downloads: DownloadActions? = null,
    onForgetHit: ((SearchHit) -> Unit)? = null,
    onOpenBrowse: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.search_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
                .sonoraHeading(),
        )
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedLeadingIconColor = MaterialTheme.colorScheme.onSurface,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                Row {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = {
                            focusManager.clearFocus()
                            onSubmit()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search_submit),
                            )
                        }
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.search_clear),
                            )
                        }
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    onSubmit()
                },
            ),
        )

        // The provider's own categories are browsed from here, the way the desktop's search
        // screen offers them.
        if (state.query.isBlank() && onOpenBrowse != null) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        width = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                    )
                    .clickable(onClick = onOpenBrowse)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.browse_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                state.loading && state.results == null -> LoadingState()
                state.error != null && state.results == null -> ErrorState(
                    message = state.error,
                    onRetry = onSubmit,
                )
                state.searched && state.results != null -> SearchResultsContent(
                    state = state,
                    onOpenHit = onOpenHit,
                    onRememberHit = onRememberHit,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                    savedTrackIds = savedTrackIds,
                    pinnedTrackIds = pinnedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                    onToggleTrackPin = onToggleTrackPin,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    onShowSongDetails = onShowSongDetails,
                    onStartRadio = onStartRadio,
                    downloads = downloads,
                )
                state.query.isNotBlank() -> SearchHitList(
                    title = stringResource(R.string.search_suggestions),
                    hits = state.suggestions,
                    empty = stringResource(R.string.search_no_suggestions),
                    onOpenHit = onOpenHit,
                    onForgetHit = null,
                )
                else -> SearchHitList(
                    title = stringResource(R.string.search_recent),
                    hits = state.history,
                    empty = stringResource(R.string.search_no_history),
                    onOpenHit = onOpenHit,
                    onForgetHit = onForgetHit,
                )
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    state: SearchUiState,
    onOpenHit: (SearchHit) -> Unit,
    onRememberHit: (SearchHit) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    savedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onToggleTrackPin: ((Track) -> Unit)?,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onShowSongDetails: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
    downloads: DownloadActions?,
) {
    val results = state.results ?: return
    val best = results.best
    // The best match is shown above the results, so it is left out of the lists below it,
    // as the desktop page leaves it out of its columns.
    val bestId = best?.id
    val tracks = results.tracks.filter { bestId == null || it.id != bestId }
    val albums = results.albums.filter { bestId == null || it.id != bestId }
    val artists = results.artists.filter { bestId == null || it.id != bestId }
    val playlists = results.playlists.filter { bestId == null || it.id != bestId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        if (best != null) {
            item(key = "best") {
                BestMatchCard(
                    hit = best,
                    onOpen = { onOpenHit(best) },
                    // The card's button plays the song, which files the hit the same way
                    // opening it does.
                    onPlay = best.track?.let { { onOpenHit(best) } },
                )
            }
        }
        if (tracks.isNotEmpty()) {
            item(key = "tracks-title") {
                ResultTitle(stringResource(R.string.detail_tracks))
            }
            itemsIndexed(
                items = tracks,
                key = { index, track ->
                "track:${index}:${track.id ?: "${track.name}:${track.artistNames}"}"
            },
            ) { index, track ->
                TrackRow(
                    track = track,
                    onPlay = {
                        onRememberHit(track.asSearchHit())
                        onPlayTrack(track)
                    },
                    onQueue = { onQueueTrack(track) },
                    onPlayNext = { onPlayNextTrack(track) },
                    onPlayLast = { onPlayLastTrack(track) },
                    saved = track.id in savedTrackIds,
                    onToggleSaved = onToggleTrackSaved?.let { action ->
                        { action(track) }
                    },
                    pinned = track.id in pinnedTrackIds,
                    onTogglePin = onToggleTrackPin?.let { action ->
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
                    downloadState = downloads?.stateOf(track) ?: DownloadState.NONE,
                    onDownload = downloads?.let { action ->
                        { action.onToggle(track) }
                    },
                    position = RowPosition(index, tracks.size),
                )
            }
        }
        if (albums.isNotEmpty()) {
            item(key = "albums-title") {
                ResultTitle(stringResource(R.string.detail_albums))
            }
            itemsIndexed(
                items = albums,
                key = { index, album -> "album:${index}:${album.id ?: album.name}" },
            ) { index, album ->
                AlbumResultRow(
                    album = album,
                    position = RowPosition(index, albums.size),
                    onClick = {
                        onRememberHit(album.asSearchHit())
                        album.id?.let(onOpenAlbum)
                    },
                )
            }
        }
        if (artists.isNotEmpty()) {
            item(key = "artists-title") {
                ResultTitle(stringResource(R.string.detail_artist))
            }
            itemsIndexed(
                items = artists,
                key = { index, artist -> "artist:${index}:${artist.id ?: artist.name}" },
            ) { index, artist ->
                ArtistResultRow(
                    artist = artist,
                    position = RowPosition(index, artists.size),
                    onClick = {
                        onRememberHit(artist.asSearchHit())
                        artist.id?.let(onOpenArtist)
                    },
                )
            }
        }
        if (playlists.isNotEmpty()) {
            item(key = "playlists-title") {
                ResultTitle(stringResource(R.string.detail_playlist))
            }
            itemsIndexed(
                items = playlists,
                key = { index, playlist -> "playlist:${index}:${playlist.id ?: playlist.name}" },
            ) { index, playlist ->
                PlaylistResultRow(
                    playlist = playlist,
                    position = RowPosition(index, playlists.size),
                    onClick = {
                        onRememberHit(playlist.asSearchHit())
                        playlist.id?.let(onOpenPlaylist)
                    },
                )
            }
        }
    }
}

/** The hit that fits the query best, shown above the results. */
@Composable
private fun BestMatchCard(
    hit: SearchHit,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)?,
) {
    val ambientTint = rememberCoverTint(hit.artwork)
    val base = MaterialTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(lerp(base, ambientTint, 0.35f), base),
                ),
            )
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
                shape = shape,
            )
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Artwork(
                url = hit.artwork,
                contentDescription = null,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(72.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_best_match),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!hit.detail.isNullOrBlank()) {
                    Text(
                        text = hit.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onPlay != null) {
                FilledIconButton(
                    onClick = onPlay,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.common_play),
                    )
                }
            }
        }
    }
}

/** The hits of a search: the suggestions under the field, or the hits of earlier searches. */
@Composable
private fun SearchHitList(
    title: String,
    hits: List<SearchHit>,
    empty: String,
    onOpenHit: (SearchHit) -> Unit,
    onForgetHit: ((SearchHit) -> Unit)?,
) {
    if (hits.isEmpty()) {
        EmptyState(message = empty)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        item(key = "title") {
            ResultTitle(title)
        }
        itemsIndexed(
            items = hits,
            key = { index, hit -> "hit:${index}:${hit.key}" },
        ) { index, hit ->
            SearchHitRow(
                hit = hit,
                position = RowPosition(index, hits.size),
                onClick = { onOpenHit(hit) },
                onForget = onForgetHit?.let { action ->
                    { action(hit) }
                },
            )
        }
    }
}

/** One search hit, with the action that drops it from the search history. */
@Composable
private fun SearchHitRow(
    hit: SearchHit,
    position: RowPosition,
    onClick: () -> Unit,
    onForget: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .sonoraRow(position, "hit:${hit.key}")
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = hit.artwork,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hit.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!hit.detail.isNullOrBlank()) {
                Text(
                    text = hit.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onForget != null) {
            IconButton(onClick = onForget) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.search_forget),
                )
            }
        }
    }
}

@Composable
private fun ResultTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .sonoraHeading(),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun AlbumResultRow(
    album: Album,
    position: RowPosition,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = album.coverLarge ?: album.cover,
        title = album.name,
        subtitle = album.artistNames,
        fallbackIcon = Icons.Rounded.Album,
        tag = "album:${album.id ?: album.name}",
        position = position,
        onClick = onClick,
    )
}

@Composable
private fun ArtistResultRow(
    artist: Artist,
    position: RowPosition,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = artist.artworkUrl,
        title = artist.name,
        subtitle = "",
        fallbackIcon = Icons.Rounded.Person,
        tag = "artist:${artist.id ?: artist.name}",
        position = position,
        onClick = onClick,
        artworkShape = CircleShape,
    )
}

@Composable
private fun PlaylistResultRow(
    playlist: Playlist,
    position: RowPosition,
    onClick: () -> Unit,
) {
    ResultRow(
        artwork = playlist.artworkUrl,
        title = playlist.name,
        subtitle = playlist.owner,
        fallbackIcon = Icons.Rounded.LibraryMusic,
        tag = "playlist:${playlist.id ?: playlist.name}",
        position = position,
        onClick = onClick,
    )
}

@Composable
private fun ResultRow(
    artwork: String?,
    title: String,
    subtitle: String,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    position: RowPosition,
    onClick: () -> Unit,
    artworkShape: Shape = RoundedCornerShape(10.dp),
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .sonoraRow(position, tag)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (artwork != null) {
            Artwork(
                url = artwork,
                contentDescription = null,
                shape = artworkShape,
                modifier = Modifier.size(48.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(artworkShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
