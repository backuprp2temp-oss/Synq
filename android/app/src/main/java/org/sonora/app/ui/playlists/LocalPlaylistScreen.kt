package org.sonora.app.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.LocalPlaylist
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.UnmatchedTrack
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/** Detail screen for a playlist saved locally on this device. */
@Composable
fun LocalPlaylistScreen(
    playlist: LocalPlaylist?,
    signedIn: Boolean,
    copyingToAccount: Boolean = false,
    metaLabel: String? = null,
    removeLabel: String? = null,
    showOverflowMenu: Boolean = true,
    currentTrackId: String? = null,
    playing: Boolean = false,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onRemoveTrackAt: (Int) -> Unit,
    onResolveUnmatched: (Int, Track) -> Unit = { _, _ -> },
    onRemoveUnmatchedAt: (Int) -> Unit = {},
    onSearchManual: suspend (String) -> List<Track> = { emptyList() },
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCopyToAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    var menuOpen by remember { mutableStateOf(false) }
    var pickerUnmatched by remember { mutableStateOf<Pair<Int, UnmatchedTrack>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                text = playlist?.name ?: stringResource(R.string.local_playlist_label),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            if (playlist != null && showOverflowMenu) {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.more,
                        contentDescription = stringResource(R.string.local_playlist_more),
                        modifier = Modifier.size(ResonanceSizes.iconLg),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    if (signedIn) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.local_playlist_copy_youtube)) },
                            enabled = !copyingToAccount && playlist.tracks.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                onCopyToAccount()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.playlist_rename)) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.playlist_delete), color = colors.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }

        if (playlist == null) {
            EmptyState(
                message = stringResource(R.string.local_playlist_missing),
                icon = ResonanceIcons.music,
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
                ) {
                    Artwork(
                        url = playlist.cover,
                        contentDescription = null,
                        shape = RoundedCornerShape(ResonanceRadii.md),
                        targetSize = 112.dp,
                        modifier = Modifier.size(96.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaText = when {
                            metaLabel != null -> metaLabel
                            playlist.unmatchedTracks.isNotEmpty() -> stringResource(
                                R.string.local_playlist_meta_with_unmatched,
                                playlist.tracks.size,
                                playlist.unmatchedTracks.size,
                            )
                            else -> stringResource(R.string.local_playlist_meta, playlist.tracks.size)
                        }
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                        )
                        Spacer(modifier = Modifier.height(ResonanceSpacing.xs))
                        if (playlist.tracks.isNotEmpty()) {
                            Button(
                                onClick = { onPlayTrack(playlist.tracks.first()) },
                                shape = RoundedCornerShape(ResonanceRadii.pill),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                ),
                            ) {
                                Icon(
                                    painter = ResonanceIcons.play,
                                    contentDescription = null,
                                    modifier = Modifier.size(ResonanceSizes.iconSm),
                                )
                                Text(
                                    text = stringResource(R.string.local_playlist_play),
                                    modifier = Modifier.padding(start = ResonanceSpacing.sm),
                                )
                            }
                        }
                    }
                }
            }

            if (playlist.tracks.isEmpty() && playlist.unmatchedTracks.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        message = stringResource(R.string.library_empty_tab),
                        icon = ResonanceIcons.music,
                    )
                }
            } else {
                itemsIndexed(
                    items = playlist.tracks,
                    key = { index, track -> "$index:${track.id ?: track.name}" },
                ) { index, track ->
                    val isCurrent = currentTrackId != null && track.id == currentTrackId
                    TrackRow(
                        track = track,
                        position = RowPosition(index, playlist.tracks.size),
                        isCurrent = isCurrent,
                        playing = isCurrent && playing,
                        onPlay = { onPlayTrack(track) },
                        onQueue = { onQueueTrack(track) },
                        onPlayNext = { onPlayNextTrack(track) },
                        onPlayLast = { onPlayLastTrack(track) },
                        onRemove = { onRemoveTrackAt(index) },
                        removeLabel = removeLabel ?: stringResource(R.string.local_playlist_remove_track),
                    )
                }
                if (playlist.unmatchedTracks.isNotEmpty()) {
                    item(key = "unmatched-header") {
                        ResonanceEyebrow(
                            text = stringResource(
                                R.string.local_playlist_unmatched_section,
                                playlist.unmatchedTracks.size,
                            ),
                            modifier = Modifier.padding(
                                start = ResonanceSpacing.gutter,
                                end = ResonanceSpacing.gutter,
                                top = ResonanceSpacing.xl,
                                bottom = ResonanceSpacing.xs,
                            ),
                        )
                    }
                    itemsIndexed(
                        items = playlist.unmatchedTracks,
                        key = { index, item -> "unmatched:$index:${item.title}" },
                    ) { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickerUnmatched = index to item }
                                .padding(
                                    start = ResonanceSpacing.gutter,
                                    end = ResonanceSpacing.sm,
                                    top = ResonanceSpacing.sm,
                                    bottom = ResonanceSpacing.sm,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                        ) {
                            Icon(
                                painter = ResonanceIcons.search,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (item.artist.isBlank()) {
                                        stringResource(R.string.local_playlist_find_match)
                                    } else {
                                        "${item.artist} · ${stringResource(R.string.local_playlist_find_match)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onRemoveUnmatchedAt(index) }) {
                                Icon(
                                    painter = ResonanceIcons.close,
                                    contentDescription = stringResource(R.string.local_playlist_remove_unmatched),
                                    tint = colors.inkSubtle,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.gutter))
                    }
                }
            }
        }
    }

    pickerUnmatched?.let { (index, item) ->
        val seed = ImportedTrackSeed(
            title = item.title,
            artist = item.artist,
            album = item.album,
            isrc = item.isrc,
            durationMillis = item.durationMs,
        )
        TrackMatchPickerSheet(
            title = listOf(item.title, item.artist).filter { it.isNotBlank() }.joinToString(" · "),
            initialQuery = searchQueriesForSeed(seed).firstOrNull() ?: item.title,
            onSearch = onSearchManual,
            onPick = { track ->
                onResolveUnmatched(index, track)
                pickerUnmatched = null
            },
            onDismiss = { pickerUnmatched = null },
        )
    }
}
