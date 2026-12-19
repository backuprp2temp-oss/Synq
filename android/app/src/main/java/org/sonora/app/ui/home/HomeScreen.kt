package org.sonora.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.ShelfItemCard
import org.sonora.app.ui.components.ShelfTitle
import org.sonora.app.ui.components.ShelfTrackCard
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.downloads.DownloadActions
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
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onToggleTrackPin: ((Track) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    downloads: DownloadActions? = null,
    onOpenGenre: ((String) -> Unit)? = null,
    onOpenShelf: ((String) -> Unit)? = null,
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
            pinnedTrackIds = pinnedTrackIds,
            onToggleTrackSaved = onToggleTrackSaved,
            onToggleTrackPin = onToggleTrackPin,
            onAddTrackToPlaylist = onAddTrackToPlaylist,
            onShowSongDetails = onShowSongDetails,
            onStartRadio = onStartRadio,
            downloads = downloads,
            onOpenGenre = onOpenGenre,
            onOpenShelf = onOpenShelf,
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
    pinnedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onToggleTrackPin: ((Track) -> Unit)?,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onShowSongDetails: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
    downloads: DownloadActions?,
    onOpenGenre: ((String) -> Unit)?,
    onOpenShelf: ((String) -> Unit)?,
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
                    itemsIndexed(
                        items = feed.quickPicks,
                        key = { index, track ->
                            "${index}:${track.id ?: "${track.name}:${track.artistNames}"}"
                        },
                    ) { _, track ->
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
                    itemsIndexed(
                        items = feed.listenAgain,
                        key = { index, item -> "${index}:${item.kind}:${item.id ?: item.title}" },
                    ) { _, item ->
                        HomeItemCard(
                            item = item,
                            onClick = {
                                openItem(item, onOpenAlbum, onOpenArtist, onOpenPlaylist, onOpenGenre)
                            },
                        )
                    }
                }
            }
        }

        feed.sections.forEachIndexed { sectionIndex, section ->
            item(key = "section:$sectionIndex:${section.title}") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The heading of a shelf opens the page of the whole shelf when the provider
                    // has one, so the rest of it is a tap away.
                    val shelf = section.more?.takeIf { it.isShelf }?.id
                    ShelfTitle(
                        title = section.title,
                        onClick = if (shelf != null && onOpenShelf != null) {
                            { onOpenShelf(shelf) }
                        } else {
                            null
                        },
                    )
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
                    val items = section.items.distinctBy { "${it.kind}:${it.id ?: it.title}" }
                    if (items.isNotEmpty()) {
                        LazyRow(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { itemIndex, item ->
                                    "${itemIndex}:${item.kind}:${item.id ?: item.title}"
                                },
                            ) { _, item ->
                                HomeItemCard(
                                    item = item,
                                    onClick = {
                                        item.track?.let(onPlayTrack)
                                            ?: openItem(
                                                item,
                                                onOpenAlbum,
                                                onOpenArtist,
                                                onOpenPlaylist,
                                                onOpenGenre,
                                            )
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
    ShelfTitle(title)
}

@Composable
private fun TrackCard(
    track: Track,
    onClick: () -> Unit,
) {
    ShelfTrackCard(track = track, onClick = onClick)
}

@Composable
private fun HomeItemCard(
    item: HomeItem,
    onClick: () -> Unit,
) {
    ShelfItemCard(item = item, onClick = onClick)
}

private fun openItem(
    item: HomeItem,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenGenre: ((String) -> Unit)?,
) {
    val id = item.id ?: return
    when (item.kind) {
        HomeItemKind.Album -> onOpenAlbum(id)
        HomeItemKind.Artist -> onOpenArtist(id)
        HomeItemKind.Playlist -> onOpenPlaylist(id)
        HomeItemKind.Genre -> onOpenGenre?.invoke(id)
        HomeItemKind.Track -> Unit
    }
}
