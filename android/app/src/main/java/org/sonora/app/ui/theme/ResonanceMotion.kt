package org.sonora.app.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared calm easing curve and duration tokens used across every animation in Resonance. */
object ResonanceMotionTokens {
    val easeOut: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val FEEDBACK_MS: Int = 120
    const val MENU_MS: Int = 150
    const val ENTER_MS: Int = 240
    const val EXIT_MS: Int = 160
    const val PRESS_SCALE: Float = 0.975f
}

/** Shared navigation transitions keeping screen changes calm and unhurried. */
object ResonanceTransitions {
    val tabEnter: EnterTransition = fadeIn(
        animationSpec = tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut),
    )
    val tabExit: ExitTransition = fadeOut(
        animationSpec = tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut),
    )

    val pushEnter: EnterTransition = fadeIn(
        animationSpec = tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideInHorizontally(
        animationSpec = tween(ResonanceMotionTokens.ENTER_MS, easing = ResonanceMotionTokens.easeOut),
        initialOffsetX = { it / 16 },
    )
    val pushExit: ExitTransition = fadeOut(
        animationSpec = tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideOutHorizontally(
        animationSpec = tween(ResonanceMotionTokens.EXIT_MS, easing = ResonanceMotionTokens.easeOut),
        targetOffsetX = { -it / 20 },
    )
    val popEnter: EnterTransition = fadeIn(
        animationSpec = tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideInHorizontally(
        animationSpec = tween(ResonanceMotionTokens.ENTER_MS, easing = ResonanceMotionTokens.easeOut),
        initialOffsetX = { -it / 20 },
    )
    val popExit: ExitTransition = fadeOut(
        animationSpec = tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideOutHorizontally(
        animationSpec = tween(ResonanceMotionTokens.EXIT_MS, easing = ResonanceMotionTokens.easeOut),
        targetOffsetX = { it / 16 },
    )

    val sheetEnter: EnterTransition = fadeIn(
        animationSpec = tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideInVertically(
        animationSpec = tween(ResonanceMotionTokens.ENTER_MS, easing = ResonanceMotionTokens.easeOut),
        initialOffsetY = { it / 8 },
    )
    val sheetExit: ExitTransition = fadeOut(
        animationSpec = tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut),
    ) + slideOutVertically(
        animationSpec = tween(ResonanceMotionTokens.EXIT_MS, easing = ResonanceMotionTokens.easeOut),
        targetOffsetY = { it / 8 },
    )
}

/** Tactile ease-out press feedback driven by a [MutableInteractionSource] press state. */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = ResonanceMotionTokens.PRESS_SCALE,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = ResonanceMotionTokens.FEEDBACK_MS,
            easing = ResonanceMotionTokens.easeOut,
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

/** Compact 3-bar equalizer visualizer shown inside the currently playing track row. */
@Composable
fun PlayingBarsIndicator(
    playing: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Resonance.colors.accent,
    height: Dp = 12.dp,
) {
    if (playing) {
        val transition = rememberInfiniteTransition(label = "playing_bars")
        val bar1 = transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar_1",
        )
        val bar2 = transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 390, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar_2",
        )
        val bar3 = transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 540, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar_3",
        )
        // Read animated State<Float> inside graphicsLayer so 60/120 Hz frames stay in the draw phase.
        Row(
            modifier = modifier.height(height),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            listOf(bar1, bar2, bar3).forEach { barState ->
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(height)
                        .graphicsLayer {
                            scaleY = barState.value.coerceIn(0.2f, 1f)
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .clip(RoundedCornerShape(ResonanceRadii.pill))
                        .background(color),
                )
            }
        }
    } else {
        Row(
            modifier = modifier.height(height),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            StaticBarLevels.forEach { level ->
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(height)
                        .graphicsLayer {
                            scaleY = level
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .clip(RoundedCornerShape(ResonanceRadii.pill))
                        .background(color),
                )
            }
        }
    }
}

private val StaticBarLevels = floatArrayOf(0.32f, 0.56f, 0.32f)
