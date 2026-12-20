package org.sonora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSpacing

/** Canonical Resonance container shape (`20.dp` radius). */
val SonoraCardShape: Shape = RoundedCornerShape(ResonanceRadii.group)

/** Whisper-soft optional border retained only for floating controls and overlays. */
@Composable
fun sonoraCardBorder(): BorderStroke = BorderStroke(
    width = 0.5.dp,
    color = Resonance.colors.hairline,
)

/** Canonical borderless tonal card colors (`surface`). */
@Composable
fun sonoraCardColors(): CardColors = CardDefaults.cardColors(
    containerColor = Resonance.colors.surface,
    contentColor = Resonance.colors.ink,
)

/** Canonical modal bottom sheet surface color. */
@Composable
fun sonoraSheetContainerColor(): Color = Resonance.colors.surfaceLow

/** Subtle dark scrim behind modal bottom sheets. */
fun sonoraSheetScrimColor(): Color = Color.Black.copy(alpha = 0.68f)

/** Delicate internal divider used strictly between inset rows inside a tonal group. */
@Composable
fun SonoraDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = Resonance.colors.hairline,
    )
}

/** Uppercase tracked micro-eyebrow heading placed above grouped sections and queues. */
@Composable
fun ResonanceEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Resonance.colors.inkSubtle,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier,
    )
}

/**
 * Borderless tonal container grouping related settings rows or actions without stacked hairlines.
 */
@Composable
fun ResonanceGroup(
    modifier: Modifier = Modifier,
    shape: Shape = SonoraCardShape,
    containerColor: Color = Resonance.colors.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor),
        content = content,
    )
}

/**
 * Shared borderless tonal card replacing the previous hairline-bordered `ObsidianCard`.
 *
 * Kept under the existing name so secondary screens upgrade cleanly in place.
 */
@Composable
fun ObsidianCard(
    modifier: Modifier = Modifier,
    shape: Shape = SonoraCardShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = sonoraCardColors(),
        border = null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content,
    )
}

/** Shared borderless tonal text-field colors for search bars, editors, and dialogs. */
@Composable
fun sonoraInputColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Resonance.colors.surfaceHigh,
    unfocusedContainerColor = Resonance.colors.surface,
    focusedBorderColor = Resonance.colors.accent.copy(alpha = 0.55f),
    unfocusedBorderColor = Color.Transparent,
    focusedTextColor = Resonance.colors.ink,
    unfocusedTextColor = Resonance.colors.ink,
    focusedLeadingIconColor = Resonance.colors.ink,
    unfocusedLeadingIconColor = Resonance.colors.inkMuted,
    focusedTrailingIconColor = Resonance.colors.inkMuted,
    unfocusedTrailingIconColor = Resonance.colors.inkMuted,
    focusedLabelColor = Resonance.colors.accent,
    unfocusedLabelColor = Resonance.colors.inkMuted,
    cursorColor = Resonance.colors.accent,
)

/** Convenience top-level screen header spacing wrapper. */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        color = Resonance.colors.ink,
        modifier = modifier
            .padding(top = ResonanceSpacing.lg)
            .sonoraHeading(),
    )
}
