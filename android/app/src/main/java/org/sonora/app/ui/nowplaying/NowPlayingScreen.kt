package org.sonora.app.ui.nowplaying

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

/** The full-screen playback destination for the active track. */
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = if (immersive) 24.dp else 20.dp,
                vertical = if (immersive) 20.dp else 12.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
            Text(
                text = stringResource(R.string.now_playing),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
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
                )
            }
        }

        if (track == null) {
            Spacer(modifier = Modifier.height(48.dp))
            Text(
                text = stringResource(R.string.now_playing_nothing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        Artwork(
            url = track.cover,
            contentDescription = stringResource(R.string.common_artwork, track.name),
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clickable(onClick = onToggleImmersive),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = track.name,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artistNames.ifBlank {
                stringResource(R.string.common_unknown_artist)
            },
            modifier = Modifier.fillMaxWidth(),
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
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val streamFormat = streamFormat(state)
        if (streamFormat != null) {
            Text(
                text = streamFormat,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        PlaybackSlider(
            positionMillis = state.positionMillis,
            durationMillis = state.durationMillis,
            skipRanges = state.skipRanges,
            onSeek = onSeek,
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = state.hasPrevious,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.now_playing_previous),
                    modifier = Modifier.size(36.dp),
                )
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    imageVector = if (state.playing) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = stringResource(
                        if (state.playing) R.string.now_playing_pause else R.string.now_playing_play,
                    ),
                    modifier = Modifier.size(44.dp),
                )
            }
            IconButton(
                onClick = onNext,
                enabled = state.hasNext,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.now_playing_next),
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                )
            }
            if (lyricsEnabled) {
                IconButton(onClick = onOpenLyrics) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = stringResource(R.string.now_playing_lyrics),
                    )
                }
            }
        }

        SleepTimerControl(
            state = state.sleepTimer,
            onSet = onSetSleepTimer,
        )
        Spacer(modifier = Modifier.height(24.dp))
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
    val colors = SliderDefaults.colors()
    val rangeColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)

    LaunchedEffect(positionMillis, durationMillis) {
        if (!dragging) {
            sliderPosition = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L)).toFloat()
        }
    }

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
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = seekDescription
            },
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = currentText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = totalText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        TextButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = menuButtonName(
                    stringResource(R.string.sleep_timer_title),
                    expanded,
                ),
                modifier = Modifier.sonoraMenuButton(expanded),
            )
            Text(
                text = status,
                modifier = Modifier.padding(start = 8.dp),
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
