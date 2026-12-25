package org.sonora.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import org.sonora.app.R
import org.sonora.app.playback.PlaybackQueueEntry
import org.sonora.app.playback.PlaybackRepeatMode
import org.sonora.app.ui.theme.PlayingBarsIndicator
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/** The user-visible playback queue styled in the Resonance design system. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheet(
    queue: List<PlaybackQueueEntry>,
    playing: Boolean = false,
    contextLabel: String? = null,
    shuffleEnabled: Boolean = false,
    repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF,
    autoplay: Boolean = true,
    canAutoplay: Boolean = false,
    autoplayAllowed: Boolean = true,
    snackbarHostState: SnackbarHostState? = null,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onToggleAutoplay: () -> Unit = {},
    onSaveAsPlaylist: (() -> Unit)? = null,
    onPlay: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onMoveTo: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Resonance.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val maxSheetHeight = (configuration.screenHeightDp * 0.84f).dp
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val defaultRowHeightPx = remember(density) { with(density) { 64.dp.toPx() } }

    var showPlayed by remember { mutableStateOf(false) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var rowHeightPx by remember { mutableFloatStateOf(defaultRowHeightPx) }

    val latestQueue by rememberUpdatedState(queue)
    val latestOnMoveTo by rememberUpdatedState(onMoveTo)

    val currentIndex = remember(queue) { queue.indexOfFirst { it.isCurrent } }
    val playedCount = if (currentIndex > 0) currentIndex else 0
    val firstManualUpcomingIndex = remember(queue, currentIndex) {
        if (currentIndex >= 0) {
            (currentIndex + 1 until queue.size).firstOrNull { !queue[it].suggested } ?: -1
        } else {
            queue.indexOfFirst { !it.suggested }
        }
    }
    val firstSuggestedIndex = remember(queue, currentIndex) {
        if (currentIndex >= 0) {
            (currentIndex + 1 until queue.size).firstOrNull { queue[it].suggested } ?: -1
        } else {
            queue.indexOfFirst { it.suggested }
        }
    }
    val hasUpcoming = remember(queue, currentIndex) {
        if (currentIndex >= 0) currentIndex < queue.lastIndex else queue.isNotEmpty()
    }
    val visibleEntries = remember(queue, currentIndex, showPlayed) {
        if (showPlayed || currentIndex <= 0) {
            queue.mapIndexed { index, entry -> index to entry }
        } else {
            (currentIndex until queue.size).map { index -> index to queue[index] }
        }
    }

    LaunchedEffect(showPlayed) {
        if (showPlayed && currentIndex > 0) {
            listState.animateScrollToItem(index = 0)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
        shape = RoundedCornerShape(topStart = ResonanceRadii.sheet, topEnd = ResonanceRadii.sheet),
    ) {
        Box(modifier = Modifier.heightIn(max = maxSheetHeight)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ResonanceSpacing.gutter)
                        .padding(bottom = ResonanceSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.queue_title),
                            modifier = Modifier.sonoraHeading(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.ink,
                        )
                        if (!contextLabel.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.queue_playing_from, contextLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onSaveAsPlaylist != null && queue.isNotEmpty()) {
                        IconButton(
                            onClick = onSaveAsPlaylist,
                            modifier = Modifier.size(ResonanceSizes.touchTarget),
                        ) {
                            Icon(
                                painter = ResonanceIcons.listPlus,
                                contentDescription = stringResource(R.string.queue_save),
                                tint = colors.inkMuted,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        }
                    }
                    if (hasUpcoming) {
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
                QueueControlsRow(
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    autoplay = autoplay,
                    canAutoplay = canAutoplay,
                    autoplayAllowed = autoplayAllowed,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleAutoplay = onToggleAutoplay,
                )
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
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = ResonanceSpacing.xxl),
                    ) {
                        if (playedCount > 0) {
                            item(key = "played_toggle") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showPlayed = !showPlayed }
                                        .padding(
                                            horizontal = ResonanceSpacing.gutter,
                                            vertical = ResonanceSpacing.sm,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                                ) {
                                    Icon(
                                        painter = if (showPlayed) {
                                            ResonanceIcons.chevronUp
                                        } else {
                                            ResonanceIcons.history
                                        },
                                        contentDescription = null,
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (showPlayed) {
                                            stringResource(R.string.queue_hide_played)
                                        } else {
                                            stringResource(R.string.queue_show_played, playedCount)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.inkMuted,
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = visibleEntries,
                            key = { _, pair -> pair.second.occurrenceId },
                        ) { _, (index, entry) ->
                            val isUpcoming = currentIndex >= 0 && index > currentIndex
                            val isPlayed = currentIndex >= 0 && index < currentIndex
                            val canMoveUp = isUpcoming && index > currentIndex + 1
                            val canMoveDown = isUpcoming && index < queue.lastIndex
                            val isDragging = draggedId == entry.occurrenceId
                            val displacementTarget = when {
                                draggedId == null || isDragging || dragStartIndex < 0 || dragTargetIndex < 0 -> 0f
                                dragStartIndex < dragTargetIndex && index in (dragStartIndex + 1)..dragTargetIndex -> -rowHeightPx
                                dragStartIndex > dragTargetIndex && index in dragTargetIndex until dragStartIndex -> rowHeightPx
                                else -> 0f
                            }
                            val animatedShift by animateFloatAsState(
                                targetValue = displacementTarget,
                                label = "queue_drag_shift",
                            )
                            val rowHeader = when (index) {
                                currentIndex -> R.string.queue_now_playing
                                firstManualUpcomingIndex -> R.string.queue_next_up
                                firstSuggestedIndex -> R.string.queue_similar
                                else -> null
                            }
                            val moveUpLabel = stringResource(R.string.queue_move_up, entry.track.name)
                            val moveDownLabel = stringResource(R.string.queue_move_down, entry.track.name)
                            val removeLabel = stringResource(R.string.queue_remove)
                            val a11yActions = buildList {
                                if (canMoveUp) {
                                    add(
                                        CustomAccessibilityAction(moveUpLabel) {
                                            onMoveUp(entry.occurrenceId)
                                            true
                                        },
                                    )
                                }
                                if (canMoveDown) {
                                    add(
                                        CustomAccessibilityAction(moveDownLabel) {
                                            onMoveDown(entry.occurrenceId)
                                            true
                                        },
                                    )
                                }
                                if (isUpcoming) {
                                    add(
                                        CustomAccessibilityAction(removeLabel) {
                                            onRemove(entry.occurrenceId)
                                            true
                                        },
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (draggedId == null) {
                                            Modifier.animateItem()
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else animatedShift
                                        alpha = if (isDragging) 0.96f else 1f
                                    },
                            ) {
                                if (rowHeader != null) {
                                    ResonanceEyebrow(
                                        text = stringResource(rowHeader),
                                        color = colors.inkMuted,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = ResonanceSpacing.gutter,
                                                end = ResonanceSpacing.gutter,
                                                top = ResonanceSpacing.md,
                                                bottom = ResonanceSpacing.xs,
                                            )
                                            .sonoraHeading(),
                                    )
                                }
                                val rowContent: @Composable () -> Unit = {
                                    QueueRow(
                                        entry = entry,
                                        playing = playing,
                                        played = isPlayed,
                                        dragging = isDragging,
                                        position = RowPosition(index, queue.size),
                                        canReorder = canMoveUp || canMoveDown,
                                        onPlay = { onPlay(entry.occurrenceId) },
                                        accessibilityActions = a11yActions,
                                        modifier = Modifier.onSizeChanged { size ->
                                            if (rowHeader == null && size.height > 0) {
                                                rowHeightPx = size.height.toFloat()
                                            }
                                        },
                                        dragHandleModifier = Modifier.pointerInput(entry.occurrenceId) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    val start = latestQueue.indexOfFirst {
                                                        it.occurrenceId == entry.occurrenceId
                                                    }
                                                    if (start >= 0) {
                                                        draggedId = entry.occurrenceId
                                                        dragStartIndex = start
                                                        dragTargetIndex = start
                                                        dragOffsetY = 0f
                                                    }
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    if (draggedId != entry.occurrenceId) return@detectVerticalDragGestures
                                                    dragOffsetY += dragAmount
                                                    val activeQueue = latestQueue
                                                    val currentIdx = activeQueue.indexOfFirst { it.isCurrent }
                                                    val firstUpcoming = if (currentIdx >= 0) currentIdx + 1 else 0
                                                    if (firstUpcoming <= activeQueue.lastIndex && rowHeightPx > 0f) {
                                                        val delta = (dragOffsetY / rowHeightPx).roundToInt()
                                                        dragTargetIndex = (dragStartIndex + delta)
                                                            .coerceIn(firstUpcoming, activeQueue.lastIndex)
                                                    }
                                                },
                                                onDragEnd = {
                                                    val id = draggedId
                                                    val start = dragStartIndex
                                                    val target = dragTargetIndex
                                                    draggedId = null
                                                    dragStartIndex = -1
                                                    dragTargetIndex = -1
                                                    dragOffsetY = 0f
                                                    if (id != null && start >= 0 && target >= 0 && target != start) {
                                                        latestOnMoveTo(id, target)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedId = null
                                                    dragStartIndex = -1
                                                    dragTargetIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                            )
                                        },
                                    )
                                }
                                if (isUpcoming && draggedId == null) {
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { value ->
                                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                                onRemove(entry.occurrenceId)
                                                true
                                            } else {
                                                false
                                            }
                                        },
                                    )
                                    SwipeToDismissBox(
                                        state = dismissState,
                                        enableDismissFromStartToEnd = false,
                                        backgroundContent = {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(colors.error.copy(alpha = 0.2f))
                                                    .padding(horizontal = ResonanceSpacing.gutter),
                                                contentAlignment = Alignment.CenterEnd,
                                            ) {
                                                Icon(
                                                    painter = ResonanceIcons.trash,
                                                    contentDescription = removeLabel,
                                                    tint = colors.error,
                                                    modifier = Modifier.size(ResonanceSizes.iconMd),
                                                )
                                            }
                                        },
                                    ) {
                                        rowContent()
                                    }
                                } else {
                                    rowContent()
                                }
                            }
                        }
                    }
                }
            }
            if (snackbarHostState != null) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = ResonanceSpacing.md),
                )
            }
        }
    }
}

@Composable
private fun QueueControlsRow(
    shuffleEnabled: Boolean,
    repeatMode: PlaybackRepeatMode,
    autoplay: Boolean,
    canAutoplay: Boolean,
    autoplayAllowed: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
) {
    val repeatActive = repeatMode != PlaybackRepeatMode.OFF
    val repeatLabel = stringResource(
        when (repeatMode) {
            PlaybackRepeatMode.OFF -> R.string.queue_repeat_off
            PlaybackRepeatMode.ALL -> R.string.queue_repeat_all
            PlaybackRepeatMode.ONE -> R.string.queue_repeat_one
        },
    )
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = ResonanceSpacing.sm),
        contentPadding = PaddingValues(horizontal = ResonanceSpacing.gutter),
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        item {
            QueueModePill(
                icon = ResonanceIcons.shuffle,
                label = stringResource(R.string.queue_shuffle),
                active = shuffleEnabled,
                onClick = onToggleShuffle,
            )
        }
        item {
            QueueModePill(
                icon = if (repeatMode == PlaybackRepeatMode.ONE) {
                    ResonanceIcons.repeatOne
                } else {
                    ResonanceIcons.repeat
                },
                label = repeatLabel,
                active = repeatActive,
                onClick = onCycleRepeat,
            )
        }
        if (canAutoplay) {
            item {
                val active = autoplay && autoplayAllowed
                QueueModePill(
                    icon = ResonanceIcons.radio,
                    label = stringResource(R.string.queue_autoplay),
                    active = active,
                    enabled = autoplayAllowed,
                    onClick = onToggleAutoplay,
                )
            }
        }
    }
}

@Composable
private fun QueueModePill(
    icon: Painter,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = Resonance.colors
    val container = if (active) colors.accentSoft else colors.surfaceHigh
    val content = when {
        active -> colors.accent
        enabled -> colors.inkMuted
        else -> colors.inkMuted.copy(alpha = 0.45f)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(ResonanceRadii.pill))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = ResonanceSpacing.md, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
private fun QueueRow(
    entry: PlaybackQueueEntry,
    playing: Boolean,
    played: Boolean,
    dragging: Boolean,
    position: RowPosition,
    canReorder: Boolean,
    onPlay: () -> Unit,
    accessibilityActions: List<CustomAccessibilityAction>,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    val rowTint = when {
        dragging -> colors.surfaceHighest
        entry.isCurrent -> colors.surfaceHigh
        else -> sonoraSheetContainerColor()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rowTint)
            .clickable(onClick = onPlay)
            .semantics {
                if (accessibilityActions.isNotEmpty()) {
                    customActions = accessibilityActions
                }
            }
            .sonoraRow(position, songTag(entry.track))
            .padding(
                start = ResonanceSpacing.gutter,
                end = ResonanceSpacing.sm,
                top = ResonanceSpacing.sm,
                bottom = ResonanceSpacing.sm,
            )
            .alpha(if (played) 0.58f else 1f),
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
                    PlayingBarsIndicator(playing = playing, height = 12.dp)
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
        if (canReorder) {
            Box(
                modifier = Modifier
                    .size(ResonanceSizes.touchTarget)
                    .clip(RoundedCornerShape(ResonanceRadii.sm))
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = ResonanceIcons.gripVertical,
                    contentDescription = stringResource(R.string.queue_drag_handle, entry.track.name),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(ResonanceSizes.iconMd),
                )
            }
        }
    }
}
