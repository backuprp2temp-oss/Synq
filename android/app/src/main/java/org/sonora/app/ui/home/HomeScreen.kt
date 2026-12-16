package org.sonora.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading

/** The guest YouTube Music home feed. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onRetry: () -> Unit,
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
    when {
        state.loading && state.feed == null -> LoadingState(modifier)
        state.error != null && state.feed == null -> ErrorState(
            message = state.error,
            onRetry = onRetry,
            modifier = modifier,
        )
        else -> HomeFeedContent(
            feed = state.feed ?: HomeFeed(),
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
            modifier = modifier,
        )
    }
}

@Composable
private fun HomeFeedContent(
    feed: HomeFeed,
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
    modifier: Modifier = Modifier,
) {
    val hasContent = feed.quickPicks.isNotEmpty() ||
        feed.listenAgain.isNotEmpty() ||
        feed.sections.any { it.items.isNotEmpty() || it.tracks.isNotEmpty() }

    if (!hasContent) {
        EmptyState(
            message = stringResource(R.string.home_empty),
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.sonoraHeading(),
                )
                Text(
                    text = stringResource(R.string.home_guest_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.home_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (feed.quickPicks.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.home_quick_picks))
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = feed.quickPicks,
                        key = { track -> track.id ?: "${track.name}:${track.artistNames}" },
                    ) { track ->
                        TrackCard(track = track, onClick = { onPlayTrack(track) })
                    }
                }
            }
        }

        if (feed.listenAgain.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.home_listen_again))
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = feed.listenAgain,
                        key = { item -> "${item.kind}:${item.id ?: item.title}" },
                    ) { item ->
                        HomeItemCard(
                            item = item,
                            onClick = { openItem(item, onOpenAlbum, onOpenArtist, onOpenPlaylist) },
                        )
                    }
                }
            }
        }

        feed.sections.forEachIndexed { sectionIndex, section ->
            item(key = "section:$sectionIndex:${section.title}") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(section.title)
                    val tracks = section.tracks.distinctBy { it.id ?: it.name }
                    if (tracks.isNotEmpty()) {
                        tracks.forEachIndexed { index, track ->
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
                                position = RowPosition(index, tracks.size),
                            )
                        }
                    }
                    val items = section.items.distinctBy { "${it.kind}:${it.id ?: it.title}" }
                    if (items.isNotEmpty()) {
                        LazyRow(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = items,
                                key = { item -> "${item.kind}:${item.id ?: item.title}" },
                            ) { item ->
                                HomeItemCard(
                                    item = item,
                                    onClick = {
                                        item.track?.let(onPlayTrack)
                                            ?: openItem(item, onOpenAlbum, onOpenArtist, onOpenPlaylist)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .sonoraHeading(),
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun TrackCard(
    track: Track,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(width = 160.dp, height = 196.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(
            url = track.cover,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Text(
            text = track.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artistNames.ifBlank {
                stringResource(R.string.common_unknown_artist)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeItemCard(
    item: HomeItem,
    onClick: () -> Unit,
) {
    val icon = when (item.kind) {
        HomeItemKind.Track -> Icons.Rounded.MusicNote
        HomeItemKind.Album -> Icons.Rounded.Album
        HomeItemKind.Artist -> Icons.Rounded.Person
        HomeItemKind.Playlist -> Icons.Rounded.LibraryMusic
        HomeItemKind.Genre -> Icons.Rounded.MusicNote
    }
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
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (item.cover != null) {
                    Artwork(
                        url = item.cover,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun openItem(
    item: HomeItem,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val id = item.id ?: return
    when (item.kind) {
        HomeItemKind.Album -> onOpenAlbum(id)
        HomeItemKind.Artist -> onOpenArtist(id)
        HomeItemKind.Playlist -> onOpenPlaylist(id)
        HomeItemKind.Track,
        HomeItemKind.Genre -> Unit
    }
}
