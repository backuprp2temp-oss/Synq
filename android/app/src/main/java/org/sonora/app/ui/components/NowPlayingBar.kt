package org.sonora.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Track
import org.sonora.app.ui.theme.AmbientPalette
import org.sonora.app.ui.theme.DefaultAmbientPalette
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.topRimHighlight

private const val SWIPE_SKIP_THRESHOLD_PX = 120f

/**
 * Floating borderless player pill tinted by the active track's dual ambient palette.
 *
 * Supports horizontal swipe to skip to the previous/next track with spring snap-back and uses
 * full `48.dp` accessible touch targets for all controls.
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
    val baseSurface = if (colors.isDark) colors.surfaceHigh else colors.surface
    val leftTint = lerp(baseSurface, ambientTint, if (colors.isDark) 0.56f else 0.14f)
        .copy(alpha = 0.97f)
    val rightTint = lerp(baseSurface, ambientPalette.secondary, if (colors.isDark) 0.36f else 0.08f)
        .copy(alpha = 0.97f)
    val clampedProgress = progress.coerceIn(0f, 1f)

    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "mini_player_drag",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer { translationX = animatedOffset * 0.25f }
            .shadow(
                elevation = if (colors.isDark) 18.dp else 8.dp,
                shape = shape,
                ambientColor = ambientTint,
                spotColor = Color.Black,
                clip = false,
            )
            .clip(shape)
            .background(Brush.horizontalGradient(colors = listOf(leftTint, rightTint)))
            .topRimHighlight(colors.rimHighlight)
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
                    .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                    },
                    modifier = Modifier.weight(1f),
                    label = "mini_player_track",
                ) { active ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Artwork(
                            url = active.cover,
                            contentDescription = null,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(ResonanceSizes.miniPlayerArt),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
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
                        modifier = Modifier.size(20.dp),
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
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(colors.ink.copy(alpha = 0.08f)),
            ) {
                if (clampedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(clampedProgress)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(topEnd = 999.dp, bottomEnd = 999.dp))
                            .background(colors.accent),
                    )
                }
            }
        }
    }
}
