package org.sonora.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.MusicGenre
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.SearchHit
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.asSearchHit
import org.sonora.app.ui.browse.InlineCategoryGrid
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.GridSkeleton
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.ShelfTitle
import org.sonora.app.ui.components.TrackListSkeleton
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.components.sonoraRow
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.rememberCoverPalette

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
    browseCategories: List<MusicGenre> = emptyList(),
    browseLoading: Boolean = false,
    onOpenCategory: ((String) -> Unit)? = null,
    currentTrackId: String? = null,
    playing: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val colors = Resonance.colors
    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.search_title),
            style = MaterialTheme.typography.displaySmall,
            color = colors.ink,
            modifier = Modifier
                .padding(
                    start = ResonanceSpacing.gutter,
                    end = ResonanceSpacing.gutter,
                    top = ResonanceSpacing.lg,
                    bottom = 10.dp,
                )
                .sonoraHeading(),
        )
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.gutter, vertical = 4.dp),
            singleLine = true,
            shape = RoundedCornerShape(ResonanceRadii.pill),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    color = colors.inkMuted,
                )
            },
            colors = sonoraInputColors(),
            leadingIcon = {
                Icon(
                    painter = ResonanceIcons.search,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = ResonanceIcons.close,
                            contentDescription = stringResource(R.string.search_clear),
                            modifier = Modifier.size(18.dp),
                        )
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

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f)) {
            when {
                state.loading && state.results == null -> TrackListSkeleton(count = 7)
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
                    currentTrackId = currentTrackId,
                    playing = playing,
                )
                state.query.isNotBlank() -> SearchHitList(
                    title = stringResource(R.string.search_suggestions),
                    hits = state.suggestions,
                    empty = stringResource(R.string.search_no_suggestions),
                    onOpenHit = onOpenHit,
                    onForgetHit = null,
                    onRememberHit = onRememberHit,
                    onPlayTrack = onPlayTrack,
                    onQueueTrack = onQueueTrack,
                    onPlayNextTrack = onPlayNextTrack,
                    onPlayLastTrack = onPlayLastTrack,
                    savedTrackIds = savedTrackIds,
                    pinnedTrackIds = pinnedTrackIds,
                    onToggleTrackSaved = onToggleTrackSaved,
                    onToggleTrackPin = onToggleTrackPin,
                    onAddTrackToPlaylist = onAddTrackToPlaylist,
                    onShowSongDetails = onShowSongDetails,
                    onStartRadio = onStartRadio,
                    downloads = downloads,
                    currentTrackId = currentTrackId,
                    playing = playing,
                )
                else -> IdleSearchContent(
                    history = state.history,
                    categories = browseCategories,
                    categoriesLoading = browseLoading,
                    onOpenHit = onOpenHit,
                    onForgetHit = onForgetHit,
                    onOpenBrowse = onOpenBrowse,
                    onOpenCategory = onOpenCategory,
                )
            }
        }
    }
}

