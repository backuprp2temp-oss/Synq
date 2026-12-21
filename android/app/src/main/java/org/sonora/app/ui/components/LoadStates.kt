package org.sonora.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.rememberShimmerBrush

/** Minimal shimmer loading state preserving visual rhythm without jarring spinners. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    TrackListSkeleton(modifier = modifier, count = 6)
}

/** Shimmer skeleton shaped like the Home discovery feed. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.section),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(ResonanceRadii.sm))
                    .background(brush),
            )
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(ResonanceRadii.md))
                                    .background(brush),
                            )
                        }
                    }
                }
            }
        }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(ResonanceRadii.xs))
                        .background(brush),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
                    repeat(3) {
                        Column(
                            modifier = Modifier.width(148.dp),
                            verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(ResonanceRadii.md))
                                    .background(brush),
                            )
                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(ResonanceRadii.xs))
                                    .background(brush),
                            )
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(ResonanceRadii.xs))
                                    .background(brush),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Shimmer skeleton shaped like a vertical track list. */
@Composable
fun TrackListSkeleton(
    modifier: Modifier = Modifier,
    count: Int = 8,
    fillHeight: Boolean = true,
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .clipToBounds()
            .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
    ) {
        repeat(count) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(ResonanceRadii.sm))
                        .background(brush),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(ResonanceRadii.xs))
                            .background(brush),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(ResonanceRadii.xs))
                            .background(brush),
                    )
                }
            }
        }
    }
}

/** Shimmer skeleton shaped like a Detail hero + track list. */
@Composable
fun DetailHeroSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .clip(RoundedCornerShape(ResonanceRadii.lg))
                .background(brush),
        )
        Box(
            modifier = Modifier
                .width(192.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(ResonanceRadii.xs))
                .background(brush),
        )
        Box(
            modifier = Modifier
                .width(128.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(ResonanceRadii.xs))
                .background(brush),
        )
        Spacer(modifier = Modifier.height(ResonanceSpacing.xs))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds(),
        ) {
            repeat(5) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ResonanceSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .size(ResonanceSizes.trackArt)
                            .clip(RoundedCornerShape(ResonanceRadii.sm))
                            .background(brush),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(ResonanceRadii.xs))
                                .background(brush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.38f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(ResonanceRadii.xs))
                                .background(brush),
                        )
                    }
                }
            }
        }
    }
}

/** Shimmer skeleton shaped like a 2-column mood/genre tile grid. */
@Composable
fun GridSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        repeat(4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(72.dp)
                            .clip(RoundedCornerShape(ResonanceRadii.md))
                            .background(brush),
                    )
                }
            }
        }
    }
}

/** A calm, retryable error state with tonal icon disc and quiet primary action. */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(ResonanceSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.error.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = ResonanceIcons.alert,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = stringResource(R.string.common_error_title),
            modifier = Modifier.padding(top = ResonanceSpacing.lg),
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
        )
        Text(
            text = message,
            modifier = Modifier.padding(top = ResonanceSpacing.sm),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(ResonanceRadii.sm),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.ink,
                contentColor = colors.canvas,
            ),
            modifier = Modifier.padding(top = ResonanceSpacing.gutter),
        ) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

/** A calm centered empty state with an optional tonal icon and action button. */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = Resonance.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(ResonanceSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(ResonanceSpacing.lg))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(ResonanceRadii.sm),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.ink,
                    contentColor = colors.canvas,
                ),
                modifier = Modifier.padding(top = ResonanceSpacing.gutter),
            ) {
                Text(actionLabel)
            }
        }
    }
}
