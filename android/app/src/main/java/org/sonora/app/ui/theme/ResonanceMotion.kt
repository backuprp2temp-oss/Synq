package org.sonora.app.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared navigation transitions keeping screen changes fluid and unhurried. */
object ResonanceTransitions {
    val tabEnter: EnterTransition = fadeIn(animationSpec = tween(220))
    val tabExit: ExitTransition = fadeOut(animationSpec = tween(160))

    val pushEnter: EnterTransition = fadeIn(animationSpec = tween(220)) +
        slideInHorizontally(animationSpec = tween(260), initialOffsetX = { it / 14 })
    val pushExit: ExitTransition = fadeOut(animationSpec = tween(180)) +
        slideOutHorizontally(animationSpec = tween(220), targetOffsetX = { -it / 18 })
    val popEnter: EnterTransition = fadeIn(animationSpec = tween(200)) +
        slideInHorizontally(animationSpec = tween(240), initialOffsetX = { -it / 18 })
    val popExit: ExitTransition = fadeOut(animationSpec = tween(180)) +
        slideOutHorizontally(animationSpec = tween(240), targetOffsetX = { it / 14 })

    val sheetEnter: EnterTransition = fadeIn(animationSpec = tween(220)) +
        slideInVertically(animationSpec = tween(280), initialOffsetY = { it / 6 })
    val sheetExit: ExitTransition = fadeOut(animationSpec = tween(180)) +
        slideOutVertically(animationSpec = tween(220), targetOffsetY = { it / 6 })
}

/** Tactile spring scale feedback driven by a [MutableInteractionSource] press state. */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "press_scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Subtle animated skeleton shimmer matching the active warm-carbon or paper surface. */
@Composable
fun rememberShimmerBrush(): Brush {
    val colors = Resonance.colors
    val base = if (colors.isDark) colors.surface else colors.surfaceHigh
    val highlight = if (colors.isDark) colors.surfaceHigh else colors.surfaceHighest
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_offset",
    )
    return Brush.linearGradient(
        colorStops = arrayOf(
            0f to base,
            0.5f to highlight,
            1f to base,
        ),
        start = Offset(x = progress * 600f, y = 0f),
        end = Offset(x = progress * 600f + 360f, y = 180f),
    )
}

/** Subtle top specular rim highlighting floating containers against dark OLED surfaces. */
fun Modifier.topRimHighlight(color: Color, strokeWidth: Float = 1f): Modifier = drawWithContent {
    drawContent()
    drawLine(
        color = color,
        start = Offset(x = size.width * 0.08f, y = strokeWidth / 2f),
        end = Offset(x = size.width * 0.92f, y = strokeWidth / 2f),
        strokeWidth = strokeWidth,
    )
}

/** Compact 3-bar equalizer visualizer shown inside the currently playing track row. */
@Composable
fun PlayingBarsIndicator(
    playing: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Resonance.colors.accent,
    height: Dp = 14.dp,
) {
    val transition = rememberInfiniteTransition(label = "playing_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bar_1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 390, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bar_2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 540, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bar_3",
    )

    val levels = if (playing) listOf(bar1, bar2, bar3) else listOf(0.32f, 0.56f, 0.32f)
    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        levels.forEach { level ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(height * level.coerceIn(0.2f, 1f))
                    .clip(RoundedCornerShape(999.dp))
                    .background(color),
            )
        }
    }
}
