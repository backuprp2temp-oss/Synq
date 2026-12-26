package org.sonora.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.HomeSkeleton
import org.sonora.app.ui.components.QuickPickTile
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.ShelfItemCard
import org.sonora.app.ui.components.ShelfTitle
import org.sonora.app.ui.components.ShelfTrackCard
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/** The home feed styled in the Resonance design system. */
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
    currentTrackId: String? = null,
    playing: Boolean = false,
    ambientCoverUrl: String? = null,
    onOpenAccount: (() -> Unit)? = null,
) {
    when {
        state.loading && state.feed == null -> HomeSkeleton(modifier)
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
            currentTrackId = currentTrackId,
            playing = playing,
            ambientCoverUrl = ambientCoverUrl,
            onOpenAccount = onOpenAccount,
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
    currentTrackId: String?,
    playing: Boolean,
    ambientCoverUrl: String?,
    onOpenAccount: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val hasContent = feed.quickPicks.isNotEmpty() ||
        feed.listenAgain.isNotEmpty() ||
        feed.sections.any { it.items.isNotEmpty() || it.tracks.isNotEmpty() }

    if (!hasContent) {
        EmptyState(
            message = stringResource(R.string.home_empty),
            icon = ResonanceIcons.music,
            modifier = modifier,
        )
        return
    }

    val colors = Resonance.colors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = ResonanceSpacing.section),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.section),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ResonanceSpacing.gutter,
                        end = ResonanceSpacing.gutter,
                        top = ResonanceSpacing.lg,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
            ) {
                Text(
                    text = stringResource(R.string.nav_home),
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.ink,
                    modifier = Modifier
                        .weight(1f)
                        .sonoraHeading(),
                )
                if (onOpenAccount != null) {
                    Box(
                        modifier = Modifier
                            .size(ResonanceSizes.touchTarget)
                            .clip(CircleShape)
                            .background(colors.surfaceHigh)
                            .clickable(onClick = onOpenAccount),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = ResonanceIcons.user,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconLg),
                        )
                    }
                }
            }
        }

        if (feed.quickPicks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
                    ShelfTitle(stringResource(R.string.home_quick_picks))
                    val gridPicks = feed.quickPicks.take(6)
                    Column(
                        modifier = Modifier.padding(horizontal = ResonanceSpacing.gutter),
                        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                    ) {
                        gridPicks.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                            ) {
                                pair.forEach { track ->
                                    val isCurrent = track.id != null && track.id == currentTrackId
                                    QuickPickTile(
                                        track = track,
                                        isCurrent = isCurrent,
                                        playing = playing && isCurrent,
                                        onClick = { onPlayTrack(track) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    val rest = feed.quickPicks.drop(6)
                    if (rest.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
                            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                        ) {
                            itemsIndexed(
                                items = rest,
                                key = { index, track ->
                                    "${index}:${track.id ?: "${track.name}:${track.artistNames}"}"
                                },
                            ) { _, track ->
                                ShelfTrackCard(track = track, onClick = { onPlayTrack(track) })
                            }
                        }
                    }
                }
            }
        }

        if (feed.listenAgain.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
                    ShelfTitle(stringResource(R.string.home_listen_again))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
                        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                    ) {
                        itemsIndexed(
                            items = feed.listenAgain,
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
        }

        feed.sections.forEachIndexed { sectionIndex, section ->
            val shelf = section.more?.takeIf { it.isShelf }?.id
            item(
                key = "section:$sectionIndex:${section.title}:title",
                contentType = "section_title",
            ) {
                ShelfTitle(
                    title = section.title,
                    onClick = if (shelf != null && onOpenShelf != null) {
                        { onOpenShelf(shelf) }
                    } else {
                        null
                    },
                )
            }
            val tracks = section.tracks.distinctBy { it.id ?: it.name }
            if (tracks.isNotEmpty()) {
                itemsIndexed(
                    items = tracks,
                    key = { index, track ->
                        "section:$sectionIndex:track:$index:${track.id ?: track.name}"
                    },
                    contentType = { _, _ -> "track_row" },
                ) { index, track ->
                    val isCurrent = track.id != null && track.id == currentTrackId
                    TrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        playing = playing && isCurrent,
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
                        downloadProgress = downloads?.progressOf(track),
                        onDownload = downloads?.let { action ->
                            { action.onToggle(track) }
                        },
                        position = RowPosition(index, tracks.size),
                    )
                }
            }
            val items = section.items.distinctBy { "${it.kind}:${it.id ?: it.title}" }
            if (items.isNotEmpty()) {
                item(
                    key = "section:$sectionIndex:${section.title}:rail",
                    contentType = "shelf_rail",
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
                        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                    ) {
                        itemsIndexed(
                            items = items,
                            key = { itemIndex, item ->
                                "${itemIndex}:${item.kind}:${item.id ?: item.title}"
                            },
                            contentType = { _, item -> item.kind },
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
