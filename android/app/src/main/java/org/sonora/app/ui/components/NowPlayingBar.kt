package org.sonora.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Track
import org.sonora.app.ui.theme.AmbientPalette
import org.sonora.app.ui.theme.DefaultAmbientPalette
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceMotionTokens
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

private const val SWIPE_SKIP_THRESHOLD_PX = 120f

/**
 * Quiet floating player dock with hairline separation and Champagne Amber playback progress.
 *
 * Supports horizontal swipe to skip to the previous/next track with calm ease-out snap-back and
 * uses full `48.dp` accessible touch targets for all controls.
 */
@Composable
fun NowPlayingBar(
    track: Track?,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    ambientTint: Color = Resonance.colors.surfaceHigh,
    ambientPalette: AmbientPalette = DefaultAmbientPalette,
    onSkipNext: (() -> Unit)? = null,
    onSkipPrevious: (() -> Unit)? = null,
) {
    if (track == null) return

    val colors = Resonance.colors
    val shape = RoundedCornerShape(ResonanceRadii.card)
    val dockSurface = if (colors.isDark) colors.surfaceHigh else colors.surface
    val clampedProgress = progress.coerceIn(0f, 1f)

    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = tween(
            durationMillis = ResonanceMotionTokens.MENU_MS,
            easing = ResonanceMotionTokens.easeOut,
        ),
        label = "mini_player_drag",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.md, vertical = ResonanceSpacing.xs)
            .graphicsLayer { translationX = animatedOffset * 0.25f }
            .then(
                if (colors.isDark) {
                    Modifier
                } else {
                    Modifier.shadow(
                        elevation = 4.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.08f),
                        spotColor = Color.Black.copy(alpha = 0.08f),
                    )
                },
            )
            .clip(shape)
            .background(dockSurface)
            .border(width = 0.5.dp, color = colors.hairline, shape = shape)
            .pointerInput(track.id, onSkipNext, onSkipPrevious) {
                if (onSkipNext == null && onSkipPrevious == null) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragOffset < -SWIPE_SKIP_THRESHOLD_PX -> onSkipNext?.invoke()
                            dragOffset > SWIPE_SKIP_THRESHOLD_PX -> onSkipPrevious?.invoke()
                        }
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffset = (dragOffset + dragAmount).coerceIn(-220f, 220f)
                    },
                )
            }
            .clickable(
                onClickLabel = stringResource(R.string.now_playing_open),
                onClick = onOpenNowPlaying,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ResonanceSpacing.sm,
                        end = ResonanceSpacing.xs,
                        top = ResonanceSpacing.sm,
                        bottom = ResonanceSpacing.sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
            ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        fadeIn(
                            tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut),
                        ) togetherWith fadeOut(
                            tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    label = "mini_player_track",
                ) { active ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                    ) {
                        Artwork(
                            url = active.cover,
                            contentDescription = null,
                            shape = RoundedCornerShape(ResonanceRadii.sm),
                            targetSize = ResonanceSizes.miniPlayerArt,
                            modifier = Modifier.size(ResonanceSizes.miniPlayerArt),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = active.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = active.artistNames.ifBlank {
                                    stringResource(R.string.common_unknown_artist)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = if (playing) ResonanceIcons.pause else ResonanceIcons.play,
                        contentDescription = stringResource(
                            if (playing) R.string.now_playing_pause else R.string.now_playing_play,
                        ),
                        tint = colors.ink,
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
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.hairline),
            ) {
                if (clampedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .graphicsLayer {
                                scaleX = clampedProgress
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(colors.accent),
                    )
                }
            }
        }
    }
}
