package org.sonora.app.ui.nowplaying

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong
import org.sonora.app.R
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.playback.PlaybackRepeatMode
import org.sonora.app.playback.PlaybackUiState
import org.sonora.app.playback.SleepTimerMode
import org.sonora.app.playback.SleepTimerState
import org.sonora.app.playback.StreamFormat
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.menuButtonName
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraMenuButton
import org.sonora.app.ui.components.sonoraState
import org.sonora.app.ui.theme.SonoraColors
import org.sonora.app.ui.theme.TabularNumberStyle
import org.sonora.app.ui.theme.rememberCoverTint

/** The full-screen Obsidian Listening Room playback screen with ambient cover wash. */
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    lyricsEnabled: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onSetSleepTimer: (SleepTimerMode, Int?) -> Unit,
    immersive: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack
    val ambientTint = rememberCoverTint(track?.cover)
    val canvas = MaterialTheme.colorScheme.background
    val artScale by animateFloatAsState(
        targetValue = if (state.playing) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "now_playing_art_scale",
    )
    val horizontalPadding = if (immersive) 28.dp else 24.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to ambientTint.copy(alpha = 0.88f),
                        0.50f to ambientTint.copy(alpha = 0.28f),
                        0.85f to canvas,
                        1f to canvas,
                    ),
                ),
            ),
    ) {
        val ultraCompact = maxHeight < 500.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (ultraCompact) {
                        Modifier.verticalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxHeight()
                    },
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = horizontalPadding)
                .padding(top = if (immersive) 12.dp else 4.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.common_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .sonoraHeading(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = onToggleImmersive) {
                    Icon(
                        imageVector = if (immersive) {
                            Icons.Rounded.FullscreenExit
                        } else {
                            Icons.Rounded.Fullscreen
                        },
                        contentDescription = stringResource(
                            if (immersive) {
                                R.string.now_playing_exit_fullscreen
                            } else {
                                R.string.now_playing_enter_fullscreen
                            },
                        ),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
            }

            if (track == null) {
                if (ultraCompact) {
                    Spacer(modifier = Modifier.height(48.dp))
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Text(
                    text = stringResource(R.string.now_playing_nothing),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!ultraCompact) {
                    Spacer(modifier = Modifier.weight(1f))
                }
                return@Column
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (ultraCompact) {
                            Modifier.height(220.dp)
                        } else {
                            Modifier.weight(1f)
                        },
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 380.dp)
                        .aspectRatio(1f, matchHeightConstraintsFirst = false)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                        .shadow(
                            elevation = if (state.playing) 28.dp else 12.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = ambientTint,
                            spotColor = Color.Black,
                        )
                        .clickable(onClick = onToggleImmersive),
                ) {
                    Artwork(
                        url = track.cover,
                        contentDescription = stringResource(R.string.common_artwork, track.name),
                        shape = RoundedCornerShape(16.dp),
                        showBorder = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistNames.ifBlank {
                            stringResource(R.string.common_unknown_artist)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.now_playing_album,
                            track.album.ifBlank { stringResource(R.string.common_unknown_album) },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val formatLabel = streamFormat(state)
                if (formatLabel != null) {
                    QualityBadge(label = formatLabel)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            PlaybackSlider(
                positionMillis = state.positionMillis,
                durationMillis = state.durationMillis,
                skipRanges = state.skipRanges,
                onSeek = onSeek,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = state.hasPrevious,
                    modifier = Modifier.requiredSize(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.now_playing_previous),
                        tint = if (state.hasPrevious) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                        },
                        modifier = Modifier.size(40.dp),
                    )
                }
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 8.dp,
                    modifier = Modifier.requiredSize(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.playing) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = stringResource(
                                if (state.playing) {
                                    R.string.now_playing_pause
                                } else {
                                    R.string.now_playing_play
                                },
                            ),
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onNext,
                    enabled = state.hasNext,
                    modifier = Modifier.requiredSize(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.now_playing_next),
                        tint = if (state.hasNext) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                        },
                        modifier = Modifier.size(40.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(SonoraColors.ObsidianSurface.copy(alpha = 0.62f))
                    .border(
                        width = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onShuffleChange(!state.shuffleEnabled) }) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(
                            if (state.shuffleEnabled) {
                                R.string.now_playing_shuffle_on
                            } else {
                                R.string.now_playing_shuffle_off
                            },
                        ),
                        modifier = Modifier.sonoraState(
                            stringResource(
                                if (state.shuffleEnabled) {
                                    R.string.common_shuffle_on
                                } else {
                                    R.string.common_shuffle_off
                                },
                            ),
                        ),
                        tint = if (state.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (state.repeatMode == PlaybackRepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = stringResource(
                            when (state.repeatMode) {
                                PlaybackRepeatMode.OFF -> R.string.now_playing_repeat_off
                                PlaybackRepeatMode.ALL -> R.string.now_playing_repeat_all
                                PlaybackRepeatMode.ONE -> R.string.now_playing_repeat_one
                            },
                        ),
                        tint = if (state.repeatMode == PlaybackRepeatMode.OFF) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.now_playing_queue),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (lyricsEnabled) {
                    IconButton(onClick = onOpenLyrics) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = stringResource(R.string.now_playing_lyrics),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                SleepTimerControl(
                    state = state.sleepTimer,
                    onSet = onSetSleepTimer,
                )
            }
            if (state.sleepTimer.mode != SleepTimerMode.OFF) {
                val activeLabel = when (state.sleepTimer.mode) {
                    SleepTimerMode.END_OF_TRACK -> stringResource(R.string.sleep_timer_end_track_active)
                    SleepTimerMode.COUNTDOWN -> {
                        val remainingMinutes = ceil(state.sleepTimer.remainingMillis / 60_000.0)
                            .toInt()
                            .coerceAtLeast(1)
                        stringResource(R.string.sleep_timer_remaining, remainingMinutes)
                    }
                    SleepTimerMode.OFF -> ""
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Pill badge naming the codec and bitrate of the active stream. */
@Composable
private fun QualityBadge(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SonoraColors.ObsidianSurfaceHigh.copy(alpha = 0.72f))
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = TabularNumberStyle.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)),
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSlider(
    positionMillis: Long,
    durationMillis: Long,
    skipRanges: List<SkipSegment>,
    onSeek: (Long) -> Unit,
) {
    var sliderPosition by remember { mutableFloatStateOf(positionMillis.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val maximum = durationMillis.coerceAtLeast(1L).toFloat()
    val currentText = formatDuration(positionMillis)
    val totalText = formatDuration(durationMillis)
    val seekDescription = stringResource(
        R.string.now_playing_seek,
        currentText,
        totalText,
    )
    val colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    )
    val rangeColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)

    LaunchedEffect(positionMillis, durationMillis) {
        if (!dragging) {
            sliderPosition = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L)).toFloat()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = sliderPosition.coerceIn(0f, maximum),
            onValueChange = { value ->
                dragging = true
                sliderPosition = value
            },
            onValueChangeFinished = {
                dragging = false
                onSeek(sliderPosition.roundToLong())
            },
            valueRange = 0f..maximum,
            enabled = durationMillis > 0L,
            colors = colors,
            track = { sliderState ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = colors,
                        enabled = durationMillis > 0L,
                        modifier = Modifier.height(if (dragging) 6.dp else 4.dp),
                        thumbTrackGapSize = 0.dp,
                        drawStopIndicator = null,
                    )
                    if (skipRanges.isNotEmpty() && durationMillis > 0L) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val width = size.width
                            val height = size.height
                            for (range in skipRanges) {
                                val start = (range.startMs.toFloat() / durationMillis) * width
                                val end = (range.endMs.toFloat() / durationMillis) * width
                                if (end <= start) continue
                                drawRoundRect(
                                    color = rangeColor,
                                    topLeft = Offset(start, 0f),
                                    size = Size(end - start, height),
                                    cornerRadius = CornerRadius(height / 2f),
                                )
                            }
                        }
                    }
                }
            },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(if (dragging) 14.dp else 10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = seekDescription
                },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = currentText,
                style = TabularNumberStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = totalText,
                style = TabularNumberStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SleepTimerControl(
    state: SleepTimerState,
    onSet: (SleepTimerMode, Int?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var showMinutesDialog by remember { mutableStateOf(false) }
    var minutesInput by remember { mutableStateOf("") }
    val status = when (state.mode) {
        SleepTimerMode.OFF -> stringResource(R.string.sleep_timer_off)
        SleepTimerMode.END_OF_TRACK -> stringResource(R.string.sleep_timer_end_track_active)
        SleepTimerMode.COUNTDOWN -> {
            val remainingMinutes = ceil(state.remainingMillis / 60_000.0).toInt().coerceAtLeast(1)
            stringResource(R.string.sleep_timer_remaining, remainingMinutes)
        }
    }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = menuButtonName(
                    status,
                    expanded,
                ),
                tint = if (state.mode == SleepTimerMode.OFF) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.sonoraMenuButton(expanded),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sleep_timer_off)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.TimerOff,
                        contentDescription = stringResource(R.string.sleep_timer_off),
                    )
                },
                onClick = {
                    expanded = false
                    onSet(SleepTimerMode.OFF, null)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sleep_timer_end_track)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.sleep_timer_end_track),
                    )
                },
                onClick = {
                    expanded = false
                    onSet(SleepTimerMode.END_OF_TRACK, null)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sleep_timer_set_minutes)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = stringResource(R.string.sleep_timer_set_minutes),
                    )
                },
                onClick = {
                    expanded = false
                    minutesInput = ""
                    showMinutesDialog = true
                },
            )
        }
    }

    if (showMinutesDialog) {
        val minutes = minutesInput.toIntOrNull()
        AlertDialog(
            onDismissRequest = { showMinutesDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.sleep_timer_set_minutes)) },
            text = {
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) minutesInput = value
                    },
                    label = { Text(stringResource(R.string.sleep_timer_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMinutesDialog = false
                        onSet(SleepTimerMode.COUNTDOWN, minutes)
                    },
                    enabled = minutes != null && minutes > 0,
                ) {
                    Text(stringResource(R.string.sleep_timer_set))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMinutesDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

/** What the provider serves the current song as, or null when it says nothing. */
@Composable
private fun streamFormat(state: PlaybackUiState): String? {
    val codec = StreamFormat.codecName(state.streamCodec)
    if (codec.isEmpty()) return null
    val bitrate = state.streamBitrate.takeIf { value -> value > 0 }
    return if (bitrate == null) {
        codec
    } else {
        stringResource(R.string.now_playing_stream_format, codec, bitrate / 1000)
    }
}

private fun formatDuration(durationMillis: Long): String {
    if (durationMillis <= 0L) return "--:--"
    val totalSeconds = durationMillis / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
}
