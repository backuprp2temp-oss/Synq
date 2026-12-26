package org.sonora.app.ui.nowplaying

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.Track
import org.sonora.app.playback.PlaybackRepeatMode
import org.sonora.app.playback.PlaybackUiState
import org.sonora.app.playback.SleepTimerMode
import org.sonora.app.playback.SleepTimerState
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.components.menuButtonName
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.components.sonoraMenuButton
import org.sonora.app.ui.components.sonoraState
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceMotionTokens
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.TabularNumberStyle
import org.sonora.app.ui.theme.rememberCoverPalette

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
    positionMillis: Long = state.positionMillis,
    immersive: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    saved: Boolean = false,
    onToggleSaved: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    downloads: DownloadActions? = null,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack
    val colors = Resonance.colors
    val palette = rememberCoverPalette(track?.cover)
    val ambientTint = palette.primary
    val artScale by animateFloatAsState(
        targetValue = if (state.playing) 1f else 0.94f,
        animationSpec = tween(
            durationMillis = ResonanceMotionTokens.ENTER_MS,
            easing = ResonanceMotionTokens.easeOut,
        ),
        label = "now_playing_art_scale",
    )
    val horizontalPadding = if (immersive) ResonanceSpacing.section else ResonanceSpacing.xl
    val dismissOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDistancePx = remember(density) { with(density) { 120.dp.toPx() } }
    val dismissVelocityPx = remember(density) { with(density) { 720.dp.toPx() } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .graphicsLayer { translationY = dismissOffsetY.value }
            .pointerInput(onBack, dismissDistancePx, dismissVelocityPx) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onDragEnd = {
                        val velocityY = velocityTracker.calculateVelocity().y
                        if (dismissOffsetY.value > dismissDistancePx || velocityY > dismissVelocityPx) {
                            onBack()
                        } else {
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dismissOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    },
                    onVerticalDrag = { change, amount ->
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val next = (dismissOffsetY.value + amount).coerceAtLeast(0f)
                        if (next != dismissOffsetY.value) {
                            change.consume()
                            scope.launch { dismissOffsetY.snapTo(next) }
                        }
                    },
                )
            },
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val maxDim = maxOf(widthPx, heightPx)
        val primaryBrush = remember(ambientTint, colors.isDark, widthPx, heightPx, maxDim) {
            Brush.radialGradient(
                colors = listOf(
                    ambientTint.copy(alpha = if (colors.isDark) 0.56f else 0.20f),
                    Color.Transparent,
                ),
                center = Offset(widthPx * 0.25f, heightPx * 0.24f),
                radius = maxDim * 0.72f,
            )
        }
        val secondaryBrush = remember(palette.secondary, colors.isDark, widthPx, heightPx, maxDim) {
            Brush.radialGradient(
                colors = listOf(
                    palette.secondary.copy(alpha = if (colors.isDark) 0.40f else 0.14f),
                    Color.Transparent,
                ),
                center = Offset(widthPx * 0.80f, heightPx * 0.62f),
                radius = maxDim * 0.64f,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(primaryBrush)
                .background(secondaryBrush),
        )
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
                .padding(
                    top = if (immersive) ResonanceSpacing.md else ResonanceSpacing.xs,
                    bottom = ResonanceSpacing.lg,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.chevronDown,
                        contentDescription = stringResource(R.string.common_back),
                        tint = colors.ink,
                        modifier = Modifier.size(ResonanceSizes.iconXl),
                    )
                }
                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = ResonanceSpacing.sm)
                        .sonoraHeading(),
                    textAlign = TextAlign.Center,
                )
                IconButton(
                    onClick = onToggleImmersive,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = if (immersive) ResonanceIcons.collapse else ResonanceIcons.expand,
                        contentDescription = stringResource(
                            if (immersive) {
                                R.string.now_playing_exit_fullscreen
                            } else {
                                R.string.now_playing_enter_fullscreen
                            },
                        ),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconLg),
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
                    color = colors.inkMuted,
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
                    .padding(vertical = ResonanceSpacing.md),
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
                            elevation = if (state.playing) 12.dp else 4.dp,
                            shape = RoundedCornerShape(ResonanceRadii.hero),
                            ambientColor = Color.Black.copy(alpha = 0.28f),
                            spotColor = Color.Black.copy(alpha = 0.28f),
                        )
                        .clickable(onClick = onToggleImmersive),
                ) {
                    Artwork(
                        url = track.cover,
                        contentDescription = stringResource(R.string.common_artwork, track.name),
                        shape = RoundedCornerShape(ResonanceRadii.hero),
                        showBorder = false,
                        highRes = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(ResonanceSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                ) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistNames.ifBlank {
                            stringResource(R.string.common_unknown_artist)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (track.album.isNotBlank()) {
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSubtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (onToggleSaved != null && !track.local) {
                    IconButton(
                        onClick = { onToggleSaved(track) },
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = if (saved) ResonanceIcons.heartFilled else ResonanceIcons.heart,
                            contentDescription = stringResource(
                                if (saved) R.string.now_playing_unsave else R.string.common_save,
                            ),
                            tint = if (saved) colors.accent else colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconLg),
                        )
                    }
                }
                val hasDownload = downloads != null && !track.local
                val albumId = track.albumId?.takeIf { it.isNotBlank() }
                val artistId = track.artistRefs.firstOrNull { !it.id.isNullOrBlank() }?.id
                val hasMenu = hasDownload || onAddToPlaylist != null ||
                    (onStartRadio != null && !track.local) ||
                    (onOpenAlbum != null && albumId != null) ||
                    (onOpenArtist != null && artistId != null) ||
                    onShowSongDetails != null
                if (hasMenu) {
                    MoreActionsMenu(
                        contentDescription = stringResource(R.string.common_track_options, track.name),
                    ) { dismiss ->
                        if (hasDownload) {
                            val stateOfTrack = downloads!!.stateOf(track)
                            val label = when (stateOfTrack) {
                                DownloadState.NONE -> R.string.common_download
                                DownloadState.RUNNING -> R.string.downloads_cancel
                                DownloadState.DONE -> R.string.common_remove_download
                            }
                            val icon = when (stateOfTrack) {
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
                                    dismiss()
                                    downloads.onToggle(track)
                                },
                            )
                        }
                        if (onAddToPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_add_to_playlist)) },
                                leadingIcon = {
                                    Icon(
                                        painter = ResonanceIcons.listPlus,
                                        contentDescription = null,
                                        modifier = Modifier.size(ResonanceSizes.iconMd),
                                    )
                                },
                                onClick = {
                                    dismiss()
                                    onAddToPlaylist(track)
                                },
                            )
                        }
                        if (onStartRadio != null && !track.local) {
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
                                    dismiss()
                                    onStartRadio(track)
                                },
                            )
                        }
                        if (onOpenAlbum != null && albumId != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.now_playing_go_to_album)) },
                                leadingIcon = {
                                    Icon(
                                        painter = ResonanceIcons.disc,
                                        contentDescription = null,
                                        modifier = Modifier.size(ResonanceSizes.iconMd),
                                    )
                                },
                                onClick = {
                                    dismiss()
                                    onOpenAlbum(albumId)
                                },
                            )
                        }
                        if (onOpenArtist != null && artistId != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.now_playing_go_to_artist)) },
                                leadingIcon = {
                                    Icon(
                                        painter = ResonanceIcons.user,
                                        contentDescription = null,
                                        modifier = Modifier.size(ResonanceSizes.iconMd),
                                    )
                                },
                                onClick = {
                                    dismiss()
                                    onOpenArtist(artistId)
                                },
                            )
                        }
                        if (onShowSongDetails != null) {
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
                                    dismiss()
                                    onShowSongDetails(track)
                                },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(ResonanceSpacing.lg))
            PlaybackSlider(
                positionMillis = positionMillis,
                durationMillis = state.durationMillis,
                skipRanges = state.skipRanges,
                onSeek = onSeek,
            )

            Spacer(modifier = Modifier.height(ResonanceSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.section, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = state.hasPrevious,
                    modifier = Modifier.requiredSize(56.dp),
                ) {
                    Icon(
                        painter = ResonanceIcons.skipBack,
                        contentDescription = stringResource(R.string.now_playing_previous),
                        tint = if (state.hasPrevious) colors.ink else colors.ink.copy(alpha = 0.28f),
                        modifier = Modifier.size(ResonanceSizes.iconXl),
                    )
                }
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = colors.accent,
                    contentColor = colors.onAccent,
                    shadowElevation = 0.dp,
                    modifier = Modifier.requiredSize(ResonanceSizes.playHeroButton),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = if (state.playing) ResonanceIcons.pause else ResonanceIcons.play,
                            contentDescription = stringResource(
                                if (state.playing) R.string.now_playing_pause else R.string.now_playing_play,
                            ),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onNext,
                    enabled = state.hasNext,
                    modifier = Modifier.requiredSize(56.dp),
                ) {
                    Icon(
                        painter = ResonanceIcons.skipForward,
                        contentDescription = stringResource(R.string.now_playing_next),
                        tint = if (state.hasNext) colors.ink else colors.ink.copy(alpha = 0.28f),
                        modifier = Modifier.size(ResonanceSizes.iconXl),
                    )
                }
            }

            Spacer(modifier = Modifier.height(ResonanceSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryControlButton(
                    active = state.shuffleEnabled,
                    onClick = { onShuffleChange(!state.shuffleEnabled) },
                ) {
                    Icon(
                        painter = ResonanceIcons.shuffle,
                        contentDescription = stringResource(
                            if (state.shuffleEnabled) R.string.now_playing_shuffle_on else R.string.now_playing_shuffle_off,
                        ),
                        modifier = Modifier
                            .size(ResonanceSizes.iconLg)
                            .sonoraState(
                                stringResource(
                                    if (state.shuffleEnabled) R.string.common_shuffle_on else R.string.common_shuffle_off,
                                ),
                            ),
                        tint = if (state.shuffleEnabled) colors.accent else colors.inkMuted,
                    )
                }
                SecondaryControlButton(
                    active = state.repeatMode != PlaybackRepeatMode.OFF,
                    onClick = onCycleRepeat,
                ) {
                    Icon(
                        painter = if (state.repeatMode == PlaybackRepeatMode.ONE) {
                            ResonanceIcons.repeatOne
                        } else {
                            ResonanceIcons.repeat
                        },
                        contentDescription = stringResource(
                            when (state.repeatMode) {
                                PlaybackRepeatMode.OFF -> R.string.now_playing_repeat_off
                                PlaybackRepeatMode.ALL -> R.string.now_playing_repeat_all
                                PlaybackRepeatMode.ONE -> R.string.now_playing_repeat_one
                            },
                        ),
                        tint = if (state.repeatMode == PlaybackRepeatMode.OFF) colors.inkMuted else colors.accent,
                        modifier = Modifier.size(ResonanceSizes.iconLg),
                    )
                }
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.queue,
                        contentDescription = stringResource(R.string.now_playing_queue),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconLg),
                    )
                }
                if (lyricsEnabled) {
                    IconButton(
                        onClick = onOpenLyrics,
                        modifier = Modifier.size(ResonanceSizes.touchTarget),
                    ) {
                        Icon(
                            painter = ResonanceIcons.lyrics,
                            contentDescription = stringResource(R.string.now_playing_lyrics),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(ResonanceSizes.iconLg),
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
                Spacer(modifier = Modifier.height(ResonanceSpacing.sm))
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

/** Secondary transport button displaying a subtle accent dot when active. */
@Composable
private fun SecondaryControlButton(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = Resonance.colors
    Box(
        modifier = Modifier.size(ResonanceSizes.touchTarget),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(ResonanceSizes.touchTarget),
        ) {
            content()
        }
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = ResonanceSpacing.xs)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
        }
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
        thumbColor = Resonance.colors.accent,
        activeTrackColor = Resonance.colors.accent,
        inactiveTrackColor = Resonance.colors.ink.copy(alpha = 0.16f),
    )
    val rangeColor = Resonance.colors.ink.copy(alpha = 0.45f)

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
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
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
                        .size(if (dragging) 16.dp else 12.dp)
                        .clip(CircleShape)
                        .background(Resonance.colors.accent),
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
                .padding(horizontal = ResonanceSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = currentText,
                style = TabularNumberStyle,
                color = Resonance.colors.inkMuted,
            )
            Text(
                text = totalText,
                style = TabularNumberStyle,
                color = Resonance.colors.inkMuted,
            )
        }
    }
}

