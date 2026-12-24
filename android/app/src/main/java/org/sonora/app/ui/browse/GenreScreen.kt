package org.sonora.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.GenreDetail
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.HomeSkeleton
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.ShelfItemCard
import org.sonora.app.ui.components.ShelfTitle
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.theme.ResonanceSizes

/**
 * One browse page of the selected provider.
 *
 * A category, a shelf of the home feed and the editors' picks are all pages of shelves, so
 * they are drawn the same way: the picks the page leads with, then each shelf in turn.
 */
@Composable
fun GenreScreen(
    state: GenreUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleTrackPin: ((Track) -> Unit)? = null,
    downloads: DownloadActions? = null,
    onOpenGenre: ((String) -> Unit)? = null,
    onOpenShelf: ((String) -> Unit)? = null,
) {
    val detail = state.detail
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.chevronLeft,
                    contentDescription = stringResource(R.string.common_back),
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = title?.takeIf { it.isNotBlank() }
                    ?: detail?.name?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.browse_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
        }
        when {
            state.loading && detail == null -> HomeSkeleton()
            state.error != null && detail == null -> ErrorState(
                message = state.error,
                onRetry = onRetry,
            )
            detail == null || detail.sections.isEmpty() && detail.featured.isEmpty() -> EmptyState(
                message = stringResource(R.string.genre_empty),
            )
            else -> Shelves(
                detail = detail,
                onPlayTrack = onPlayTrack,
                onQueueTrack = onQueueTrack,
                onPlayNextTrack = onPlayNextTrack,
                onPlayLastTrack = onPlayLastTrack,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onOpenPlaylist = onOpenPlaylist,
                onOpenGenre = onOpenGenre,
                onOpenShelf = onOpenShelf,
                pinnedTrackIds = pinnedTrackIds,
                onToggleTrackPin = onToggleTrackPin,
                downloads = downloads,
            )
        }
    }
}

/** The shelves of one browse page. */
@Composable
private fun Shelves(
    detail: GenreDetail,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenGenre: ((String) -> Unit)?,
    onOpenShelf: ((String) -> Unit)?,
    pinnedTrackIds: Set<String>,
    onToggleTrackPin: ((Track) -> Unit)?,
    downloads: DownloadActions?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (detail.featured.isNotEmpty()) {
            item(key = "featured") {
                ShelfTitle(stringResource(R.string.genre_featured))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        items = detail.featured,
                        key = { index, item -> "${index}:${item.kind}:${item.id ?: item.title}" },
                    ) { _, item ->
                        ShelfItemCard(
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

        detail.sections.forEachIndexed { index, section ->
            item(key = "section:$index:${section.title}") {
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
                        tracks.forEachIndexed { position, track ->
                            TrackRow(
                                track = track,
                                onPlay = { onPlayTrack(track) },
                                onQueue = { onQueueTrack(track) },
                                onPlayNext = { onPlayNextTrack(track) },
                                onPlayLast = { onPlayLastTrack(track) },
                                pinned = track.id in pinnedTrackIds,
                                onTogglePin = onToggleTrackPin?.let { action ->
                                    { action(track) }
                                },
                                downloadState = downloads?.stateOf(track) ?: DownloadState.NONE,
                                downloadProgress = downloads?.progressOf(track),
                                onDownload = downloads?.let { action ->
                                    { action.onToggle(track) }
                                },
                                position = RowPosition(position, tracks.size),
                            )
                        }
                    }
                    val items = section.items.distinctBy { "${it.kind}:${it.id ?: it.title}" }
                    if (items.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { itemIndex, item ->
                                    "${itemIndex}:${item.kind}:${item.id ?: item.title}"
                                },
                            ) { _, item ->
                                ShelfItemCard(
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
