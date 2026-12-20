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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.playback.PlaybackQueueEntry

/** The user-visible Media3 queue. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    queue: List<PlaybackQueueEntry>,
    autoplay: Boolean = true,
    canAutoplay: Boolean = false,
    autoplayAllowed: Boolean = true,
    onToggleAutoplay: () -> Unit = {},
    onPlay: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.queue_title),
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
                style = MaterialTheme.typography.titleLarge,
            )
            if (canAutoplay) {
                val active = autoplay && autoplayAllowed
                IconButton(
                    onClick = onToggleAutoplay,
                    enabled = autoplayAllowed,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = stringResource(
                            if (active) {
                                R.string.queue_autoplay_on
                            } else {
                                R.string.queue_autoplay_off
                            },
                        ),
                        tint = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (queue.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text(stringResource(R.string.queue_clear))
                }
            }
        }
        SonoraDivider()
        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.queue_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val currentIndex = queue.indexOfFirst { entry -> entry.isCurrent }
            val firstSuggestedIndex = if (currentIndex >= 0) {
                queue.indices.firstOrNull { index ->
                    index > currentIndex && queue[index].suggested
                } ?: -1
            } else {
                queue.indexOfFirst { entry -> entry.suggested }
            }
            LazyColumn {
                itemsIndexed(
                    items = queue,
                    key = { _, entry -> entry.occurrenceId },
                ) { index, entry ->
                    if (index == firstSuggestedIndex) {
                        Text(
                            text = stringResource(R.string.queue_similar),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .sonoraHeading(),
                        )
                        SonoraDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    }
                    QueueRow(
                        entry = entry,
                        position = RowPosition(index, queue.size),
                        canMoveUp = currentIndex >= 0 && index > currentIndex + 1,
                        canMoveDown = currentIndex >= 0 &&
                            index > currentIndex &&
                            index < queue.lastIndex,
                        canRemove = currentIndex >= 0 && index > currentIndex,
                        onPlay = { onPlay(index) },
                        onMoveUp = { onMoveUp(index) },
                        onMoveDown = { onMoveDown(index) },
                        onRemove = { onRemove(index) },
                    )
                    SonoraDivider(modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    entry: PlaybackQueueEntry,
    position: RowPosition,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val rowTint = if (entry.isCurrent) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowTint)
            .clickable(onClick = onPlay)
            .sonoraRow(position, songTag(entry.track))
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(
            url = entry.track.cover,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(10.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.track.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.track.artistNames.ifBlank {
                    stringResource(R.string.common_unknown_artist)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onMoveUp,
            enabled = canMoveUp,
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(
                    R.string.queue_move_up,
                    entry.track.name,
                ),
            )
        }
        IconButton(
            onClick = onMoveDown,
            enabled = canMoveDown,
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = stringResource(
                    R.string.queue_move_down,
                    entry.track.name,
                ),
            )
        }
        IconButton(
            onClick = onRemove,
            enabled = canRemove,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(
                    R.string.queue_remove,
                    entry.track.name,
                ),
            )
        }
    }
}