/** Idle Search view combining recent searches with the inline Moods & Genres discovery grid. */
@Composable
private fun IdleSearchContent(
    history: List<SearchHit>,
    categories: List<MusicGenre>,
    categoriesLoading: Boolean,
    onOpenHit: (SearchHit) -> Unit,
    onForgetHit: ((SearchHit) -> Unit)?,
    onOpenBrowse: (() -> Unit)?,
    onOpenCategory: ((String) -> Unit)?,
) {
    if (history.isEmpty() && categories.isEmpty() && !categoriesLoading) {
        EmptyState(
            message = stringResource(R.string.search_empty),
            icon = ResonanceIcons.search,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (history.isNotEmpty()) {
            item(key = "recent-header") {
                ResonanceEyebrow(
                    text = stringResource(R.string.search_recent),
                    modifier = Modifier.padding(horizontal = ResonanceSpacing.gutter),
                )
            }
            itemsIndexed(
                items = history.take(5),
                key = { index, hit -> "recent:${index}:${hit.key}" },
            ) { index, hit ->
                SearchHitRow(
                    hit = hit,
                    position = RowPosition(index, history.size.coerceAtMost(5)),
                    onClick = { onOpenHit(hit) },
                    onForget = onForgetHit?.let { action -> { action(hit) } },
                )
            }
        }
        if (categories.isNotEmpty() && onOpenCategory != null) {
            item(key = "browse-header") {
                ShelfTitle(
                    title = stringResource(R.string.browse_title),
                    onClick = onOpenBrowse,
                )
            }
            item(key = "browse-grid") {
                InlineCategoryGrid(
                    categories = categories.take(16),
                    onOpenCategory = onOpenCategory,
                )
            }
        } else if (categoriesLoading) {
            item(key = "browse-skeleton") {
                GridSkeleton()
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
    currentTrackId: String?,
    playing: Boolean,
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
            val bestTrack = best.track?.takeIf { best.kind == "song" }
            item(key = "best") {
                BestMatchCard(
                    hit = best,
                    onOpen = { onOpenHit(best) },
                    // The card's button plays the song, which files the hit the same way
                    // opening it does.
                    onPlay = best.track?.let { { onOpenHit(best) } },
                    actions = bestTrack?.let { track ->
                        { dismiss ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_queue)) },
                                onClick = {
                                    dismiss()
                                    onQueueTrack(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_play_next)) },
                                onClick = {
                                    dismiss()
                                    onPlayNextTrack(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_play_last)) },
                                onClick = {
                                    dismiss()
                                    onPlayLastTrack(track)
                                },
                            )
                            if (downloads != null && !track.local) {
                                val label = when (downloads.stateOf(track)) {
                                    DownloadState.NONE -> R.string.common_download
                                    DownloadState.RUNNING -> R.string.downloads_cancel
                                    DownloadState.DONE -> R.string.common_remove_download
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(label)) },
                                    enabled = track.playable && track.id != null,
                                    onClick = {
                                        dismiss()
                                        downloads.onToggle(track)
                                    },
                                )
                            }
                            if (onAddTrackToPlaylist != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_add_to_playlist)) },
                                    onClick = {
                                        dismiss()
                                        onAddTrackToPlaylist(track)
                                    },
                                )
                            }
                            if (onStartRadio != null && !track.local) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_start_radio)) },
                                    enabled = track.playable && track.id != null,
                                    onClick = {
                                        dismiss()
                                        onStartRadio(track)
                                    },
                                )
                            }
                            if (onShowSongDetails != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_song_details)) },
                                    onClick = {
                                        dismiss()
                                        onShowSongDetails(track)
                                    },
                                )
                            }
                        }
                    },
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
                val isCurrent = track.id != null && track.id == currentTrackId
                TrackRow(
                    track = track,
                    isCurrent = isCurrent,
                    playing = playing && isCurrent,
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
                    downloadProgress = downloads?.progressOf(track),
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
    actions: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
) {
    val colors = Resonance.colors
    val ambient = rememberCoverPalette(hit.artwork)
    val base = colors.surface
    val shape = RoundedCornerShape(ResonanceRadii.group)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.gutter, vertical = 10.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(lerp(base, ambient.primary, if (colors.isDark) 0.48f else 0.16f), base),
                ),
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
                shape = RoundedCornerShape(ResonanceRadii.md),
                modifier = Modifier.size(72.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ResonanceEyebrow(
                    text = stringResource(R.string.search_best_match),
                    color = colors.accent,
                )
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!hit.detail.isNullOrBlank()) {
                    Text(
                        text = hit.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onPlay != null) {
                FilledIconButton(
                    onClick = onPlay,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = ResonanceIcons.play,
                        contentDescription = stringResource(R.string.common_play),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (actions != null) {
                MoreActionsMenu(
                    contentDescription = stringResource(R.string.common_track_options, hit.title),
                    actions = actions,
                )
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
    onRememberHit: (SearchHit) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    savedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onToggleTrackPin: ((Track) -> Unit)?,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onShowSongDetails: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
    downloads: DownloadActions?,
    currentTrackId: String?,
    playing: Boolean,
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
            val track = hit.track?.takeIf { hit.kind == "song" }
            if (track != null) {
                val isCurrent = track.id != null && track.id == currentTrackId
                TrackRow(
                    track = track,
                    isCurrent = isCurrent,
                    playing = playing && isCurrent,
                    onPlay = {
                        onRememberHit(hit)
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
                    downloadProgress = downloads?.progressOf(track),
                    onDownload = downloads?.let { action ->
                        { action.onToggle(track) }
                    },
                    position = RowPosition(index, hits.size),
                )
            } else {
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
            IconButton(
                onClick = onForget,
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.close,
                    contentDescription = stringResource(R.string.search_forget),
                    tint = Resonance.colors.inkMuted,
                    modifier = Modifier.size(18.dp),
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
        fallbackIcon = ResonanceIcons.disc,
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
        fallbackIcon = ResonanceIcons.user,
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
        fallbackIcon = ResonanceIcons.queue,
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
    fallbackIcon: Painter,
    tag: String,
    position: RowPosition,
    onClick: () -> Unit,
    artworkShape: Shape = RoundedCornerShape(ResonanceRadii.sm),
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .sonoraRow(position, tag)
            .padding(horizontal = ResonanceSpacing.gutter, vertical = 8.dp),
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
                    .background(colors.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = fallbackIcon,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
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
