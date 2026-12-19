package org.sonora.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LowPriority
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Track

/** A song row with artwork and accessible playback queue actions. */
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
    onToggleSaved: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onShowDetails: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    downloadState: DownloadState = DownloadState.NONE,
    onDownload: (() -> Unit)? = null,
    detail: String? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "",
    position: RowPosition? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    // A file of the listener's own music is not in the provider's library, so the provider
    // cannot save it, list it in a playlist, or grow a station from it. The pinned list
    // belongs to a provider account too, so a file of the listener's own is not pinned.
    val providerTrack = !track.local
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .sonoraRow(position, songTag(track))
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = track.cover,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(10.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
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
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = menuButtonName(
                        stringResource(
                            R.string.common_track_options,
                            track.name,
                        ),
                        menuExpanded,
                    ),
                    modifier = Modifier.sonoraMenuButton(menuExpanded),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_queue)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = stringResource(
                                R.string.common_queue_track,
                                track.name,
                            ),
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
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = stringResource(
                                R.string.common_play_next_track,
                                track.name,
                            ),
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
                            imageVector = Icons.Rounded.LowPriority,
                            contentDescription = stringResource(
                                R.string.common_play_last_track,
                                track.name,
                            ),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onPlayLast()
                    },
                )
                if (onToggleSaved != null && providerTrack) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (saved) {
                                        R.string.common_remove_saved
                                    } else {
                                        R.string.common_save
                                    },
                                ),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (saved) {
                                    Icons.Rounded.BookmarkRemove
                                } else {
                                    Icons.Rounded.BookmarkAdd
                                },
                                contentDescription = stringResource(
                                    if (saved) {
                                        R.string.common_remove_saved
                                    } else {
                                        R.string.common_save
                                    },
                                ),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleSaved()
                        },
                    )
                }
                if (onTogglePin != null && providerTrack) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (pinned) {
                                        R.string.common_unpin
                                    } else {
                                        R.string.common_pin
                                    },
                                ),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(
                                    if (pinned) {
                                        R.string.common_unpin
                                    } else {
                                        R.string.common_pin
                                    },
                                ),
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
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = stringResource(
                                    R.string.common_add_to_playlist,
                                ),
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
                                imageVector = Icons.Rounded.PlaylistRemove,
                                contentDescription = stringResource(
                                    R.string.common_remove_from_playlist,
                                ),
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
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = stringResource(
                                    R.string.common_move_up_track,
                                    track.name,
                                ),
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
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(
                                    R.string.common_move_down_track,
                                    track.name,
                                ),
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
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(
                                    R.string.common_song_details,
                                ),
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
                                imageVector = Icons.Rounded.Radio,
                                contentDescription = stringResource(
                                    R.string.common_start_radio,
                                ),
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
                        DownloadState.NONE -> Icons.Rounded.Download
                        DownloadState.RUNNING -> Icons.Rounded.Close
                        DownloadState.DONE -> Icons.Rounded.DownloadDone
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = stringResource(label),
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
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = removeLabel,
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
