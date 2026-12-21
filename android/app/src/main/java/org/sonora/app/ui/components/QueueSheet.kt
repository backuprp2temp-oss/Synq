package org.sonora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.playback.PlaybackQueueEntry
import org.sonora.app.ui.theme.PlayingBarsIndicator
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/** The user-visible playback queue styled in the Resonance design system. */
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
    val colors = Resonance.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
        shape = RoundedCornerShape(topStart = ResonanceRadii.sheet, topEnd = ResonanceRadii.sheet),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.gutter)
                .padding(bottom = ResonanceSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
        ) {
            Text(
                text = stringResource(R.string.queue_title),
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.ink,
            )
            if (canAutoplay) {
                val active = autoplay && autoplayAllowed
                Box(
                    modifier = Modifier
                        .size(ResonanceSizes.touchTarget)
                        .clip(RoundedCornerShape(ResonanceRadii.sm))
                        .background(if (active) colors.accentSoft else Color.Transparent)
                        .clickable(enabled = autoplayAllowed, onClick = onToggleAutoplay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = ResonanceIcons.radio,
                        contentDescription = stringResource(
                            if (active) R.string.queue_autoplay_on else R.string.queue_autoplay_off,
                        ),
                        tint = if (active) colors.accent else colors.inkMuted.copy(
                            alpha = if (autoplayAllowed) 1f else 0.45f,
                        ),
                        modifier = Modifier.size(ResonanceSizes.iconMd),
                    )
                }
            }
            if (queue.isNotEmpty()) {
                TextButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(
                        text = stringResource(R.string.queue_clear),
                        color = colors.inkMuted,
                    )
                }
            }
        }
        SonoraDivider()
        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ResonanceSpacing.xxl),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.queue_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkMuted,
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
                        ResonanceEyebrow(
                            text = stringResource(R.string.queue_similar),
                            color = colors.inkMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = ResonanceSpacing.gutter,
                                    end = ResonanceSpacing.gutter,
                                    top = ResonanceSpacing.lg,
                                    bottom = ResonanceSpacing.sm,
                                )
                                .sonoraHeading(),
                        )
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
    val colors = Resonance.colors
    val rowTint = if (entry.isCurrent) colors.surfaceHigh else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowTint)
            .clickable(onClick = onPlay)
            .sonoraRow(position, songTag(entry.track))
            .padding(
                start = ResonanceSpacing.gutter,
                end = ResonanceSpacing.sm,
                top = ResonanceSpacing.sm,
                bottom = ResonanceSpacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(
                url = entry.track.cover,
                contentDescription = null,
                modifier = Modifier.size(ResonanceSizes.trackArt),
                shape = RoundedCornerShape(ResonanceRadii.sm),
            )
            if (entry.isCurrent) {
                Box(
                    modifier = Modifier
                        .size(ResonanceSizes.trackArt)
                        .background(
                            Color.Black.copy(alpha = 0.52f),
                            RoundedCornerShape(ResonanceRadii.sm),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayingBarsIndicator(playing = true, height = 12.dp)
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.track.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (entry.isCurrent) colors.accent else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.track.artistNames.ifBlank {
                    stringResource(R.string.common_unknown_artist)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canMoveUp || canMoveDown || canRemove) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canMoveUp) {
                    IconButton(
                        onClick = onMoveUp,
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = ResonanceIcons.chevronUp,
                            contentDescription = stringResource(R.string.queue_move_up, entry.track.name),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    }
                }
                if (canMoveDown) {
                    IconButton(
                        onClick = onMoveDown,
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = ResonanceIcons.chevronDown,
                            contentDescription = stringResource(R.string.queue_move_down, entry.track.name),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    }
                }
                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = ResonanceIcons.close,
                            contentDescription = stringResource(R.string.queue_remove, entry.track.name),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconMd),
                        )
                    }
                }
            }
        }
    }
}
