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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Calendar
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
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.rememberCoverPalette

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
    val ambient = rememberCoverPalette(ambientCoverUrl)
    val greeting = remember { timeGreeting() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (colors.isDark && !ambientCoverUrl.isNullOrBlank()) {
                    Brush.radialGradient(
                        colors = listOf(ambient.primary.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(180f, 80f),
                        radius = 760f,
                    )
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                },
            ),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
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
                            bottom = 2.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.ink,
                        modifier = Modifier
                            .weight(1f)
                            .sonoraHeading(),
                    )
                    if (onOpenAccount != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceHigh)
                                .clickable(onClick = onOpenAccount),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = ResonanceIcons.user,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = colors.inkMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }

            if (feed.quickPicks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShelfTitle(stringResource(R.string.home_quick_picks))
                        val gridPicks = feed.quickPicks.take(6)
                        Column(
                            modifier = Modifier.padding(horizontal = ResonanceSpacing.gutter),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            gridPicks.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShelfTitle(stringResource(R.string.home_listen_again))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(
                                items = feed.listenAgain,
                                key = { index, item -> "${index}:${item.kind}:${item.id ?: item.title}" },
                            ) { _, item ->
                                ShelfItemCard(
                                    item = item,
                                    onClick = {
                                        openItem(item, onOpenAlbum, onOpenArtist, onOpenPlaylist, onOpenGenre)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            feed.sections.forEachIndexed { sectionIndex, section ->
                item(key = "section:$sectionIndex:${section.title}") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
}

private fun timeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        in 18..22 -> "Good evening"
        else -> "Late night"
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
