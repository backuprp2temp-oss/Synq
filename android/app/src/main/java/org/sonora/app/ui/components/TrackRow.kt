package org.sonora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Track
import org.sonora.app.ui.theme.PlayingBarsIndicator
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.TabularNumberStyle

/** A polished track row with optional track number, playing visualizer, and accessible actions. */
@Composable
fun TrackRow(
    track: Track,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayLast: () -> Unit,
    modifier: Modifier = Modifier,
    saved: Boolean = false,
    pinned: Boolean = false,
    isCurrent: Boolean = false,
    playing: Boolean = false,
    trackNumber: Int? = null,
    showArtwork: Boolean = true,
    onToggleSaved: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onShowDetails: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    downloadState: DownloadState = DownloadState.NONE,
    downloadProgress: Float? = null,
    onDownload: (() -> Unit)? = null,
    detail: String? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "",
    position: RowPosition? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val providerTrack = !track.local
    val colors = Resonance.colors
    val rowBg = if (isCurrent) colors.surfaceHigh else Color.Transparent

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onPlay)
            .sonoraRow(position, songTag(track))
            .padding(
                start = ResonanceSpacing.gutter,
                end = ResonanceSpacing.sm,
                top = ResonanceSpacing.sm,
                bottom = ResonanceSpacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        if (trackNumber != null && !showArtwork) {
            Box(
                modifier = Modifier.width(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isCurrent) {
                    PlayingBarsIndicator(playing = playing, height = 13.dp)
                } else {
                    Text(
                        text = trackNumber.toString(),
                        style = TabularNumberStyle,
                        color = colors.inkSubtle,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (showArtwork) {
            Box(contentAlignment = Alignment.Center) {
                Artwork(
                    url = track.cover,
                    contentDescription = null,
                    targetSize = ResonanceSizes.trackArt,
                    modifier = Modifier.size(ResonanceSizes.trackArt),
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                )
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(ResonanceSizes.trackArt)
                            .background(
                                Color.Black.copy(alpha = 0.52f),
                                RoundedCornerShape(ResonanceRadii.sm),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayingBarsIndicator(playing = playing, height = 14.dp)
                    }
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) colors.accent else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (downloadState) {
                    DownloadState.DONE -> Icon(
                        painter = ResonanceIcons.verified,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(12.dp),
                    )
                    DownloadState.RUNNING -> if (downloadProgress != null) {
                        androidx.compose.material3.CircularProgressIndicator(
                            progress = { downloadProgress },
                            color = colors.accent,
                            trackColor = colors.surfaceHighest,
                            strokeWidth = 1.6.dp,
                            modifier = Modifier.size(12.dp),
                        )
                    } else {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 1.6.dp,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    DownloadState.NONE -> Unit
                }
                Text(
                    text = track.artistNames.ifBlank {
                        stringResource(R.string.common_unknown_artist)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (track.durationMillis > 0L) {
            Text(
                text = formatRowDuration(track.durationMillis),
                style = TabularNumberStyle,
                color = colors.inkSubtle,
                maxLines = 1,
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.more,
                    contentDescription = menuButtonName(
                        stringResource(R.string.common_track_options, track.name),
                        menuExpanded,
                    ),
                    tint = colors.inkMuted,
                    modifier = Modifier
                        .size(ResonanceSizes.iconLg)
                        .sonoraMenuButton(menuExpanded),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = colors.surfaceHighest,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_queue)) },
                    leadingIcon = {
                        Icon(
                            painter = ResonanceIcons.listPlus,
                            contentDescription = null,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onQueue()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_play_next)) },
                    leadingIcon = {
                        Icon(
                            painter = ResonanceIcons.listStart,
                            contentDescription = null,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_play_last)) },
                    leadingIcon = {
                        Icon(
                            painter = ResonanceIcons.listEnd,
                            contentDescription = null,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onPlayLast()
                    },
                )
                if (onToggleSaved != null && providerTrack) {
                    val label = if (saved) R.string.common_remove_saved else R.string.common_save
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = {
                            Icon(
                                painter = if (saved) ResonanceIcons.heartFilled else ResonanceIcons.heart,
                                contentDescription = null,
                                tint = if (saved) colors.accent else colors.ink,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleSaved()
                        },
                    )
                }
                if (onTogglePin != null && providerTrack) {
                    val label = if (pinned) R.string.common_unpin else R.string.common_pin
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.pin,
                                contentDescription = null,
                                tint = if (pinned) colors.accent else colors.ink,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                }
                if (onAddToPlaylist != null && providerTrack) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_add_to_playlist)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.plus,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_remove_from_playlist)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.close,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist()
                        },
                    )
                }
                if (onMoveUp != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_move_up)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.chevronUp,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onMoveUp()
                        },
                    )
                }
                if (onMoveDown != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_move_down)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.chevronDown,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onMoveDown()
                        },
                    )
                }
                if (onShowDetails != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_song_details)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.info,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onShowDetails()
                        },
                    )
                }
                if (onStartRadio != null && providerTrack) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_start_radio)) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.radio,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        enabled = track.playable && track.id != null,
                        onClick = {
                            menuExpanded = false
                            onStartRadio()
                        },
                    )
                }
                if (onDownload != null && providerTrack) {
                    val label = when (downloadState) {
                        DownloadState.NONE -> R.string.common_download
                        DownloadState.RUNNING -> R.string.downloads_cancel
                        DownloadState.DONE -> R.string.common_remove_download
                    }
                    val icon = when (downloadState) {
                        DownloadState.NONE -> ResonanceIcons.download
                        DownloadState.RUNNING -> ResonanceIcons.close
                        DownloadState.DONE -> ResonanceIcons.verified
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = {
                            Icon(
                                painter = icon,
                                contentDescription = null,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        enabled = track.playable && track.id != null,
                        onClick = {
                            menuExpanded = false
                            onDownload()
                        },
                    )
                }
                if (onRemove != null) {
                    DropdownMenuItem(
                        text = { Text(removeLabel) },
                        leadingIcon = {
                            Icon(
                                painter = ResonanceIcons.trash,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

private fun formatRowDuration(durationMillis: Long): String {
    val totalSeconds = durationMillis / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