@Composable
private fun SleepTimerControl(
    state: SleepTimerState,
    onSet: (SleepTimerMode, Int?) -> Unit,
) {
    val colors = Resonance.colors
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
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(ResonanceSizes.touchTarget),
        ) {
            Icon(
                painter = ResonanceIcons.sleep,
                contentDescription = menuButtonName(status, expanded),
                tint = if (state.mode == SleepTimerMode.OFF) colors.inkMuted else colors.accent,
                modifier = Modifier
                    .size(ResonanceSizes.iconLg)
                    .sonoraMenuButton(expanded),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfaceHighest,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sleep_timer_off)) },
                leadingIcon = {
                    Icon(
                        painter = ResonanceIcons.close,
                        contentDescription = null,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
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
                        painter = ResonanceIcons.skipForward,
                        contentDescription = null,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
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
                        painter = ResonanceIcons.clock,
                        contentDescription = null,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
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
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.inkMuted,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(ResonanceRadii.group),
            title = {
                Text(
                    stringResource(R.string.sleep_timer_set_minutes),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) minutesInput = value
                    },
                    label = { Text(stringResource(R.string.sleep_timer_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                    colors = sonoraInputColors(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMinutesDialog = false
                        onSet(SleepTimerMode.COUNTDOWN, minutes)
                    },
                    enabled = minutes != null && minutes > 0,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(stringResource(R.string.sleep_timer_set))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMinutesDialog = false },
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(stringResource(R.string.common_cancel), color = colors.inkMuted)
                }
            },
        )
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
